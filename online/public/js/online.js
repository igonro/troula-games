'use strict'
/**
 * Une por internet los móviles de una sala. Lo usan la página de los invitados y la propia aplicación, en un navegador oculto.
 *
 * - Se encuentran a través de unos buzones (MQTT), a los que todos se conectan hacia fuera. Basta con que funcione uno.
 * - En cuanto pueden, siguen por una conexión directa entre los dos móviles (WebRTC). Si no hay o se corta, siguen por el buzón.
 * - Cada mensaje va numerado y se repite hasta que el otro lo confirma, así que da igual por qué camino llegue.
 * - Por los buzones todo va cifrado con una clave que sale del código de la sala, que solo está en el enlace.
 */
const Troula = (() => {
  /** Por orden de preferencia: el nuestro, que es como worker.js, y los públicos de respaldo. */
  const MAILBOXES = ['online.troula.workers.dev', 'broker.hivemq.com:8884/mqtt', 'broker.emqx.io:8084/mqtt', 'test.mosquitto.org:8081/mqtt']
  const ICE = { iceServers: [{ urls: 'stun:stun.cloudflare.com:3478' }, { urls: 'stun:stun.l.google.com:19302' }] }
  const PING = 4000
  const RESEND = 2000
  /** Silencio con el que se deja de confiar en la conexión directa y con el que se da por perdido al otro. */
  const DIRECT_SILENCE = 7000
  const LOST = 15000
  const MAILBOX_PING = 20000
  const MAILBOX_SILENCE = 45000
  const MAILBOX_CONNECT = 10000
  const MAX_RETRY = 8000
  const DIRECT_RETRY = 15000
  const GATHER = 2500
  /** Letras por mensaje. Todos los navegadores admiten 64 KB en una conexión directa. */
  const PIECE = 15000
  const WINDOW = 32
  const MAX_PEERS = 40

  /** Donde se anuncian las salas públicas, sin cifrar. Cada anuncio se repite mientras la sala siga abierta. */
  const PUBLIC = 'troula/publicas'
  const ANNOUNCE = 5000
  const FORGET = 16000
  const MAX_ANNOUNCEMENT = 2000
  const MAX_ROOMS = 50

  const encoder = new TextEncoder()
  const decoder = new TextDecoder()
  const random = () => Array.from(crypto.getRandomValues(new Uint8Array(12)), it => (it % 36).toString(36)).join('')
  const sha = async text => new Uint8Array(await crypto.subtle.digest('SHA-256', encoder.encode(text)))

  function concat(...parts) {
    const all = new Uint8Array(parts.reduce((size, it) => size + it.length, 0))
    let at = 0
    for (const part of parts) {
      all.set(part, at)
      at += part.length
    }
    return all
  }

  // ——— Buzón: lo justo de MQTT 3.1.1 para recibir de un tema y publicar en otros. ———

  const mqttText = text => {
    const bytes = encoder.encode(text)
    return concat([bytes.length >> 8, bytes.length & 255], bytes)
  }

  function mqttPacket(type, ...parts) {
    const body = concat(...parts)
    const size = []
    let left = body.length
    do {
      size.push(left > 127 ? left % 128 | 128 : left)
      left >>= 7
    } while (left > 0)
    return concat([type], size, body)
  }

  class Mailbox {
    constructor(address, topic, onMessage, onReady) {
      Object.assign(this, { address, topic, onMessage, onReady, ready: false, wait: 1000, retryAt: 0 })
      this.open()
    }

    open() {
      this.heard = this.pinged = Date.now()
      this.pending = new Uint8Array(0)
      try {
        const socket = this.socket = new WebSocket('wss://' + this.address, 'mqtt')
        socket.binaryType = 'arraybuffer'
        socket.onopen = () => socket.send(mqttPacket(0x10, mqttText('MQTT'), [4, 2, 0, 60], mqttText('troula' + random())))
        socket.onmessage = e => this.read(new Uint8Array(e.data))
        socket.onclose = () => this.drop()
      } catch (_) {
        // La dirección no es válida.
        this.drop()
      }
    }

    drop() {
      this.close()
      this.retryAt = Date.now() + this.wait
      this.wait = Math.min(this.wait * 2, MAX_RETRY)
      this.onReady(false)
    }

    close() {
      if (this.socket) {
        this.socket.onopen = this.socket.onmessage = this.socket.onclose = null
        this.socket.close()
      }
      this.socket = null
      this.ready = false
    }

    reconnect() {
      this.wait = 1000
      this.close()
      this.open()
    }

    tick(now) {
      if (!this.socket) {
        if (now >= this.retryAt) this.open()
      } else if (now - this.heard > (this.ready ? MAILBOX_SILENCE : MAILBOX_CONNECT)) {
        this.drop()
      } else if (this.ready && now - this.pinged > MAILBOX_PING) {
        this.pinged = now
        this.socket.send(mqttPacket(0xC0))
      }
    }

    publish(topic, bytes) {
      if (this.ready && this.socket.readyState === 1) this.socket.send(mqttPacket(0x30, mqttText(topic), bytes))
    }

    /** Un mensaje del buzón puede traer varios paquetes, o solo un trozo. */
    read(bytes) {
      this.heard = Date.now()
      this.pending = this.pending.length ? concat(this.pending, bytes) : bytes
      while (this.socket) {
        let at = 1
        let size = 0
        do {
          if (at > 4) return this.drop()
          if (at >= this.pending.length) return
          size += (this.pending[at] & 127) * 128 ** (at - 1)
        } while (this.pending[at++] & 128)
        if (this.pending.length < at + size) return
        const type = this.pending[0] >> 4
        const body = this.pending.slice(at, at + size)
        this.pending = this.pending.slice(at + size)
        if (type === 2 && body[1] === 0) this.socket.send(mqttPacket(0x82, [0, 1], mqttText(this.topic), [0]))
        else if (type === 2 || type === 9 && body[2] > 2) this.drop()
        else if (type === 9) {
          this.ready = true
          this.wait = 1000
          this.onReady(true)
        } else if (type === 3) this.onMessage(body.slice(2 + (body[0] << 8 | body[1])), this)
      }
    }
  }

  // ——— El otro extremo: un invitado para el anfitrión, o el anfitrión para un invitado. ———

  class Peer {
    /** Con guest, este móvil es el invitado y le toca proponer la conexión directa. */
    constructor(publish, guest, emit) {
      Object.assign(this, { publish, guest, emit, open: false, queue: [], sent: 0, received: 0, early: new Map(), text: '' })
      Object.assign(this, { heard: Date.now(), pinged: 0, directHeard: 0, offerAt: 0, offerWait: DIRECT_RETRY, closing: 0 })
    }

    get direct() {
      return !!this.channel && this.channel.readyState === 'open' && Date.now() - this.directHeard < DIRECT_SILENCE
    }

    send(text) {
      let at = 0
      do {
        this.push({ d: text.slice(at, at + PIECE), m: at + PIECE < text.length ? 1 : undefined })
        at += PIECE
      } while (at < text.length)
    }

    push(frame) {
      if (this.closing) return
      frame.n = ++this.sent
      this.queue.push({ frame, at: 0 })
      this.pump()
    }

    /** Envía lo pendiente y repite lo que el otro no ha confirmado. */
    pump() {
      const now = Date.now()
      for (const it of this.queue.slice(0, WINDOW)) {
        if (now - it.at < RESEND) continue
        this.transmit(it.frame, it.at > 0)
        it.at = now
      }
    }

    /** Usa el mejor camino. Si hay que repetir es que ha fallado, así que entonces los usa todos y vuelve a elegir. */
    transmit(frame, again) {
      if (again) this.mailbox = null
      const text = JSON.stringify({ ...frame, a: this.received })
      const direct = this.direct
      if (this.channel && this.channel.readyState === 'open') {
        try { this.channel.send(text) } catch (_) { /* Se repetirá por el buzón. */ }
      }
      if (!direct || again) this.publish(text, this.mailbox)
    }

    /** Con mailbox, el buzón por el que ha llegado. Sin él, ha llegado directamente. */
    receive(frame, mailbox) {
      this.heard = Date.now()
      if (!this.open) {
        this.open = true
        this.emit('open', '')
      }
      if (!mailbox) this.directHeard = this.heard
      else if (!this.mailbox || !this.mailbox.ready || mailbox.rank < this.mailbox.rank) this.mailbox = mailbox
      if (frame.a) {
        this.queue = this.queue.filter(it => it.frame.n > frame.a)
        this.pump()
      }
      if (!frame.n) return
      if (frame.n > this.received && frame.n <= this.received + WINDOW * 4) this.early.set(frame.n, frame)
      const ready = []
      for (let next; (next = this.early.get(this.received + 1));) {
        this.early.delete(++this.received)
        ready.push(next)
      }
      this.transmit({}, false)
      ready.forEach(it => this.deliver(it))
    }

    deliver(frame) {
      if (this.closing) return
      if (frame.x) return this.end()
      if (frame.r) return this.negotiate(JSON.parse(frame.r)).catch(() => { /* Se volverá a intentar. */ })
      this.text += frame.d
      if (frame.m || !this.text) return
      const text = this.text
      this.text = ''
      this.emit('message', text)
    }

    tick(now) {
      if (this.closing ? !this.queue.length || now - this.closing > LOST / 3 : now - this.heard > LOST) return this.end()
      this.pump()
      if (now - this.pinged >= PING) {
        this.pinged = now
        // Si el otro lleva callado un rato, puede que falle el camino elegido, así que se prueban todos.
        this.transmit({}, now - this.heard > DIRECT_SILENCE)
      }
      if (this.guest && this.open && !this.closing && !this.direct && now >= this.offerAt) {
        this.offerAt = now + this.offerWait
        this.offerWait *= 2
        this.offer().catch(() => { /* Se volverá a intentar. */ })
      }
    }

    // ——— Conexión directa ———

    newConnection() {
      this.dropConnection()
      this.connection = new RTCPeerConnection(ICE)
      return this.connection
    }

    dropConnection() {
      if (this.connection) this.connection.close()
      this.connection = this.channel = null
    }

    useChannel(connection, channel) {
      const opened = () => {
        if (connection !== this.connection) return
        this.channel = channel
        this.directHeard = Date.now()
        // Si se corta, se vuelve a proponer enseguida.
        this.offerAt = 0
        this.offerWait = DIRECT_RETRY
        this.transmit({}, false)
      }
      channel.onopen = opened
      channel.onmessage = e => { if (connection === this.connection) this.receive(JSON.parse(e.data)) }
      // En algunos navegadores ya llega abierto.
      if (channel.readyState === 'open') opened()
    }

    async offer() {
      if (typeof RTCPeerConnection === 'undefined') return
      const connection = this.newConnection()
      this.useChannel(connection, connection.createDataChannel('troula'))
      await connection.setLocalDescription(await connection.createOffer())
      await this.describe(connection)
    }

    async negotiate(description) {
      if (this.guest) return this.connection && this.connection.setRemoteDescription(description)
      const connection = this.newConnection()
      connection.ondatachannel = e => this.useChannel(connection, e.channel)
      await connection.setRemoteDescription(description)
      await connection.setLocalDescription(await connection.createAnswer())
      await this.describe(connection)
    }

    /** Envía de una vez las direcciones por las que se puede llegar a este móvil. */
    async describe(connection) {
      await new Promise(resolve => {
        setTimeout(resolve, GATHER)
        connection.onicegatheringstatechange = () => { if (connection.iceGatheringState === 'complete') resolve() }
        connection.onicegatheringstatechange()
      })
      if (connection === this.connection) this.push({ r: JSON.stringify(connection.localDescription) })
    }

    /** Se despide cuando el otro haya recibido lo que falta. */
    close() {
      this.push({ x: 1 })
      this.closing = this.closing || Date.now()
    }

    end() {
      this.dropConnection()
      this.emit('closed', '')
    }
  }

  // ——— Sala ———

  /**
   * Entra en la sala code, o la abre si hosting. mailbox es un buzón propio, que se usa antes que los demás.
   *
   * Avisa con emit(type, peer, text) de: «ready», si hay algún buzón al que se llega (text «1») o no; «open», «message» y
   * «closed», de cada peer. Para un invitado solo hay uno, y al cerrarse hay que volver a entrar.
   */
  function Troula({ code, mailbox, hosting, emit }) {
    const peers = new Map()
    let mailboxes = []
    let topic = ''
    let key = null
    let ready = false
    let ended = false
    let ending = false
    let announcement = ''
    let announced = 0
    const me = random()

    const usable = () => mailboxes.filter(it => it.ready)
    // El tema va firmado con el mensaje, para que nadie pueda reenviarlo a otro.
    const cipher = (iv, to) => ({ name: 'AES-GCM', iv, additionalData: encoder.encode(to) })

    async function publish(to, text, preferred) {
      const chosen = preferred && preferred.ready ? [preferred] : usable()
      if (!chosen.length) return
      const iv = crypto.getRandomValues(new Uint8Array(12))
      const bytes = concat(iv, new Uint8Array(await crypto.subtle.encrypt(cipher(iv, to), key, encoder.encode(text))))
      chosen.forEach(it => it.publish(to, bytes))
    }

    async function read(bytes, mailbox) {
      let frame
      try {
        const text = await crypto.subtle.decrypt(cipher(bytes.slice(0, 12), hosting ? topic : topic + me), key, bytes.slice(12))
        frame = JSON.parse(decoder.decode(text))
      } catch (_) {
        // No es de esta sala.
        return
      }
      if (ended) return
      const id = hosting ? frame.p : ''
      let peer = peers.get(id)
      if (peer === null) return hosting && !ending && publish(topic + id, '{"g":1}', mailbox)
      if (!peer) {
        // Al irse, no atiende a nadie más: puede que ya haya otro anfitrión con este código.
        if (!hosting || ending || frame.n !== 1 || connected().length >= MAX_PEERS) return
        peer = add(id, topic + id)
      }
      if (frame.g) peer.end()
      else peer.receive(frame, mailbox)
    }

    const connected = () => Array.from(peers).filter(([, peer]) => peer)

    function add(id, to) {
      const send = hosting ? (text, mailbox) => publish(to, text, mailbox)
        : (text, mailbox) => publish(to, `{"p":"${me}",${text.slice(1)}`, mailbox)
      const peer = new Peer(send, !hosting, (type, text) => {
        // Se recuerda que se ha ido, para que nadie pueda volver a usar sus mensajes.
        if (type === 'closed') peers.set(id, null)
        if (!ended) emit(type, id, text)
      })
      peers.set(id, peer)
      return peer
    }

    function changed() {
      const now = usable().length > 0
      if (ended || ready === now) return
      ready = now
      emit('ready', '', ready ? '1' : '')
    }

    function tick() {
      const now = Date.now()
      mailboxes.forEach(it => it.tick(now))
      connected().forEach(([, peer]) => peer.tick(now))
      if (announcement && !ending && now - announced >= ANNOUNCE) {
        announced = now
        // En un servidor propio con un buzón por sala no hay ninguno común.
        usable().filter(it => !it.single).forEach(it => it.publish(PUBLIC, encoder.encode(announcement)))
      }
    }

    Promise.all([sha('tema ' + code), sha('clave ' + code)]).then(async ([name, secret]) => {
      key = await crypto.subtle.importKey('raw', secret, 'AES-GCM', false, ['encrypt', 'decrypt'])
      if (ended) return
      topic = 'troula/' + Array.from(name.slice(0, 16), it => it.toString(16).padStart(2, '0')).join('') + '/'
      mailboxes = Array.from(new Set(mailbox ? [mailbox, ...MAILBOXES] : MAILBOXES), (address, rank) => {
        const single = !address.includes('/')
        const box = new Mailbox(single ? `${address}/${topic}` : address, hosting ? topic : topic + me, read, up => {
          changed()
          if (!up) return
          // Al conectar un buzón, sale enseguida lo que estaba esperando.
          connected().forEach(([, peer]) => {
            peer.queue.forEach(it => { it.at = 0 })
            peer.pump()
          })
        })
        return Object.assign(box, { rank, single })
      })
      // El invitado llama a la puerta con un mensaje vacío.
      if (!hosting) add('', topic).send('')
    })
    const timer = setInterval(tick, 1000)

    return {
      send(id, text) {
        const peer = peers.get(id)
        if (peer) peer.send(text)
      },
      close(id) {
        const peer = peers.get(id)
        if (peer) peer.close()
      },
      /** Anuncia la sala con text, o deja de hacerlo si está vacío. */
      announce(text) {
        if (text !== announcement) announced = 0
        announcement = text
      },
      /** Al cambiar de red, reconecta los buzones y vuelve a intentar la conexión directa enseguida. */
      reconnect() {
        if (ended || ending) return
        announced = 0
        mailboxes.forEach(it => it.reconnect())
        connected().forEach(([, peer]) => {
          peer.dropConnection()
          peer.offerAt = 0
          peer.offerWait = DIRECT_RETRY
          peer.pinged = 0
          peer.queue.forEach(it => { it.at = 0 })
        })
      },
      /** Tiempo sin saber nada del anfitrión. */
      get silence() {
        const peer = peers.get('')
        return peer ? Date.now() - peer.heard : 0
      },
      /** Se despide de todos y lo deja todo cerrado. */
      end() {
        ending = true
        const finish = () => {
          ended = true
          clearInterval(timer)
          connected().forEach(([, peer]) => peer.dropConnection())
          mailboxes.forEach(it => it.close())
        }
        const others = connected().filter(([, peer]) => peer.open)
        others.forEach(([, peer]) => peer.close())
        if (others.length) setTimeout(finish, 3000)
        else finish()
      },
    }
  }

  /** Un anuncio puede haberlo escrito cualquiera: se queda solo con lo que se entiende, o con nada. */
  function publicRoom(bytes) {
    if (bytes.length > MAX_ANNOUNCEMENT) return null
    try {
      const { code, mailbox, host, avatar, players, max, game } = JSON.parse(decoder.decode(bytes))
      const texts = [code, mailbox, host, avatar, game]
      if (!texts.every(it => typeof it === 'string') || ![players, max].every(it => Number.isInteger(it) && it > 0 && it < 100)) return null
      if (!/^[A-Za-z0-9]{22}$/.test(code) || !/^([\w.:/-]*\w)?$/.test(mailbox) || !host.trim()) return null
      return { code, mailbox, host: host.trim().slice(0, 20), avatar: avatar.slice(0, 20), players, max, game: game.slice(0, 40) }
    } catch (_) {
      return null
    }
  }

  /** Busca salas públicas. Avisa con emit de «ready», como en una sala, y de «rooms», con todas las que hay en text. */
  Troula.search = ({ mailbox, emit }) => {
    const rooms = new Map()
    let ready = false
    let shown = '[]'
    let mailboxes = []
    mailboxes = [mailbox || '', ...MAILBOXES].filter(it => it.includes('/')).map(it => new Mailbox(it, PUBLIC, bytes => {
      const room = publicRoom(bytes)
      if (room && (rooms.has(room.code) || rooms.size < MAX_ROOMS)) rooms.set(room.code, { room, at: Date.now() })
    }, changed))

    function changed() {
      const now = mailboxes.some(it => it.ready)
      if (now !== ready) emit('ready', '', (ready = now) ? '1' : '')
    }

    const timer = setInterval(() => {
      const now = Date.now()
      mailboxes.forEach(it => it.tick(now))
      rooms.forEach((it, code) => { if (now - it.at > FORGET) rooms.delete(code) })
      const text = JSON.stringify(Array.from(rooms.values(), it => it.room))
      if (text !== shown) emit('rooms', '', shown = text)
    }, 1000)

    return {
      reconnect() {
        mailboxes.forEach(it => it.reconnect())
      },
      end() {
        clearInterval(timer)
        mailboxes.forEach(it => it.close())
      },
    }
  }

  return Troula
})()

if (typeof module !== 'undefined') module.exports = Troula
