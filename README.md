# Troula Games

Colección de juegos de fiesta para Android pensada para jugar con amigos y familia sin internet. Se podrá compartir un móvil o conectar varios en una red local.

> En desarrollo. La aplicación ya tiene la interfaz común, pero todavía no hay juegos jugables ni conexión entre móviles.

## Instalar

[<img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Consíguela en Obtainium" height="54">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/igonro/troula-games)

Pulsa el botón desde un móvil con [Obtainium](https://github.com/ImranR98/Obtainium) para instalar la aplicación y recibir sus actualizaciones. También puedes descargar el APK desde [Releases](https://github.com/igonro/troula-games/releases/latest). Requiere Android 7 o posterior.

## Desarrollo

La aplicación usa Kotlin y Jetpack Compose. Hacen falta JDK 17 y el SDK de Android, o abrir el proyecto en Android Studio.

```sh
./gradlew installDebug                    # instala la versión de desarrollo en el móvil conectado
./gradlew testDebugUnitTest lintRelease   # ejecuta las pruebas y el análisis estático
```

- [Catálogo de juegos](docs/juegos.md)
- [Publicar una versión](docs/publicar.md)

## Recursos de terceros

- Iconos [Material Symbols](https://github.com/google/material-design-icons), con licencia Apache 2.0.
- Tipografía [Lilita One](https://github.com/google/fonts/tree/main/ofl/lilitaone), con licencia SIL OFL 1.1.
