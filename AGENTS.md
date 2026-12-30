# Guía para trabajar en Troula Games

## Producto

- Consulta [el catálogo de juegos](docs/juegos.md) antes de diseñar una mecánica. El ranking refleja una valoración de los juegos.
- Cada juego debe permitir tantas de estas modalidades como tenga sentido. Si alguna es inviable, se deja en las demás:
  - **Con un solo móvil**, pasándolo o compartiendo la pantalla.
  - **Cada uno con su móvil**, aunque haga falta estar juntos o hablando en una llamada.
  - **Por internet**, a distancia. [Así funciona](docs/online.md).
- Lo que se juega con un solo móvil o en la misma red debe funcionar sin internet. Incluye en la aplicación los mazos y recursos que necesite.
- Antes de añadir un mazo o recurso, calcula para cuántas partidas da sin repetirse y cómo de malo sería que se repitiera. Consulta con el usuario el tamaño que hace falta. Si al repetirse una palabra o pregunta el juego pierde la gracia, porque responder ya es facilísimo, el mazo debe dar para cientos o miles de partidas sin repetir.

## Rendimiento y tamaño

- La aplicación debe ser lo más ligera y rápida posible, y funcionar con fluidez incluso en móviles muy modestos o antiguos.
- El APK publicado no puede superar 10 MB. La CI lo comprueba. Si algo aporta grandes beneficios y no cabe, no lo descartes sin más: propón al usuario subir el límite y explícale qué se gana y cuánto ocupa.
- Antes de añadir una dependencia o un recurso pesado, comprueba cuánto aumenta el APK y busca una alternativa más ligera. Prefiere vectores a imágenes.
- Evita trabajo pesado al arrancar, en el hilo principal y en cada fotograma.

## Estilo visual

- Toda la aplicación tiene un solo estilo, el del Modo Esmorga. Antes de crear o cambiar una pantalla, un dibujo, un color o un botón, lee [docs/diseno.md](docs/diseno.md), sobre todo «Un solo estilo», «Escenarios en 2,5D y pixel art» y «Qué evitar».
- Usa las piezas y los colores de `Estilo.kt` y `Buttons.kt`. Si una pieza existe ahí y también en Material (`Text`, `Surface`, `AlertDialog`, `Switch`…), usa la nuestra: no importes la de Material. No inventes colores, bordes ni botones para una sola pantalla.
- Quien juega desde el navegador ve lo mismo: lleva cada cambio visual también a `app/src/main/res/raw/web.html`.
- Mira el resultado en capturas, con el tema claro y el oscuro, en 360×640 y con la letra al 130 %.
- No cambies el estilo por iniciativa propia. Si algo no encaja en él, propónlo y espera a que se apruebe. Al aprobarse, actualiza `docs/diseno.md` en el mismo commit.
- Enseña los cambios visuales al usuario según su tamaño. Si dudas entre dos, elige el mayor. La skill [propuesta-visual](.agents/skills/propuesta-visual/SKILL.md) explica cómo sacar las capturas y montar el informe:
  - **Grandes** (una pantalla nueva o rehecha, algo que afecta a varias pantallas o un cambio de estilo): antes de darlos por buenos, prepara un informe HTML con el estado actual y varias opciones, con capturas reales. Explica cada opción, di cuál recomiendas y deja elegir, comentar y copiar las respuestas. No hagas commit hasta que elija.
  - **Medianos** (cambia el aspecto de una parte de una pantalla): enseña capturas del antes y el después, y espera su visto bueno antes de subirlos.
  - **Pequeños** (corregir un texto cortado, un margen o un color equivocado): hazlos y cuéntalo.
- Guarda los informes y las capturas fuera del repositorio.

## Novedades

- Al implementar cambios y antes de subirlos, revisa [CHANGELOG.md](CHANGELOG.md). Añade o actualiza las entradas de `## [Sin publicar]` en el mismo commit que el cambio.
- Escribe en español para quien juega. Cuenta qué puede hacer ahora o qué problema se ha resuelto, con frases breves, sin tecnicismos y agrupando cambios relacionados. Usa títulos `### ✨ Nuevo`, `### 🚀 Mejoras` o `### 🐛 Correcciones` y una línea por novedad que empiece por `- `.
- Procura que cada versión con cambios visibles tenga al menos una novedad. No hace falta enumerarlo todo. Si solo cambian la documentación o detalles internos, o se publica por error sin cambios para quien juega, deja la sección vacía si no había novedades pendientes. La publicación añade la versión y la fecha automáticamente y omite las versiones sin novedades.

## Trabajo en el repositorio

- Cuando se pida subir cambios, haz commit y push directamente a `main`, sin ramas ni pull requests, salvo que se indique lo contrario.
- Aplica automáticamente Conventional Commits a cada mensaje de commit y escríbelo en inglés.
- Sigue los principios KISS y YAGNI. Elige la solución más sencilla que cubra los requisitos actuales y evita añadir funcionalidades o abstracciones para necesidades hipotéticas.
