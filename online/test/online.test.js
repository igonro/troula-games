'use strict'
// Pruebas del transporte con buzones simulados, que pierden, repiten y desordenan mensajes: cd online && npm test
const { test } = require('node:test')
const assert = require('node:assert')
const Troula = require('../public/js/online.js')

const sleep = ms => new Promise(resolve => setTimeout(resolve, ms))

/** Buzones de mentira. [long] cuenta los mensajes largos publicados, [loss] es la parte de mensajes que se pierde, [down], las direcciones que no funcionan y [mute], las que se los tragan. */
const net = { sockets: new Set(), loss: 0, down: [], mute: [], long: 0 }

globalThis.WebSocket = class {
  constructor(url) {
    Object.assign(this, { url, readyState: 0 })
    if (net.down.some(it => url.includes(it))) return void setTimeout(() => this.onclose && this.onclose())
    setTimeout(() => {
      this.readyState = 1
      net.sockets.add(this)
      if (this.onopen) this.onopen()
    }, 5)
  }

  send(bytes) {
    const type = bytes[0] >> 4
    let at = 1
    while (bytes[at++] & 128);
    const text = from => Buffer.from(bytes.slice(from + 2, from + 2 + (bytes[from] << 8 | bytes[from + 1]))).toString()
    if (type === 1) this.answer([0x20, 2, 0, 0])
    if (type === 8) {
      this.topic = text(at + 2)
      // Partido en dos, como puede hacer un buzón de verdad.
      this.answer([0x90, 3])
      this.answer([0, 1, 0])
    }
    if (type !== 3) return
    if (bytes.length > 5000) net.long++
    if (net.mute.some(it => this.url.includes(it))) return
    for (const socket of net.sockets) {
      if (socket.url !== this.url || socket.topic !== text(at) || Math.random() < net.loss) continue
      socket.answer(bytes, Math.random() * 20)
      if (net.loss) socket.answer(bytes, Math.random() * 40)
    }
  }

  answer(bytes, delay = 0) {
    setTimeout(() => { if (this.onmessage) this.onmessage({ data: Uint8Array.from(bytes).buffer }) }, delay)
  }

  close() {
    this.readyState = 3
    net.sockets.delete(this)
  }
}

/** Abre un extremo y apunta lo que le llega. */
function open(options) {
  const events = []
  const end = Troula({ code: 'prueba', emit: (type, peer, text) => events.push({ type, peer, text }), ...options })
  const texts = () => events.filter(it => it.type === 'message').map(it => it.text)
  return { ...end, events, texts, peer: () => events.find(it => it.type === 'open').peer, has: type => events.some(it => it.type === type) }
}

async function until(condition, seconds = 8) {
  const end = Date.now() + seconds * 1000
  while (!condition()) {
    assert.ok(Date.now() < end, `No ha pasado a tiempo: ${condition}`)
    await sleep(10)
  }
}

async function pair(t, options) {
  Object.assign(net, { loss: 0, down: [], mute: [], long: 0 }, options)
  const host = open({ hosting: true })
  await until(() => host.has('ready'))
  const guest = open({})
  t.after(() => {
    host.end()
    guest.end()
  })
  await until(() => guest.has('open') && host.has('open'))
  return { host, guest }
}

test('todo llega una vez y en orden aunque los buzones fallen', async t => {
  const { host, guest } = await pair(t, { loss: 0.3 })
  const sent = Array.from({ length: 20 }, (_, i) => 'mensaje ' + i)
  sent.forEach(it => {
    host.send(host.peer(), it)
    guest.send('', it)
  })
  await until(() => guest.texts().length >= 20 && host.texts().length >= 20, 20)
  assert.deepStrictEqual(guest.texts(), sent)
  assert.deepStrictEqual(host.texts(), sent)
})

test('los mensajes largos llegan enteros', async t => {
  const { host, guest } = await pair(t)
  const page = '¡Ñandú 🎲!'.repeat(20000)
  host.send(host.peer(), page)
  await until(() => guest.texts().length)
  assert.strictEqual(guest.texts()[0], page)
})

test('basta con que funcione un buzón', async t => {
  const { host, guest } = await pair(t, { down: ['hivemq', 'mosquitto'] })
  guest.send('', 'hola')
  await until(() => host.texts().length)
})

test('el otro se entera al cerrar, después de recibirlo todo', async t => {
  const { host, guest } = await pair(t)
  host.send(host.peer(), 'adiós')
  host.close(host.peer())
  await until(() => guest.has('closed'))
  assert.deepStrictEqual(guest.texts(), ['adiós'])
  await until(() => host.has('closed'))
})

test('con otro código no se entra', async t => {
  const { host } = await pair(t)
  const stranger = open({ code: 'otro' })
  t.after(() => stranger.end())
  await sleep(300)
  assert.ok(!stranger.has('open'))
  assert.strictEqual(host.events.filter(it => it.type === 'open').length, 1)
})

test('avisa cuando se queda sin buzones y vuelve solo', async t => {
  const { host, guest } = await pair(t)
  net.down = ['wss']
  for (const socket of [...net.sockets]) socket.onclose()
  await until(() => host.events.at(-1).type === 'ready' && !host.events.at(-1).text)
  host.send(host.peer(), 'sigo aquí')
  net.down = []
  await until(() => guest.texts().includes('sigo aquí'), 12)
})

test('sigue si el buzón que usaba deja de entregar mensajes sin avisar', async t => {
  // Al principio solo funciona uno, así que es el que usan los dos.
  const { host, guest } = await pair(t, { mute: ['emqx', 'mosquitto'] })
  net.mute = ['hivemq']
  await sleep(17000)
  assert.ok(!guest.has('closed') && !host.has('closed'))
  guest.send('', 'aquí sigo')
  await until(() => host.texts().includes('aquí sigo'))
})

test('un buzón caído no hace repetir lo que ya ha salido por otro', async t => {
  const { host } = await pair(t, { down: ['emqx'] })
  net.mute = ['hivemq', 'mosquitto']
  net.long = 0
  host.send(host.peer(), 'x'.repeat(5000))
  // El caído falla en este rato, antes de que toque repetir.
  await sleep(1800)
  assert.strictEqual(net.long, 1)
})
