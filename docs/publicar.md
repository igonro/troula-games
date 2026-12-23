# Publicar una versión

## Preparación (solo la primera vez)

Android exige que todas las versiones estén firmadas con la misma clave. **Si pierdes la clave o su contraseña, nadie podrá actualizar la aplicación sin desinstalarla antes.** Guarda ambas en un lugar seguro, fuera del repositorio.

`keytool` viene con el JDK. Desde la raíz del repositorio:

```sh
# Crea la clave. Te pedirá una contraseña nueva.
mkdir -p -m 700 ~/.local/share/troula-games
keytool -genkeypair -keystore ~/.local/share/troula-games/troula-games.jks -alias troula \
  -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=Troula Games"

# Guarda la clave y la contraseña como secretos de GitHub Actions.
base64 -w0 ~/.local/share/troula-games/troula-games.jks | gh secret set KEYSTORE_BASE64
gh secret set KEYSTORE_PASSWORD
```

## Publicar

Revisa la sección «Sin publicar» de [CHANGELOG.md](../CHANGELOG.md). El workflow le asigna la versión y la fecha antes de compilar. Tras pasar las pruebas y generar el APK, guarda el historial en `main` y publica esas mismas novedades en GitHub Releases. Si no hay novedades, deja la sección vacía. La versión se publica sin añadir una entrada al historial ni mostrar otro aviso de novedades en la aplicación.

En GitHub, abre **Actions → Release → Run workflow** y elige qué parte de la versión aumenta. También puedes hacerlo desde la terminal:

```sh
gh workflow run release.yml -f bump=minor
```

| Opción | Ejemplo | Cuándo |
|---|---|---|
| `patch` | 0.1.0 → 0.1.1 | Correcciones |
| `minor` | 0.1.1 → 0.2.0 | Juegos o funciones nuevas |
| `major` | 0.2.0 → 1.0.0 | Grandes cambios |

El workflow calcula la versión a partir de la última etiqueta, pasa las pruebas, firma el APK y lo publica en Releases. Obtainium y la propia aplicación lo detectan desde ahí.

Las versiones ya instaladas buscan la última etiqueta `vX.Y.Z` y descargan `troula-games-X.Y.Z.apk`. No cambies esos nombres ni el del repositorio, o dejarán de actualizarse solas.

Las releases se leen sin cuenta, así que el repositorio debe ser público.
