# Guía para trabajar en Troula Games

## Producto

- Consulta [el catálogo de juegos](docs/juegos.md) antes de diseñar una mecánica. El ranking refleja una valoración de los juegos.
- Todas las partidas deben funcionar sin internet, cuentas ni servidores externos. Si se usan varios dispositivos, conéctalos en local.
- Incluye en la aplicación los mazos y recursos necesarios para jugar sin conexión.

## Rendimiento y tamaño

- La aplicación debe ser lo más ligera y rápida posible, y funcionar con fluidez incluso en móviles muy modestos o antiguos.
- El APK publicado no puede superar 5 MB. La CI lo comprueba. Procura quedarte muy por debajo.
- Antes de añadir una dependencia o un recurso pesado, comprueba cuánto aumenta el APK y busca una alternativa más ligera. Prefiere vectores a imágenes.
- Evita trabajo pesado al arrancar, en el hilo principal y en cada fotograma.

## Trabajo en el repositorio

- Cuando se pida subir cambios, haz commit y push directamente a `main`, sin ramas ni pull requests, salvo que se indique lo contrario.
- Aplica automáticamente Conventional Commits a cada mensaje de commit y escríbelo en inglés.
- Sigue los principios KISS y YAGNI. Elige la solución más sencilla que cubra los requisitos actuales y evita añadir funcionalidades o abstracciones para necesidades hipotéticas.
