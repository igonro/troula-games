# Jugar por internet

No hay que configurar nada. Quien crea la sala envía el enlace o enseña el código QR, y los demás entran desde cualquier red, con la aplicación o desde el navegador. En la misma sala puede haber gente en casa y gente lejos.

Sin internet, la sala sigue funcionando en la red local como siempre.

## Cómo funciona

El móvil que crea la sala es el servidor de la partida. Los demás tienen que encontrarlo y hablar con él:

1. **Encontrarse.** Todos se conectan hacia fuera a unos *buzones* (MQTT): el nuestro, que es [este servidor](#montar-tu-propio-servidor), y tres públicos y gratuitos de respaldo, [HiveMQ](https://www.hivemq.com/mqtt/public-mqtt-broker/), [EMQX](https://www.emqx.com/en/mqtt/public-mqtt5-broker) y [Mosquitto](https://test.mosquitto.org/). Se conecta a todos a la vez y basta con que funcione uno. Si puede elegir, usa el nuestro.
2. **Jugar.** En cuanto pueden, los dos móviles pasan a una conexión directa (WebRTC), sin que se note.
3. **Si no se puede conectar directamente o se corta,** la partida sigue por el buzón. Los mensajes van numerados y se repiten hasta que llegan.

Quien entra desde el navegador abre una página publicada en GitHub Pages que solo conecta con el anfitrión. El juego se lo envía el propio anfitrión, así que siempre es el de su versión.

**Privacidad:** lo que pasa por los buzones va cifrado con una clave que sale del código del enlace. Los buzones no pueden leerlo, pero sí ven las direcciones IP de quienes se conectan, igual que cualquier servicio de internet. Quien tenga el enlace puede entrar en la sala mientras esté abierta. El código cambia a las 12 horas.

**Voz:** estos juegos se hablan, así que a distancia hace falta también una llamada de grupo: El impostor, Trazo sospechoso, Pista única, La aldea, En clave y Caos cooperativo. El Modo Esmorga se puede jugar sin hablar quitando «Podemos hablar» al prepararlo. A los demás se puede jugar en silencio, aunque es más divertido con ella.

**En segundo plano:** el anfitrión puede salir un momento de la aplicación, por ejemplo a la llamada, y la sala sigue abierta. Mientras tanto, Android muestra una notificación. Desde Android 13 solo se ve si se permiten las notificaciones de la aplicación, pero la sala sigue abierta igualmente.

## Salas públicas

El anfitrión elige en la sala quién puede entrar: **Cualquiera**, **Con el enlace** (lo normal) o **Nadie más**, que no deja pasar ni a quien tenga la invitación. Quien ya estaba dentro siempre puede volver.

Una sala pública se anuncia cada pocos segundos en los tres buzones públicos, y desaparece de la lista en cuanto deja de hacerlo. No hay ningún servidor que guarde la lista. Se ve en **Conectar móviles → Salas públicas** y en la página web.

- El anuncio va **sin cifrar**: lleva el código de la sala, el nombre y el personaje del anfitrión, cuánta gente hay y a qué se juega. No lleva fotos ni usuarios de X, que solo ven quienes entran.
- Al jugar, los móviles se conectan directamente entre ellos, así que un desconocido con conocimientos puede averiguar la dirección IP de los demás. La aplicación lo avisa.
- El código de la sala no cambia al dejar de ser pública. Para que no entre quien ya la haya visto, hay que elegir **Nadie más**.
- Echar a alguien impide que vuelva desde ese móvil, pero no hay cuentas: si borra sus datos, puede volver a intentarlo. Contra eso también sirve **Nadie más**.
- No hay moderación. Los nombres los escribe cada uno.

**Ceder la sala.** El anfitrión puede pasarle el puesto a quien use la aplicación. Si acepta, la sala sigue en su móvil con el mismo código y los demás se reconectan solos. Se hace entre partidas, porque la partida en curso vive en el móvil del anfitrión.

## Perfil y foto de X

El nombre, el personaje y el usuario de X se guardan en el móvil de cada uno y solo se envían a la sala en la que se entra. La foto de X se descarga con [unavatar.io](https://unavatar.io), que recibe el usuario y la dirección IP, y solo cuando se elige usarla. Su plan gratuito permite 25 descargas al día por conexión. Después, la foto queda guardada y se pasa de móvil a móvil. **No se comprueba que la cuenta sea de quien la escribe.**

## Compartir un personaje

El personaje entero va dentro del enlace, así que no se guarda en ningún servidor ni caduca: `https://igonro.github.io/troula-games/p/#nombre.código`. Es el mismo enlace para todos:

- **Con la aplicación**, se abre directamente el personaje, para guardarlo o ponérselo.
- **Sin ella**, se abre una página que lo enseña y lo guarda en ese navegador. Aparece en los predefinidos al entrar en una sala por internet.
- **En una sala por wifi**, el navegador entra por otra dirección y no ve lo guardado. Ahí se usa **Predefinidos → + → Pegar un enlace**.

Siempre usa nuestra página, aunque en los ajustes haya otra. Android solo abre la aplicación desde una dirección que la reconozca como suya, y eso lo dice [un archivo](https://igonro.github.io/.well-known/assetlinks.json) del repositorio [igonro.github.io](https://github.com/igonro/igonro.github.io). Si cambia la clave con la que se firma la aplicación, hay que cambiarlo también.

## Montar tu propio servidor

No hace falta para jugar. Si algún día fallan los buzones normales, o si prefieres usar uno tuyo, puedes montar tu propio servidor sin programar. Hace falta una cuenta gratuita de [Cloudflare](https://dash.cloudflare.com/sign-up) y otra de GitHub.

1. Pulsa este botón y sigue los pasos, sin cambiar nada:

   [![Deploy to Cloudflare](https://deploy.workers.cloudflare.com/button)](https://deploy.workers.cloudflare.com/?url=https://github.com/igonro/troula-games/tree/main/online)

   Si te pide elegir un repositorio, no elijas ninguno: vuelve aquí y pulsa el botón otra vez. Puede pasar al conectar GitHub por primera vez.
2. Al terminar, copia la dirección. Es algo como `troula-online.tu-cuenta.workers.dev` y está en el [panel de Cloudflare](https://dash.cloudflare.com/?to=/:account/workers-and-pages), en **troula-online → Dominios**. Si pone «Deshabilitado», espera un minuto y recarga la página.
3. En la aplicación, abre **Ajustes → Avanzado**, pégala en **Página web** y pulsa **Guardar y comprobar**.

Solo tiene que hacerlo quien crea las salas. A los demás les llega en el enlace.

Ese servidor es a la vez página y buzón. No sirve para anunciar salas públicas, que siguen saliendo por los buzones de todos. Se usa antes que los demás buzones y, si falla, se sigue con ellos. No guarda nada, y el plan gratuito da de sobra para jugar.

| Ajuste | Cuándo hace falta |
|---|---|
| **Página web** | Para usar tu servidor de Cloudflare o una copia de la página en otro sitio, como el GitHub Pages de tu propia copia del repositorio |
| **Buzón** | Solo si es distinto de la página. Vale un servidor de Cloudflare como el de arriba, o cualquier servidor MQTT con WebSocket seguro escrito con su ruta, como `mqtt.example.com:8884/mqtt` |

## Para desarrolladores

| Archivo | Qué es |
|---|---|
| [`online/public/js/online.js`](../online/public/js/online.js) | La conexión: buzones, cifrado, reenvíos y WebRTC. Lo usan la página y la aplicación, que lo ejecuta en un navegador oculto para no añadir una biblioteca de varios megas |
| [`online/public/index.html`](../online/public/index.html) | La página de los invitados |
| [`online/public/p/`](../online/public/p) | La página de los enlaces de personajes. `personajes.js` sale de la aplicación, y una prueba avisa si se queda antiguo |
| [`online/worker.js`](../online/worker.js) | El servidor opcional de Cloudflare |

```sh
cd online
npm test                              # pruebas de la conexión, con buzones simulados
npm install && npx wrangler dev       # servidor de Cloudflare en este ordenador
```

La página se publica sola en GitHub Pages al cambiar `online/public` en `main`. Las aplicaciones ya instaladas usan la que esté publicada, así que `online.js` debe seguir entendiéndose con las versiones anteriores.
