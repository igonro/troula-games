# Diseño de los juegos

Cada juego tiene que parecer lo que es: cartas que son cartas, dados que ruedan, cables que se cortan. Menos texto y más cosas que se ven.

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

## La prueba del título

Cada juego tiene que pasar una prueba: **si se tapa el título, ¿se sabe a qué se está jugando?** El objeto que da sentido al juego tiene que verse, ser lo más grande de la pantalla y reaccionar a lo que pasa.

- **Lo principal crece o encoge** para llenar el hueco que queda (`rememberFill` en la app, `flex` con topes en la web). Se ha mirado en 360×640, también con letra al 130 %, y en 411×891.
- **En la partida no se desliza**. Lo que aun así no cabe se encoge hasta el 70 % (`PlayFrame` en la app, `fit()` en la web) y, dentro de la misma pantalla, no vuelve a crecer. Al escribir y en las pantallas de preparación sí se desliza.
- **Marcadores cortos**. Con mucha gente salen la ficha propia y las primeras, y un botón abre la lista entera (`limit` en `scores`).
- **Cada persona se reconoce por su cara**, en las fichas, las mesas y los podios: la de su personaje o su foto de X, lo que haya elegido. De cuerpo entero, siempre sale su personaje.
- **Las mesas llegan a los bordes** y cada juego tiene su ambiente.
- **Esperas, resultados y finales con fichas**, no con tablas. Al acabar, podio.
- **El tiempo va siempre en la cabecera.**

## Personajes

Son dibujos de píxeles originales, de 24 de ancho, con el aire de los juegos de rol de Game Boy Advance y peinados y marcas de anime. Están en `res/raw/dibujos.txt` como texto (49 KB, unos pocos comprimidos): cada letra es un color y se superponen por capas. La piel, el pelo y la ropa se tiñen con los colores elegidos. La aplicación y el navegador pintan lo mismo a partir del mismo archivo.

El personaje viaja como una letra por rasgo (`Feature` en `Avatar.kt`). Las opciones nuevas se añaden al final, para que los personajes ya creados no cambien.

## Piezas nuevas

La app las pinta con Compose (`Pieces.kt`, `DrawPieces.kt`, `BlocksScreen.kt`) y la web con SVG y CSS (`web.html`), sin imágenes ni dependencias nuevas. Los juegos que usan `ScreenBuilder` describen la pantalla una vez en `Table.kt` y cada lado la dibuja.

## Cómo se ve cada juego

| Juego | Qué se ve |
|---|---|
| ¡A la carrera! | Pista de ida y vuelta con los animales apilados, papeletas de apuesta y el dado del color del corredor. |
| ¡Al abordaje! | Un barco por persona en el mar. Se roba tocando el barco, y se va a pique quien pierde. Mano en abanico y mazo. |
| Arriba España | Hoja de cuaderno con la letra rodeada en rojo. Se corrige en rojo y lo anulado se tacha. |
| Bingo | Bombo grande que gira con cada bola, cartones de papel y marcas de rotulador. |
| Caos cooperativo | Consola de nave con palancas, pulsadores y teclas. El cohete vuela o acaba mal. |
| Censurados | La carta con las prohibidas en rojo. Quien adivina ve a quien habla o hace mímica. |
| ¿Cuánto es? | Una recta con la respuesta clavada y cada persona en su número. |
| Dados mentirosos | Un cubilete por persona, apuestas en bocadillos y dados que ruedan. |
| De la A a la Z | El rosco de letras, que se pone verde o rojo. |
| De más a menos | Tarjetas sobre tapete, con un dibujo por ronda. |
| Del 1 al 10 | El número secreto en una carta. |
| El detective | La carpeta del caso, con notas pegadas y un sello al cerrarlo. |
| El impostor | La mesa con todos sentados y la carta boca abajo en el centro. |
| En clave | Cartas de palabras en el tapete, que se dan la vuelta. |
| En la frente | Una cabeza con el móvil en la frente. |
| Flores y calaveras | Un tapete por persona con su montón, que se levanta tocándolo. |
| Garabato | Cuaderno de espiral, rotuladores y un hueco por letra. |
| Gatillo rápido, Sabelotodo | Concurso de la tele: respuestas con forma y color, y la barra del tiempo. |
| Houston | Manual de papel con índice; en la nave, cada avería es un aparato y hay una placa con sus datos. |
| La aldea | El pueblo desde arriba, con una casa por persona. De noche se encienden las ventanas. |
| La bomba | La bomba con la mecha encendida, un ¡BUM! a toda pantalla y vidas en corazones. |
| La maleta | La maleta en el suelo, las cartas del camino, la sirena y el chivatazo en una nota. |
| La ruleta | La ruleta girando en un plató y el panel de letras que se dan la vuelta. |
| La sexta pringa | Las cuatro filas en el tapete y la mano en abanico. |
| Menuda trola | El dato y las respuestas en cartas, con el sello de la verdadera y la firma de cada trola. |
| Minijuegos | Un juguete por prueba: semáforo, botones de colores, cronómetro, trituradora, patata… |
| Modo Esmorga | Trece paisajes gallegos en 2,5D, dibujados con píxeles, con sombras y con los personajes de cada uno. Los fondos son imágenes ya pintadas (`tools/mapas.py` las trae junto con sus casillas) y encima se mueve lo demás. |
| Ojo de lince | Tarjetas redondas con el símbolo repetido marcado al acertar. |
| Orden en la sala | Tarjetas colgadas de una línea, con huecos donde soltarlas. |
| Oveja negra | Un prado con corrales. Las respuestas iguales se juntan y la oveja negra se tiñe. |
| Pista única | Carteles de mesa que se levantan. Los repetidos caen tachados y cada acierto enciende una bombilla. |
| ¿Qué prefieres? | Un pulso entre una mitad roja y otra azul, que empujan los votos. |
| Sintonía | El dial con su aguja y las zonas que se abren. |
| ¡Suéltala! | Fichas de madera con las letras. |
| Teléfono escacharrado | Cuaderno para dibujar y dos latas unidas por un hilo para describir. |
| ¡Tocado! | El mar visto desde arriba, con los barcos y la flota que queda a flote. |
| Torneo | Podio después de cada prueba y la clasificación debajo. |
| Trazo sospechoso | Un mismo dibujo en el cuaderno, con el color de cada persona a la vista. |

## Nadie detiene la partida

Cada juego de sala dice en `RoomGame.wait` a quién espera, cuánto y cómo (`Wait`), y en `skip` qué se hace si se agota. Todo lo demás lo lleva un único mecanismo en el móvil del anfitrión, `Deadlines`: no hay un temporizador por juego. Los `TableGame` ya lo tienen con su `pending` y su `force()`.

| Espera | Plazo | Al agotarse |
| --- | --- | --- |
| Turno, voto, elegir en el tablero | 45 s | La jugada neutra del juego (`force`) o pasar |
| Escribir | 90 s | Se sigue sin su respuesta |
| Dibujar en Teléfono, guía o equipo de En clave | 150 s | Hoja en blanco o turno para el otro equipo |
| Debate de La aldea y El impostor | 300 s | Se cuentan los votos que haya o se pasa a votar |
| Decir si ha acertado (Pista única, El impostor, Trazo sospechoso) | 90 s | Cuenta como fallo |
| «Continuar» del anfitrión en un resultado | 40 s (12 s si está ausente) | Se continúa |
| «Listo» antes de una prueba | 20–60 s según lo que haya que leer; 15 s con más de la mitad lista | Empieza |

- La cuenta atrás solo se ve al final (10 s, 15 s al escribir y 30 s al debatir), salvo en «Listo», que se ve siempre. Los juegos que ya enseñan su reloj no llevan otra (`silent`).
- «Necesito más tiempo» suma 20 s una vez por persona a quien sigue leyendo. En los debates, cualquiera suma 60 s las veces que haga falta.
- Quien deja pasar dos plazos seguidos sin tocar la pantalla queda «ausente» y se le esperan 5 s. Con cualquier toque vuelve, con su plazo entero. A quien pierde la conexión se le esperan 15 s.
- En el Modo Esmorga, el movimiento, lo que hace el mapa al acabar la ronda y la celebración de una vieira avanzan solos, y el plazo para elegir minijuego cuenta desde que se quita el aviso.
- Los bots marcan «Listo» en 1–3 s, pero no cuentan para la mitad: nunca meten prisa a las personas.
- Sin nadie delante, las partidas sin límite de rondas terminan solas. Los juegos en los que todos esperarían para siempre tienen un final propio: en La ruleta se descubre el panel tras dos vueltas saltadas, en ¡Suéltala! acaba la ronda tras seis categorías sin soltar nada, En clave descubre palabras y en La aldea los lobos siempre atacan.
- Con un solo móvil no hay plazos.

`DeadlinesTest` prueba las reglas y `BotsTest` juega entera cada partida con personas que nunca tocan nada: el anfitrión, un invitado, los dos y todos.

## Bots

En el vestíbulo, el anfitrión puede pulsar «Añadir bot» (también sale en la ficha y en la preparación de un juego si falta gente). Cada bot es un jugador más que coge al azar un personaje predefinido original libre con su nombre («Bot Kai», «Bot Sabela»…), evitando repetir nombre o aspecto con nadie de la sala. Solo existe en el móvil del anfitrión y nunca pasa por la red. Para saber si alguien es un bot se mira el dato `bot`, nunca el nombre, y los nombres de las personas no admiten emojis (`cleanName`). Si la sala está llena de bots y entra una persona, el último bot le deja el sitio. En la partida, cada bot mira solo su propia vista (`RoomGame.view`) y manda una acción válida tras una pausa de 1 a 3 segundos, más larga en los juegos en los que se habla (`Bots.kt`). Cada bot tiene su habilidad, al azar entre 0,25 y 0,9: con ella varían sus reflejos (de 230 a 650 ms, con algún despiste de más de 700), lo que recuerda, lo que acierta y lo que tarda. Lo que no puede saber por su pantalla se lo da `botHint`, y él decide si acierta: las preguntas difíciles las falla más. En los juegos de `ScreenBuilder` elige entre lo que la pantalla deja tocar. Las salas propias (El impostor, La aldea, Teléfono, Garabato, Pista única, En clave, Caos…) tienen una regla sencilla cada una: palabras de los mazos, garabatos al azar y votos al azar.

Hay cosas que un bot no puede hacer: dibujar algo que se entienda, hablar o juzgar lo que se dice (`PersonGames`). Si hay bots desde el principio, el Modo Esmorga y el Torneo no sacan esos juegos, salvo que no quede otro. Si un bot sustituye a alguien que se ha ido, siguen saliendo todos, pero dibujar, dar pistas, ser el infiltrado o ir en la nave rota entre las personas (`RoomGame.bots`), y el bot adivina desde su móvil si el juego lo permite o se queda fuera sin restar.

En Houston, el bot astronauta «oye» la solución con `botHint` y a veces se equivoca; en Caos cooperativo, cada bot oye las órdenes que tocan a sus mandos. Desde el icono del robot de la cabecera, el anfitrión puede mirar la pantalla de un bot y jugar por él mientras el bot se queda quieto. `BotsTest` juega partidas enteras de todos los juegos de sala, con sus variantes, el Torneo, el Modo Esmorga y los minijuegos, con un reloj simulado.
