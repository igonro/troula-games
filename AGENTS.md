# Guía para trabajar en Troula Games

## Producto

- Consulta [el catálogo de juegos](docs/juegos.md) antes de diseñar una mecánica. El ranking refleja una valoración de los juegos.
- Todas las partidas deben funcionar sin internet, cuentas ni servidores externos. Si se usan varios dispositivos, conéctalos en local.
- Incluye en la aplicación los mazos y recursos necesarios para jugar sin conexión.

## Rendimiento y tamaño

- La aplicación debe ser lo más ligera y rápida posible, y funcionar con fluidez incluso en móviles muy modestos o antiguos.
- El APK publicado no puede superar 25 MB en esta rama experimental del rediseño. La CI lo comprueba. Procura quedarte muy por debajo.
- Antes de añadir una dependencia o un recurso pesado, comprueba cuánto aumenta el APK y busca una alternativa más ligera. Prefiere vectores a imágenes.
- Evita trabajo pesado al arrancar, en el hilo principal y en cada fotograma.

## Novedades

- Al implementar cambios y antes de subirlos, revisa [CHANGELOG.md](CHANGELOG.md). Añade o actualiza las entradas de `## [Sin publicar]` en el mismo commit que el cambio.
- Escribe en español para quien juega. Cuenta qué puede hacer ahora o qué problema se ha resuelto, con frases breves, sin tecnicismos y agrupando cambios relacionados. Usa títulos `### ✨ Nuevo`, `### 🚀 Mejoras` o `### 🐛 Correcciones` y una línea por novedad que empiece por `- `.
- Procura que cada versión con cambios visibles tenga al menos una novedad. No hace falta enumerarlo todo. Si solo cambian la documentación o detalles internos, o se publica por error sin cambios para quien juega, deja la sección vacía si no había novedades pendientes. La publicación añade la versión y la fecha automáticamente y omite las versiones sin novedades.

## Trabajo en el repositorio

- Cuando se pida subir cambios, haz commit y push directamente a `main`, sin ramas ni pull requests, salvo que se indique lo contrario.
- Aplica automáticamente Conventional Commits a cada mensaje de commit y escríbelo en inglés.
- Sigue los principios KISS y YAGNI. Elige la solución más sencilla que cubra los requisitos actuales y evita añadir funcionalidades o abstracciones para necesidades hipotéticas.
