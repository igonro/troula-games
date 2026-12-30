// Lo único que se edita del informe. Las capturas se buscan solas en img/NOMBRE/PANTALLA.png.
const INFORME = {
  // Sin espacios. Cámbialo en cada ronda, para que no salgan marcadas las respuestas de la anterior.
  id: 'botones-1',
  titulo: 'Botones del inicio',
  intro: 'Qué se propone y por qué, en dos frases.',
  grupos: [
    {
      titulo: 'Por decidir',
      apartados: [
        {
          id: 'botones',
          titulo: 'Botones de arriba',
          texto: 'Qué problema tiene lo de ahora y qué busca cada opción.',
          // Nombre de la carpeta con lo de ahora.
          actual: 'antes',
          // Lo que se le pasó a capturas.sh, y cómo se llama para quien lo lee.
          pantallas: [['MENU/inicio', 'Inicio'], ['claro/MENU/inicio', 'Tema claro'], ['letra/MENU/inicio', 'Letra grande']],
          // carpeta: el NOMBRE de sus capturas. Sin carpeta, la opción no lleva captura. favorita: la que recomiendas, solo una.
          opciones: [
            { id: 'a', carpeta: 'a', titulo: 'Morados', texto: 'Qué se gana y qué se pierde.', favorita: true },
            { id: 'b', carpeta: 'b', titulo: 'Dorados', texto: 'Qué se gana y qué se pierde.' },
            { id: 'igual', titulo: 'Dejarlo como está' },
          ],
        },
      ],
    },
  ],
}
