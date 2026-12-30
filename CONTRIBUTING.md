# Colaborar

¡Gracias por echar una mano! No hace falta saber programar.

- **Algo falla:** [cuéntalo aquí](https://github.com/igonro/troula-games/issues/new?template=fallo.yml).
- **Tienes una idea:** [propónla aquí](https://github.com/igonro/troula-games/issues/new?template=idea.yml).
- **Una pregunta o una carta está mal:** vale con decir cuál y por qué.
- **Un fallo de seguridad:** no lo publiques. Sigue [estos pasos](SECURITY.md).

## Cambios en el código

1. Si es algo grande, como un juego o una pantalla nueva, abre antes una idea para hablarlo.
2. Lee [AGENTS.md](AGENTS.md), que recoge las normas del proyecto, y [docs/diseno.md](docs/diseno.md) si cambia algo que se ve.
3. Comprueba que todo pasa:

   ```sh
   ./gradlew testDebugUnitTest lintRelease
   cd online && npm test
   ```

4. Abre el pull request y explica qué cambia para quien juega. Si se ve, añade capturas.

Los mensajes de commit van en inglés y con [Conventional Commits](https://www.conventionalcommits.org/es/).

Al enviar un cambio aceptas que se publique con la [licencia del proyecto](LICENSE). Aporta solo textos, dibujos y sonidos tuyos o con una licencia compatible, y di de dónde salen.
