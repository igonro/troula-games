---
name: propuesta-visual
description: >-
  Enseña al usuario un cambio visual de Troula Games antes de darlo por bueno: capturas reales de la aplicación y del
  navegador, antes y después, e informe HTML con varias opciones para elegir y comentar. Úsala al crear o cambiar una
  pantalla, un dibujo, un color o un botón, al comprobar cómo queda algo o cuando pidan capturas, opciones o propuestas.
---

# Propuesta visual

[AGENTS.md](../../../AGENTS.md) dice qué cambios hay que enseñar y cómo, según su tamaño. [docs/diseno.md](../../../docs/diseno.md) dice qué estilo seguir: léelo antes de diseñar nada.

## Capturas

No hace falta móvil ni emulador. La carpeta va siempre fuera del repositorio. Si el usuario no dice otra, usa `~/Documentos/troula-games/<tema>/`.

```sh
C=.agents/skills/propuesta-visual/scripts/capturas.sh
I=~/Documentos/troula-games/<tema>
$C $I antes MENU/inicio DADOS           # lo de ahora
$C $I a MENU/inicio DADOS               # con la opción A puesta en el código
$C $I a --claro MENU/inicio             # tema claro
$C $I a --letra MENU/inicio DADOS/06    # letra al 130 %
$C $I a --web DADOS                     # navegador, después de haber sacado DADOS en la aplicación
```

| Pantalla | Qué sale |
|---|---|
| `MENU` | `inicio`, `inicio_noche`, `juegos`, `ajustes`, `ajustes_final`, `acerca_de`, `acerca_de_final`, `licencia`, `perfil`, `personaje` |
| `MAPAS` | El mapa elegido en la ficha del Modo Esmorga: `MAPAS/AROUSA`…, y `AZAR` |
| `PERSONAJES` | `predefinidos`, `opciones`, `mas`, `pegar`, `nuevo`, `guardado` |
| `SALA` | `conectar`, `sala`, `ficha`, `preparar`, `partida`, `opciones`, `reglas`, `salir` |
| `UNMOVIL` | Los juegos de un solo móvil: `BOMBA`, `BOMBA_preparar`… |
| `FICHA` | La ficha de cada juego: `FICHA/DADOS`… |
| `DADOS`, `ESMORGA`… | Los momentos distintos de una partida entera, numerados. El nombre es el de `Game` en `Game.kt` |

- **Pide solo las pantallas que cambian.** Un par de juegos tardan menos de un minuto; todos, uno o dos.
- **Saca el antes antes de tocar el código.** Si ya lo has tocado, `--commit HEAD`.
- Las partidas se guardan en `estados/` la primera vez y después se reutilizan, para comparar siempre el mismo momento. Si cambias lo que un juego manda a los móviles, borra la carpeta de ese juego y repite también el antes.
- Para ver la franja de las esperas, añade al estado guardado un `alarm` con los campos de `Alarm` en `Deadlines.kt`.
- Si no cambia nada, las capturas salen idénticas. Las excepciones son las de `SALA`, con bots al azar, y `UNMOVIL/PREFIERES`, con un dilema al azar.
- Los nombres y las variantes van en carpetas: `img/a/claro/MENU/inicio.png`.
- Si una línea empieza por `FALLO`, esa captura no ha salido o algo se sale de la pantalla. Míralo antes de seguir.
- Para una pantalla que no está, añádela a [Capturas.kt](../../../app/src/test/java/io/github/igonro/troulagames/Capturas.kt).
- No sirven para juzgar movimiento, sonido ni rendimiento. Si importa, dilo y propón probarlo en un móvil.

**Mira tú cada captura antes de enseñarla.** Busca textos cortados, cosas tapadas o que se salen, poco contraste y huecos raros. Corrígelo primero: el usuario elige entre opciones terminadas.

## Cambio mediano

Enseña en la conversación el antes y el después, con el mismo tamaño y momento, y di en una o dos frases qué cambia. Pon también la variante que más pueda fallar: tema claro, letra grande o navegador. No lo subas hasta que dé el visto bueno.

## Cambio grande

1. **Antes.** Comprueba con `git status` que no hay cambios de otros. Saca las capturas de lo que hay.
2. **Opciones.** Prepara de dos a cuatro que se diferencien de verdad, no tres tonos del mismo color. Hazlas en el código, una a una: captúrala, guárdala con `git diff > $I/a.patch` y quítala antes de empezar la siguiente. No quites cambios que no sean tuyos.
3. **Informe.** La primera captura copia la plantilla a la carpeta. Edita solo `informe.js`:
   - Un apartado por decisión, con pocas decisiones por informe.
   - En cada opción, qué se gana y qué se pierde. Una sola recomendada, y por qué.
   - Incluye «Dejarlo como está» si es razonable.
   - Textos cortos, en español y sin tecnicismos.
4. **Repasa** `index.html` en un navegador, también en ancho de móvil. Si falta una captura, sale «Falta…» en su sitio.
5. **Enséñalo.** Da la ruta del informe, tu recomendación y lo que no hayas podido comprobar. Deja puesta en el código la recomendada, sin commit.
6. **Siguiente ronda.** El usuario pega sus decisiones en la conversación. Aplícalas y, si queda algo por decidir, repite con un `id` nuevo en `informe.js`. En los comentarios suele estar lo más importante: respóndelos todos.
7. **Al terminar.** Quita del código lo que no se ha elegido, lleva el cambio a `web.html`, actualiza `docs/diseno.md` si cambia el estilo y pasa las pruebas. Haz commit solo cuando lo pida.
