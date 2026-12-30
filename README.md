# Troula Games

Colección de juegos de fiesta para Android para jugar con amigos y familia, juntos o a distancia. Se puede compartir un móvil o conectar varios, en la red local y sin internet, o cada uno desde su casa. Solo hace falta la aplicación en el móvil que crea la sala: quien tenga un iPhone o no quiera instalarla entra desde el navegador con un enlace o un código QR.

**Sin servidor central:** la partida la lleva el móvil que crea la sala. [Así funciona por internet](docs/online.md).

**Salas:** se entra con un enlace, o se abren a cualquiera como salas públicas. El anfitrión puede echar a alguien, cerrar la entrada o ceder el puesto.

**Sin router:** en **Conectar móviles → Crear sala**, elige **Crear wifi para jugar**. Si tienes datos móviles, está en **Más formas de invitar**. La red local no comparte tus datos y puede desconectarte del wifi anterior. Mientras esté activa, el móvil que la creó debe seguir siendo el anfitrión.

- Con Troula, pulsa **Escanear QR**, apunta al código de la sala y acepta la conexión de Android.
- Sin la aplicación, pide al anfitrión que pulse **Entrar sin la app**. Escanea con la cámara primero el wifi y después la sala. Mantén la conexión aunque el móvil avise de que no hay internet.
- Si ya estáis en el mismo wifi, podéis entrar desde la lista de salas cercanas o usar la dirección local. La cámara es opcional. En Android 10–12 la creación del wifi puede requerir activar la ubicación.

**Competiciones:** el Modo Esmorga junta versiones cortas de los juegos en trece mapas de Galicia con dado, cruces, furanchos y vieiras, que recorres con el personaje que te hayas creado, todos contra todos o por equipos. El Torneo Troula encadena pruebas al azar con una sola clasificación.

**Minijuegos:** diez piques de reflejos, memoria y puntería de menos de un minuto.

**Juegos:** Censurados, El impostor, De más a menos, En la frente, Teléfono escacharrado, Del 1 al 10, Sintonía, La bomba, Trazo sospechoso, Houston, Bingo, Dados mentirosos, La maleta, ¡Suéltala!, ¿Cuánto es?, ¡A la carrera!, Flores y calaveras, Sabelotodo (también con Gatillo rápido), Pista única, Menuda trola, Oveja negra, La aldea, En clave, De la A a la Z, Tutti frutti, Caos cooperativo, Garabato, La ruleta, La sexta pringa, Ojo de lince, ¡Al abordaje!, ¡Tocado!, Orden en la sala, El detective y ¿Qué prefieres?

[Novedades de cada versión](CHANGELOG.md) · También disponibles sin conexión en **Ajustes → Novedades**.

## Instalar

[<img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Consíguela en Obtainium" height="54">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.igonro.troulagames%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Figonro%2Ftroula-games%22%2C%22author%22%3A%22igonro%22%2C%22name%22%3A%22Troula%20Games%22%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22versionDetection%5C%22%3Atrue%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5Etroula-games-.%2Aapk%24%5C%22%2C%5C%22about%5C%22%3A%5C%22Juegos%20de%20fiesta%20para%20jugar%20sin%20internet.%5C%22%7D%22%7D)

Pulsa el botón desde un móvil con [Obtainium](https://github.com/ImranR98/Obtainium) para instalar la aplicación, o descarga el APK desde [Releases](https://github.com/igonro/troula-games/releases/latest). Requiere Android 10 o posterior.

Al abrirse, la aplicación mira como mucho cada 6 horas si hay una versión nueva en Releases y se puede actualizar desde ella misma. Se puede desactivar en Ajustes.

## Desarrollo

La aplicación usa Kotlin y Jetpack Compose. Hacen falta JDK 17 y el SDK de Android, o abrir el proyecto en Android Studio.

```sh
./gradlew installDebug                    # instala la versión de desarrollo en el móvil conectado
./gradlew testDebugUnitTest lintRelease   # ejecuta las pruebas y el análisis estático
```

- [Catálogo de juegos](docs/juegos.md)
- [Jugar por internet](docs/online.md)
- [Publicar una versión](docs/publicar.md)

## Recursos de terceros

- Iconos [Material Symbols](https://github.com/google/material-design-icons), con licencia Apache 2.0.
- Tipografía [Lilita One](https://github.com/google/fonts/tree/main/ofl/lilitaone), con licencia SIL OFL 1.1.
