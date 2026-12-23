// Servidor propio opcional para jugar por internet: sirve la página de los invitados y hace de buzón. Ver docs/online.md.
//
// El buzón es el trozo de MQTT que usa public/js/online.js, con un objeto por sala. No guarda nada y tampoco puede leer los
// mensajes, porque van cifrados con una clave que solo está en el enlace.
import { DurableObject } from 'cloudflare:workers'

const MAX_MESSAGE = 128 * 1024
const MAX_CONNECTIONS = 64

export class Room extends DurableObject {
  fetch() {
    if (this.ctx.getWebSockets().length >= MAX_CONNECTIONS) return new Response(null, { status: 503 })
    const [client, server] = Object.values(new WebSocketPair())
    // Así el objeto puede dormirse entre mensajes sin cortar las conexiones, y casi no gasta.
    this.ctx.acceptWebSocket(server)
    return new Response(null, { status: 101, webSocket: client, headers: { 'Sec-WebSocket-Protocol': 'mqtt' } })
  }

  webSocketMessage(socket, data) {
    if (typeof data === 'string' || data.byteLength > MAX_MESSAGE) return socket.close(1009)
    const bytes = new Uint8Array(data)
    let at = 1
    while (bytes[at++] & 128);
    const text = from => new TextDecoder().decode(bytes.subarray(from + 2, from + 2 + (bytes[from] << 8 | bytes[from + 1])))
    switch (bytes[0] >> 4) {
      case 1: // Conectar.
        return socket.send(new Uint8Array([0x20, 2, 0, 0]))
      case 8: // Recibir los mensajes de un tema.
        socket.serializeAttachment(text(at + 2))
        return socket.send(new Uint8Array([0x90, 3, bytes[at], bytes[at + 1], 0]))
      case 3: // Publicar.
        for (const other of this.ctx.getWebSockets()) if (other.deserializeAttachment() === text(at)) other.send(data)
        return
      case 12: // Sigo aquí.
        return socket.send(new Uint8Array([0xD0, 0]))
    }
  }
}

export default {
  fetch(request, env) {
    if (request.headers.get('Upgrade') !== 'websocket') return new Response(null, { status: 404 })
    return env.ROOM.get(env.ROOM.idFromName(new URL(request.url).pathname)).fetch(request)
  },
}
