# Privacidad

Troula Games no tiene cuentas, anuncios ni estadísticas de uso. Para jugar por internet hay un servidor nuestro que pasa los mensajes de un móvil a otro: no los guarda ni puede leerlos.

## Qué se guarda en tu móvil

Tu nombre, tus personajes, tus ajustes y, si los pones, tu usuario y tu foto de X. Se borran al desinstalar la aplicación. Quien entra desde el navegador los tiene guardados en ese navegador.

## Qué se envía

| Cuándo | Qué | A quién |
|---|---|---|
| Al entrar en una sala | Tu nombre, tu personaje, tu usuario y tu foto de X si los usas, y lo que haces en la partida | A los móviles de la sala |
| Al jugar por internet | Los mensajes de la partida, cifrados, y tu dirección IP | A los servicios que ponen en contacto los móviles: nuestro servidor, que está en Cloudflare, y otros públicos de respaldo (HiveMQ, EMQX y Mosquitto) |
| Al jugar por internet | Tu dirección IP | A Cloudflare y Google, que ayudan a conectar los móviles directamente, y a los demás móviles de la sala |
| Al abrir una sala pública | El nombre y el personaje del anfitrión, cuánta gente hay y a qué se juega, **sin cifrar** | A cualquiera que mire la lista |
| Al entrar desde el navegador con un enlace | Tu dirección IP | A GitHub, donde está la página |
| Al abrir en el navegador el enlace de un personaje | Tu dirección IP. El personaje va en el enlace y no se envía | A GitHub, donde está la página |
| Al poner tu foto de X | Tu usuario y tu dirección IP | A [unavatar.io](https://unavatar.io) |
| Al buscar actualizaciones | Tu dirección IP | A GitHub. Se puede desactivar en Ajustes |

En la red local, la partida no sale de vuestro wifi. [Más detalles de cómo funciona a distancia](online.md).

## Qué permisos pide

- **Cámara:** solo para escanear el código QR de una sala. No guarda ni envía imágenes.
- **Dispositivos cercanos, red local o ubicación**, según la versión de Android: para crear el wifi de la partida y encontrar salas. La aplicación no usa tu ubicación.
- **Instalar aplicaciones:** para actualizarse a sí misma.
