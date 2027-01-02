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
3. **Enseñar en vez de contar.** Por ejemplo, corazones en lugar de «2 vidas», un mazo con su número o las pestañas del diccionario con sus colores.
4. **Pocas opciones a la vez.** Se agrupan las que van juntas: mandos de dos en dos, cartas en abanico.
5. **Un solo elemento destacado**, por color o porque está levantado, nunca varios a la vez.
6. **Movimiento solo cuando pasa algo**, entre 100 y 500 ms y una vez por suceso, sin bucles. Ejemplos: repartir una carta, rodar un dado, voltear una casilla o una marca que salta.
   - La tirada de dados dura unos 0,7 s porque la espera forma parte del juego.
7. **Confeti solo al terminar una partida o una misión** (unos 1,8 s y una vez).
8. **Sin animaciones si el sistema las quita**: en Android, la escala de animación a 0; en la web, `prefers-reduced-motion`.
9. **Todo lo que se arrastra también se hace tocando**, y todo lo dibujado tiene texto para el lector de pantalla.
10. **Las partidas son siempre moradas, también con el tema claro.** Los menús y las ventanas siguen el tema.

## Un solo estilo

Todo toma como referencia el Modo Esmorga. Las piezas comunes están en `Estilo.kt` y la web repite los mismos colores y tamaños en `web.html`.

- **Fondo** (`Fondo`): morado noche. En las partidas, con estrellas y tres filas de montes que casi no se notan; en los menús, liso. En el mapa del Modo Esmorga no hay marco: donde no llega el mapa, se refleja y se funde con la noche.
- **Color de cada juego** (`Game.color`): el que mejor deja ver su dibujo, y sin repetir en juegos que estén cerca en el inicio. En su ficha es la luna que hay detrás del dibujo, y los montes quedan siempre por debajo de ella.
- **Cuadros** (`cartel`): esquinas suaves, borde fino y canto grueso. No se imita el papel ni la letra a mano, salvo la hoja en la que se dibuja.
- **Botones** gruesos con canto: el dorado es el principal, el morado el secundario y el rojo el que no tiene vuelta atrás.
- **Letra**: Lilita One para títulos, botones y números grandes; la del sistema para leer.
- **Pixel art** en personajes, iconos de juegos y paisajes. Los objetos con los que se juega ahora son casi todos lisos, pero también pueden dibujarse así si tienen calidad. La letra y los números van siempre lisos.
- **Interruptores y opciones elegidas** en amarillo: dorado en lo elegido y uno más apagado en los interruptores. El verde se queda para los aciertos y para cuando te toca.
- **Campos de texto**: la etiqueta va dentro del cuadro, nunca encima del borde.
- **A quién le toca**: un cartel arriba, verde cuando es a ti.
- **Ventanas** (`AlertDialog`): el mismo cuadro, con un vecino de los mapas asomado cuando cuenta algo o pregunta.
- **La aldea del inicio** (`HomeScene`) es un fondo: ocupa la cabecera y asoma por detrás de la primera tarjeta. Un día dura 8 minutos, con el sol, la luna y las sombras en su sitio. Cada visitante (`Visit`) pasa a una hora que le pega y tarda lo que necesita. Hay dos caminos, uno junto a las casas y otro más cerca de la cámara, y los que vuelan vuelven pequeños y altos. El fareiro y la Santa Compaña alumbran lo que tienen cerca (`Lamp`). Empieza cerca de la hora que es. El ciclo de día y noche es el mismo con todos los temas. Con «Ligera» no sale y con las animaciones quitadas se queda quieta.

### Escenarios en 2,5D y pixel art

En los escenarios en 2,5D, como los mapas del Modo Esmorga o la aldea del inicio, se cuidan los detalles, las sombras y la iluminación. El pixel art tiene que dar sensación de **alta definición**: píxeles a la vista, pero una imagen nítida y rica. La mejor referencia es *Pokémon Gen 1 Recomp*, que convierte los mapas planos de Game Boy en maquetas hechas de cubitos. Lo que consigue ese efecto:

- **Píxeles nítidos.** Cada uno es un cuadrado de bordes limpios, a la resolución de la pantalla. Nada de ampliar una imagen pequeña hasta que se vea borrosa o a escalones.
- **Volumen de verdad.** Árboles, rocas, vallas y carteles tienen grosor, copa y laterales, y se ven en perspectiva.
- **Una sola luz.** Todo se ilumina desde el mismo lado, con caras claras y oscuras. Cada objeto y cada personaje proyecta su sombra en el suelo, bien pegada a los pies.
- **Superficies con textura.** La hierba, la piedra y el camino varían de tono píxel a píxel. No hay manchas grandes de un solo color.
- **Personajes que destacan.** Sencillos, con pocos colores y contorno oscuro, sobre un escenario con más detalle.

Se toma como referencia la técnica. Los dibujos son siempre originales.

### Qué evitar

Ya se probó o se descartó al unificar el estilo:

- Paisajes detrás de las partidas o de las fichas de los juegos. Solo van los montes suaves de `Fondo`.
- Emojis, letras o números pixelados que parezcan una imagen de baja resolución. Pasar un emoji a píxeles casi nunca queda bien (la patata caliente es una excepción). Dibujar ese mismo objeto como pixel art con calidad artística sí vale.
- Imitar papel o letra cursiva en cuadros y textos.
- Dibujos con poco contraste con su fondo, como uno dorado sobre dorado. Si comparten color, hace falta un borde grueso u otra cosa que deje reconocer el objeto.
- Huecos grandes y vacíos solo para que se aprecie el fondo. Unos márgenes para que asome sí están bien.
- Marcos, etiquetas o pastillas que se salen de su cuadro.
- Emojis como iconos de botones y menús. Los iconos son dibujos propios.

## La prueba del título

Cada juego tiene que pasar una prueba: **si se tapa el título, ¿se sabe a qué se está jugando?** El objeto que da sentido al juego tiene que verse, ser lo más grande de la pantalla y reaccionar a lo que pasa.

- **Lo principal crece o encoge** para llenar el hueco que queda (`rememberFill` en la app, `flex` con topes en la web). Se ha mirado en 360×640, también con letra al 130 %, y en 411×891.
- **En la partida no se desliza**. Lo que aun así no cabe se encoge hasta el 70 % (`PlayFrame` en la app, `fit()` en la web) y, dentro de la misma pantalla, no vuelve a crecer. Al escribir y en las pantallas de preparación sí se desliza.
- **Marcadores cortos**. Con mucha gente salen la ficha propia y las primeras, y un botón abre la lista entera (`limit` en `scores`).
- **Cada persona se reconoce por su cara**, en las fichas, las mesas y los podios: la de su personaje o su foto de X, lo que haya elegido. De cuerpo entero, siempre sale su personaje.
- **Las mesas llegan a los bordes** del hueco que tienen.
- **Esperas, resultados y finales con fichas**, no con tablas. Al acabar, podio.
- **El tiempo va siempre en la cabecera.**
- **Nada que aparezca solo mueve lo demás.** Los avisos de esperas ocupan el sitio del título, que mide siempre lo mismo, y en el mapa flotan por encima. Si empujaran la pantalla, estropearían un trazo o harían pulsar otro botón.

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
| Bingo, Bingo flash | Bombo grande que gira con cada bola, cartones de papel y marcas de rotulador. Si las bolas salen de dos en dos, son igual de grandes. Un cartón anulado se queda en gris con un sello rojo. |
| Caos cooperativo | Consola de nave con palancas, pulsadores y teclas. El cohete vuela o acaba mal. |
| Censurados | La carta con las prohibidas en rojo. Quien adivina ve a quien habla o hace mímica. |
| ¿Cuánto es? | Una recta con la respuesta clavada y cada persona en su número. |
| Dados mentirosos | Un cubilete por persona, apuestas en bocadillos y dados que ruedan. |
| De la A a la Z | Un diccionario: las letras son las pestañas, que se ponen verdes o rojas, y la definición está en la página. |
| De más a menos | Tarjetas sobre tapete, con un dibujo por ronda. |
| Del 1 al 10 | El número secreto en una carta. |
| El detective | La carpeta del caso, con notas pegadas y un sello al cerrarlo. |
| El impostor | La mesa con todos sentados y la carta boca abajo en el centro. |
| En clave | Cartas de palabras en el tapete, que se dan la vuelta. |
| En la frente | Una cabeza con el móvil en la frente. |
| Flores y calaveras | Un tapete por persona con su montón, que se levanta tocándolo. |
| Garabato | Hoja ampliable de 1× a 4× con 17 colores y cualquier otro, cuatro grosores, subrayador y goma, y un hueco por letra. |
| Gatillo rápido, Sabelotodo | Concurso de la tele: respuestas con forma y color, y la barra del tiempo. |
| Houston | Manual de papel con índice; en la nave, cada avería es un aparato y hay una placa con sus datos. |
| La aldea | El pueblo desde arriba, con una casa por persona. De noche se encienden las ventanas. |
| La bomba | La bomba con la mecha encendida, un ¡BUM! a toda pantalla y vidas en corazones. |
| La maleta | La maleta en el suelo, las cartas del camino, la sirena y el chivatazo en un cuadro con borde dorado. |
| La ruleta | La ruleta girando en un plató y el panel de letras que se dan la vuelta. |
| La sexta pringa | Las cuatro filas en el tapete y la mano en abanico. |
| Menuda trola | El dato y las respuestas en cartas, con el sello de la verdadera y la firma de cada trola. |
| Minijuegos | Un juguete por prueba: semáforo, botones de colores, cronómetro, trituradora, patata… |
| Modo Esmorga | Marcador de dos o tres fichas por fila, hasta dos filas. Por equipos, una por equipo con la cara de quien juega o va a jugar, y en el mapa cada personaje pisa un disco del color de su equipo. El mapa se puede ampliar y desplazar al abrirlo. Trece paisajes gallegos en 2,5D, dibujados con píxeles, con sombras y con los personajes de cada uno. Los fondos son imágenes ya pintadas (`tools/mapas.py` las trae junto con sus casillas) y encima se mueve lo demás. |
| Ojo de lince | Tarjetas redondas con el símbolo repetido marcado al acertar. |
| Orden en la sala | Tarjetas colgadas de una línea, con huecos donde soltarlas. |
| Oveja negra | Un prado con corrales. Las respuestas iguales se juntan y la oveja negra se tiñe. |
| Pista única | Carteles de mesa que se levantan. Los repetidos caen tachados y cada acierto enciende una bombilla. |
| ¿Qué prefieres? | Un pulso entre una mitad roja y otra azul, que empujan los votos. |
| Sintonía | El dial con su aguja y las zonas que se abren. |
| ¡Suéltala! | Fichas de madera con las letras. |
| Teléfono escacharrado | Cuaderno para dibujar y dos latas unidas por un hilo para describir. |
| ¡Tocado! | El mar visto desde arriba, con los barcos y la flota que queda a flote. |
| Torneo | Podio con los personajes enteros después de cada prueba y la clasificación debajo. |
| Trazo sospechoso | Un mismo dibujo en el cuaderno, con el color de cada persona a la vista. |
| Tutti frutti | Una ficha grande con la letra, una casilla por categoría y, al revisar, las respuestas con lo que puntúan. |

## Nadie detiene la partida ni mete prisa

Cada juego de sala dice en `RoomGame.wait` a quién espera y cómo (`Wait`), y en `skip` qué se hace si se sigue sin él. Todo lo demás lo lleva un único mecanismo en el móvil del anfitrión, `Deadlines`: no hay un temporizador por juego. Los `TableGame` ya lo tienen con su `pending` y su `force()`.

- **Nadie que esté pensando pierde su turno solo porque pase el tiempo.** La cabecera dice cuántos están listos (✓), pensando (…) o ausentes (Zz), y quiénes no responden. Con el reloj en marcha solo cabe la cuenta.
- **¿Sigues ahí?** Se pregunta a quien lleva 60 s sin tocar nada cuando se le espera. Si no responde en 15 s, se le da por ausente. A quien pierde la conexión, también a los 15 s. Con cualquier toque, también dentro de una ventana, o escribiendo, vuelve. En las esperas en las que se habla (`talk`), los 60 s cuentan desde que alguien vota o desde que pasan 5 minutos más sin ningún voto.
- **Votar para seguir.** Se puede si todos los que faltan están ausentes o si han pasado 5 minutos. En los resultados, si el anfitrión no continúa en 40 s, y en las esperas en las que se habla, al agotarse su plazo. Hace falta más de la mitad de las personas presentes, sin contar los bots. Si alguien vuelve, se anula; si se va quien faltaba por votar, se cuenta otra vez.
- Cuando ya se ha votado seguir sin un ausente, no se vuelve a preguntar: se le esperan 5 s en cada turno hasta que vuelva.
- El anfitrión no puede saltarse a nadie por su cuenta.
- Si no queda nadie delante, la partida sigue sola con la jugada neutra de cada juego.
- Los relojes que son parte del juego (`silent`) se acaban sin votar. Dos seguidos sin tocar nada cuentan como ausencia.
- Si saber a quién se espera delata un papel, como de noche en La aldea, solo se dice cuántos están ausentes (`secret`): ni sus nombres, ni en la lista de la sala, ni cuántos han acabado.
- En el Modo Esmorga, el movimiento, lo que hace el mapa al acabar la ronda y la celebración de una vieira avanzan solos, y el plazo para elegir minijuego cuenta desde que se quita el aviso.
- Los bots marcan «Listo» en 1–3 s. Ni votan ni cuentan. Jugando una sola persona con bots no hay esperas.
- Sin nadie delante, las partidas sin límite de rondas terminan solas. Los juegos en los que todos esperarían para siempre tienen un final propio: en La ruleta se descubre el panel tras dos vueltas saltadas, en ¡Suéltala! acaba la ronda tras seis categorías sin soltar nada, En clave descubre palabras y en La aldea los lobos siempre atacan.
- Con un solo móvil no hay esperas.

`DeadlinesTest` prueba las reglas y `BotsTest` juega entera cada partida con personas que nunca tocan nada: el anfitrión, un invitado, los dos y todos.

## Bots

En el vestíbulo, el anfitrión puede pulsar «Añadir bot» (también sale en la ficha y en la preparación de un juego si falta gente). Cada bot es un jugador más que coge al azar un personaje predefinido original libre con su nombre («Bot Kai», «Bot Sabela»…), evitando repetir nombre o aspecto con nadie de la sala. Solo existe en el móvil del anfitrión y nunca pasa por la red. Para saber si alguien es un bot se mira el dato `bot`, nunca el nombre, y los nombres de las personas no admiten emojis (`cleanName`). Si la sala está llena de bots y entra una persona, el último bot le deja el sitio. En la partida, cada bot mira solo su propia vista (`RoomGame.view`) y manda una acción válida tras una pausa de 1 a 3 segundos, más larga en los juegos en los que se habla (`Bots.kt`). Cada bot tiene su habilidad, al azar entre 0,25 y 0,9: con ella varían sus reflejos (de 230 a 650 ms, con algún despiste de más de 700), lo que recuerda, lo que acierta y lo que tarda. Lo que no puede saber por su pantalla se lo da `botHint`, y él decide si acierta: las preguntas difíciles las falla más. En los juegos de `ScreenBuilder` elige entre lo que la pantalla deja tocar. Las salas propias (El impostor, La aldea, Teléfono, Garabato, Pista única, En clave, Caos…) tienen una regla sencilla cada una: palabras de los mazos, garabatos al azar y votos al azar.

Hay cosas que un bot no puede hacer: dibujar algo que se entienda, hablar o juzgar lo que se dice (`PersonGames`). Si hay bots desde el principio, el Modo Esmorga y el Torneo no sacan esos juegos, salvo que no quede otro. Si un bot sustituye a alguien que se ha ido, siguen saliendo todos, pero dibujar, dar pistas, ser el infiltrado o ir en la nave rota entre las personas (`RoomGame.bots`), y el bot adivina desde su móvil si el juego lo permite o se queda fuera sin restar.

En Houston, el bot astronauta «oye» la solución con `botHint` y a veces se equivoca; en Caos cooperativo, cada bot oye las órdenes que tocan a sus mandos. Desde el icono del robot de la cabecera, el anfitrión puede mirar la pantalla de un bot y jugar por él mientras el bot se queda quieto. `BotsTest` juega partidas enteras de todos los juegos de sala, con sus variantes, el Torneo, el Modo Esmorga y los minijuegos, con un reloj simulado.
