#!/usr/bin/env bash
# Saca capturas de la aplicación, sin móvil ni emulador, y las deja en la carpeta de un informe.
set -euo pipefail

ayuda() {
  cat <<'FIN'
Uso: capturas.sh CARPETA NOMBRE [opciones] [PANTALLA…]

  CARPETA    la del informe, fuera del repositorio
  NOMBRE     de quién son las capturas: antes, a, b…

  --claro    con el tema claro            → img/NOMBRE/claro/…
  --letra    con la letra al 130 %        → img/NOMBRE/letra/…
  --grande   en 411×891 en vez de 360×640 → img/NOMBRE/grande/…
  --estrecha en 320×640, como un móvil con la pantalla ampliada → img/NOMBRE/estrecha/…
  --web      en el navegador, no en la aplicación → img/NOMBRE/web/…
  --commit X del commit X en vez de lo que hay en la carpeta

PANTALLA es un grupo o una captura: MENU, SALA, UNMOVIL, FICHA, DADOS, DADOS/07… Sin ninguna, salen todas.
FIN
  exit "${1:-0}"
}

[[ $# -ge 1 && $1 != -h && $1 != --help ]] || ayuda
[[ $# -ge 2 ]] || ayuda 1
aqui=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)
repo=$(git -C "$aqui" rev-parse --show-toplevel)
mkdir -p "$1"
carpeta=$(cd "$1" && pwd -P); nombre=$2; shift 2
[[ $carpeta != "$repo"* ]] || { echo "Usa una carpeta de fuera del repositorio." >&2; exit 1; }

export CAPTURAS=$carpeta CAPTURAS_NOMBRE=$nombre CAPTURAS_TEMA= CAPTURAS_LETRA= CAPTURAS_PANTALLA= CAPTURAS_WEB= CAPTURAS_SOLO=
commit=; pantallas=()
while [[ $# -gt 0 ]]; do
  case $1 in
    --claro) CAPTURAS_TEMA=claro; CAPTURAS_NOMBRE+=/claro ;;
    --letra) CAPTURAS_LETRA=1.3; CAPTURAS_NOMBRE+=/letra ;;
    --grande) CAPTURAS_PANTALLA=411x891; CAPTURAS_NOMBRE+=/grande ;;
    --estrecha) CAPTURAS_PANTALLA=320x640; CAPTURAS_NOMBRE+=/estrecha ;;
    --web) CAPTURAS_WEB=1; CAPTURAS_NOMBRE+=/web ;;
    --commit) commit=${2:?Falta el commit}; shift ;;
    -*) ayuda 1 ;;
    *) pantallas+=("$1") ;;
  esac
  shift
done
CAPTURAS_SOLO=$(IFS=,; echo "${pantallas[*]-}")

# La primera vez, la plantilla del informe.
if [[ ! -e $carpeta/index.html ]]; then
  cp "$aqui"/../plantilla/{index.html,informe.js} "$carpeta/"
  cp "$repo/app/src/main/res/font/lilita_one.ttf" "$carpeta/"
fi

# Sin Java a mano, vale el que esté al lado del SDK.
sdk=$(sed -n 's/^sdk\.dir=//p' "$repo/local.properties" 2>/dev/null || true)
if [[ -z ${JAVA_HOME-} ]] && ! command -v java >/dev/null; then
  export JAVA_HOME; JAVA_HOME=$(ls -d "$(dirname "$sdk")"/jdk* 2>/dev/null | tail -n 1)
  [[ -n $JAVA_HOME ]] || { echo "No encuentro Java. Pon JAVA_HOME (hace falta el JDK 17 o posterior)." >&2; exit 1; }
fi

codigo=$repo
if [[ -n $commit ]]; then
  codigo=$(mktemp -d); trap 'rm -rf "$codigo"' EXIT
  git -C "$repo" archive "$commit" | tar -x -C "$codigo"
  cp "$repo/local.properties" "$codigo/" 2>/dev/null || true
  # Los commits anteriores a esta herramienta no la tienen.
  [[ -e $codigo/app/src/test/java/io/github/igonro/troulagames/Capturas.kt ]] || { echo "Ese commit es anterior a capturas.sh." >&2; exit 1; }
fi

if [[ -n $CAPTURAS_WEB ]]; then
  clases=(--tests '*.CapturasWeb')
  # El navegador necesita las partidas que guarda la aplicación.
  compgen -G "$carpeta/estados/*/*.json" >/dev/null || { echo "Saca antes las mismas pantallas sin --web." >&2; exit 1; }
else
  # Solo las clases que hacen falta: abrir la aplicación en cada una lleva su tiempo.
  clases=()
  menus='^(MENU|PERSONAJES|MAPAS|SALA|UNMOVIL|FICHA)(/|$)'
  [[ ${#pantallas[@]} -gt 0 ]] || clases=(--tests '*.CapturasMenus' --tests '*.CapturasJuegos*')
  for cada in "${pantallas[@]}"; do
    if [[ $cada =~ $menus ]]; then clases+=(--tests '*.CapturasMenus'); else clases+=(--tests '*.CapturasJuegos*'); fi
  done
fi

registro=$carpeta/capturas.log
: >"$registro.inicio"
echo "Compilando y capturando… (registro: $registro)"
if ! (cd "$codigo" && ./gradlew testDebugUnitTest --rerun -PtestForks=4 --info "${clases[@]}") >"$registro" 2>&1; then
  grep '^e: ' "$registro" >&2 || grep -E 'FAILED$|What went wrong' -A4 "$registro" | head -n 40 >&2 || tail -n 20 "$registro" >&2
  exit 1
fi
grep -E '^ *FALLO ' "$registro" || true
[[ -z $CAPTURAS_WEB ]] || node "$aqui/web.mjs"
echo "$(find "$carpeta/img/$CAPTURAS_NOMBRE" -name "*.png" -newer "$registro.inicio" 2>/dev/null | wc -l) capturas en $carpeta/img/$CAPTURAS_NOMBRE"
rm "$registro.inicio"
