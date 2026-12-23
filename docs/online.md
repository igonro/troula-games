# Jugar por internet

No hay que configurar nada. Quien crea la sala envía el enlace o enseña el código QR, y los demás entran desde cualquier red, con la aplicación o desde el navegador. En la misma sala puede haber gente en casa y gente lejos.

Sin internet, la sala sigue funcionando en la red local como siempre.

## Cómo funciona

El móvil que crea la sala es el servidor de la partida. Los demás tienen que encontrarlo y hablar con él:

1. **Encontrarse.** Todos se conectan hacia fuera a unos *buzones* públicos y gratuitos (MQTT): [HiveMQ](https://www.hivemq.com/mqtt/public-mqtt-broker/), [EMQX](https://www.emqx.com/en/mqtt/public-mqtt5-broker) y [Mosquitto](https://test.mosquitto.org/). Se usan los tres a la vez y basta con que funcione uno.
2. **Jugar.** En cuanto pueden, los dos móviles pasan a una conexión directa (WebRTC), sin que se note.
3. **Si no se puede conectar directamente o se corta,** la partida sigue por el buzón. Los mensajes van numerados y se repiten hasta que llegan.

Quien entra desde el navegador abre una página publicada en GitHub Pages que solo conecta con el anfitrión. El juego se lo envía el propio anfitrión, así que siempre es el de su versión.

**Privacidad:** lo que pasa por los buzones va cifrado con una clave que sale del código del enlace. Los buzones no pueden leerlo, pero sí ven las direcciones IP de quienes se conectan, igual que cualquier servicio de internet. Quien tenga el enlace puede entrar en la sala mientras esté abierta. El código cambia a las 12 horas.

**Voz:** estos juegos se hablan, así que a distancia hace falta también una llamada de grupo: El impostor, Trazo sospechoso, Pista única, La aldea, En clave, Caos cooperativo y Modo Esmorga. A los demás se puede jugar en silencio, aunque es más divertido con ella.

**En segundo plano:** el anfitrión puede salir un momento de la aplicación, por ejemplo a la llamada, y la sala sigue abierta. Mientras tanto, Android muestra una notificación. Desde Android 13 solo se ve si se permiten las notificaciones de la aplicación, pero la sala sigue abierta igualmente.

## Montar tu propio servidor

Todo lo anterior depende de servicios gratuitos de otros. Si algún día fallan, o si prefieres no usarlos, puedes montar tu propio servidor sin programar. Hace falta una cuenta gratuita de [Cloudflare](https://dash.cloudflare.com/sign-up) y otra de GitHub.

1. Pulsa este botón y sigue los pasos, sin cambiar nada:

   [![Deploy to Cloudflare](https://deploy.workers.cloudflare.com/button)](https://deploy.workers.cloudflare.com/?url=https://github.com/igonro/troula-games/tree/main/online)

2. Al terminar, copia la dirección. Es algo como `troula-online.tu-cuenta.workers.dev`.
3. En la aplicación, abre **Ajustes → Avanzado**, pégala en **Página web** y pulsa **Guardar y comprobar**.

Solo tiene que hacerlo quien crea las salas. A los demás les llega en el enlace.

Ese servidor es a la vez página y buzón, y se suma a los buzones públicos: si uno falla, se sigue con los demás. No guarda nada, y el plan gratuito da de sobra para jugar.

| Ajuste | Cuándo hace falta |
|---|---|
| **Página web** | Para usar tu servidor de Cloudflare o una copia de la página en otro sitio, como el GitHub Pages de tu propia copia del repositorio |
| **Buzón** | Solo si es distinto de la página. Vale un servidor de Cloudflare como el de arriba, o cualquier servidor MQTT con WebSocket seguro escrito con su ruta, como `mqtt.example.com:8884/mqtt` |

## Para desarrolladores

| Archivo | Qué es |
|---|---|
| [`online/public/js/online.js`](../online/public/js/online.js) | La conexión: buzones, cifrado, reenvíos y WebRTC. Lo usan la página y la aplicación, que lo ejecuta en un navegador oculto para no añadir una biblioteca de varios megas |
| [`online/public/index.html`](../online/public/index.html) | La página de los invitados |
| [`online/worker.js`](../online/worker.js) | El servidor opcional de Cloudflare |

```sh
cd online
npm test                              # pruebas de la conexión, con buzones simulados
npm install && npx wrangler dev       # servidor de Cloudflare en este ordenador
```

La página se publica sola en GitHub Pages al cambiar `online/public` en `main`. Las aplicaciones ya instaladas usan la que esté publicada, así que `online.js` debe seguir entendiéndose con las versiones anteriores.
