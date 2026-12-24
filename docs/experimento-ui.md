# Experimento de interfaz (rama `t3/rediseno-experimental-opus-5-5`)

Rediseño para que cada juego parezca lo que es: cartas que son cartas, dados que ruedan, cables que se cortan. Hay menos texto y más cosas que se ven. Se instala aparte como «Troula Opus» (`io.github.igonro.troulagames.opus`, versión 0.38.3-opus), sin buscar actualizaciones.

## Qué dicen las fuentes

- **La memoria de trabajo guarda unos 4 elementos, no 7.** Cowan (2001) reúne los estudios y llega a 3–5 «paquetes». El 7 de Miller era más una figura retórica. [Cowan 2001](https://pubmed.ncbi.nlm.nih.gov/11515286/). La memoria visual también ronda 4 objetos [(Luck y Vogel 1997)](https://www.nature.com/articles/36846), aunque la cifra exacta se discute.
  - *Cuidado:* esto es lo que se recuerda sin mirarlo, no cuántas cosas caben en una pantalla. Lo que está a la vista no hay que recordarlo, porque se reconoce [(NN/g)](https://www.nngroup.com/articles/short-term-memory-and-web-usability/).
- **Agrupar ayuda.** Varias piezas agrupadas cuentan como una sola [(NN/g, chunking)](https://www.nngroup.com/articles/chunking/).
- **Lo que sobra cuesta.** El desorden y los adornos que no informan añaden carga sin aportar nada [(NN/g)](https://www.nngroup.com/articles/minimize-cognitive-load/).
  - El desorden visual hace más lenta la búsqueda [(Rosenholtz et al. 2007)](https://dspace.mit.edu/handle/1721.1/37593).
  - Quitar material accesorio mejora la comprensión: es el principio de coherencia de Mayer [(Mayer)](https://www.cambridge.org/core/books/abs/multimedia-learning/coherence-principle/4E80B70CB76E2166B76E5653EBDE7D3E).
- **Cada opción de más alarga la decisión.** El tiempo crece con el logaritmo del número de opciones [(Hick 1952)](https://www.pubmed.gov/28434379/).
- **Lo distinto salta a la vista.** Lo que se diferencia en un solo rasgo, como el color, destaca enseguida. Si se diferencia por una combinación de rasgos, hay que buscarlo uno a uno [(Treisman y Gelade 1980)](https://www.cs.princeton.edu/courses/archive/spring08/cos598B/Readings/TreismanGelade1980.pdf).
- **Movimiento.** Lo que empieza a moverse capta la atención, lo que ya se movía no [(Abrams y Christ 2003)](https://pubmed.ncbi.nlm.nih.gov/12930472/).
  - Las animaciones deben servir para algo, como dar respuesta a lo que se hace [(NN/g)](https://www.nngroup.com/articles/animation-purpose-ux/).
  - Deben durar entre 100 y 500 ms, menos cuanto más frecuentes sean [(NN/g)](https://nngroup.com/articles/animation-duration).
- **Accesibilidad.**
  - Respetar a quien quita las animaciones [(WCAG 2.3.3)](https://w3.org/WAI/WCAG21/Understanding/animation-from-interactions).
  - Lo que se arrastra debe poder hacerse también con un toque [(WCAG 2.5.7)](https://www.w3.org/WAI/WCAG22/Understanding/dragging-movements).

## Reglas que se han aplicado

1. **Un solo foco por pantalla** (la carta, el dado, el dial) y como mucho una acción principal.
2. **Franja de turno y una o dos pistas cortas.** No se repite lo que ya dice la franja.
3. **Enseñar en vez de contar.** Por ejemplo, corazones en lugar de «2 vidas», un mazo con su número o el rosco con sus colores.
4. **Pocas opciones a la vez.** Se agrupan las que van juntas: mandos de dos en dos, cartas en abanico.
5. **Un solo elemento destacado**, por color o porque está levantado, nunca varios a la vez.
6. **Movimiento solo cuando pasa algo**, entre 100 y 500 ms y una vez por suceso, sin bucles. Ejemplos: repartir una carta, rodar un dado, voltear una casilla o una marca que salta.
   - La tirada de dados dura unos 0,7 s porque la espera forma parte del juego.
7. **Confeti solo al terminar una partida o una misión** (unos 1,8 s y una vez).
8. **Sin animaciones si el sistema las quita**: en Android, la escala de animación a 0; en la web, `prefers-reduced-motion`.
9. **Todo lo que se arrastra también se hace tocando**, y todo lo dibujado tiene texto para el lector de pantalla.
10. **El papel, el tapete y el metal se ven igual en tema claro y oscuro.** El resto sigue el tema.

## Piezas nuevas

`Pieces.kt` (app) y `web.html` (web) pintan las mismas piezas:

- Cartas de papel y mano en abanico: se ordena arrastrando o con flechas, y se juega con un botón.
- Mazo, carta que se voltea, dados con puntos y tirada, cables que se cortan, pulsador, luces, teclado, pantalla LCD y bomba con su estallido.
- Tarjeta redonda de símbolos, rosco, confeti, puntos que saltan y fondos de mesa (tapete, mar, consola y papel).

## Qué cambia en cada juego

| Juego | Cambio |
|---|---|
| ¡Al abordaje! | Mano en abanico ordenable, mazo boca abajo con las cartas que quedan y cartas vistas con el catalejo. |
| Dados mentirosos | Dados de verdad que ruedan, apuesta tocando el dado y las tiradas de todos al descubrir. |
| Houston | Cables que se cortan, pulsador con contador, luces con teclado, pantalla de palabras y radar. El manual va en papel. |
| La sexta pringa | Filas de cartas en el tapete, mano en abanico y carta «Coger» para llevarse una fila. |
| Flores y calaveras | Montones de cartas por persona, que se levantan tocándolos. Mano para poner. |
| Ojo de lince | Tarjetas redondas con los símbolos repartidos. |
| ¡Tocado! | Mar de verdad para la flota. |
| La maleta | La carta robada llega a la mesa. |
| ¡A la carrera! | El dado de la tirada, del color del corredor. |
| Censurados | Carta con las prohibidas en rojo, que llega a la mesa. |
| El impostor, La aldea | La carta secreta se voltea. Cada papel de La aldea tiene su dibujo. |
| De más a menos | Mazo con las cartas que quedan. |
| Sintonía | Dial con esfera, marcas y aguja roja. Las zonas aparecen al descubrirse. |
| La bomba | Bomba encendida (la chispa salta con cada tic sin revelar el tiempo), ¡BUM! con estallido, vidas con corazones y letras como teclas. |
| La ruleta | Panel de concurso con casillas que se voltean. |
| De la A a la Z | Rosco de letras. |
| ¡Suéltala! | Fichas de madera. |
| Del 1 al 10 | El número secreto en una carta. |
| El detective | El caso, en papel. |
| En clave | Cartas de palabra en el tapete, que se voltean al descubrirse. |
| Caos cooperativo | Consola de nave: orden en pantalla verde, palancas, pulsadores y teclas. |
| Teléfono escacharrado, Garabato, Trazo sospechoso | Hoja de papel y rotuladores. |
| Bingo | La bola llega rodando y las marcas son de rotulador. |
| Modo Esmorga | Dados de marfil que ruedan. |
| Todos | Confeti al acabar la partida y puntos que saltan al ganarlos. |

## Bots para probar sin más gente

En el vestíbulo, el anfitrión puede pulsar «🤖 Añadir bot» (también sale en la ficha y en la preparación de un juego si falta gente). Cada bot es un jugador más con nombre de robot, como «🤖 Lola». Solo existe en el móvil del anfitrión y nunca pasa por la red. Si la sala está llena de bots y entra una persona, el último bot le deja el sitio. En la partida, cada bot mira solo su propia vista (`RoomGame.view`) y manda una acción válida tras una pausa de 1 a 3 segundos, más larga en los juegos en los que se habla (`Bots.kt`). En los juegos de `ScreenBuilder` elige entre lo que la pantalla deja tocar. Las salas propias (El impostor, La aldea, Teléfono, Garabato, Pista única, En clave, Caos…) tienen una regla sencilla cada una: palabras de los mazos, garabatos al azar y votos al azar. En Houston, el bot astronauta «oye» la solución con `botHint` y a veces se equivoca; en Caos cooperativo, cada bot oye las órdenes que tocan a sus mandos. Desde el icono del robot de la cabecera, el anfitrión puede mirar la pantalla de un bot y jugar por él mientras el bot se queda quieto. `BotsTest` juega partidas enteras de todos los juegos de sala, con sus variantes, el Torneo, el Modo Esmorga y los minijuegos, con un reloj simulado.
