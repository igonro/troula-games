#!/usr/bin/env python3
"""Mete en la aplicación los mapas del Modo Esmorga ya pintados.

Uso: tools/mapas.py CARPETA, con mapas.json y un mapa_<id>.webp por mapa. Copia las imágenes a res/raw y escribe
EsmorgaMapData.kt con las casillas, para que las reglas no dependan de leer archivos.
"""
import json
import shutil
import sys
from pathlib import Path

root = Path(__file__).resolve().parent.parent / "app/src/main"
source = Path(sys.argv[1])
lands = json.loads((source / "mapas.json").read_text())
lines = [
    "package io.github.igonro.troulagames",
    "",
    "// Generado con tools/mapas.py. No se edita a mano.",
    "",
    '/** Las casillas de cada mapa, en puntos de su imagen. Lo leen EsmorgaMap.kt y web.html. */',
    "fun mapData(land: Land) = when (land) {",
]
for land in lands:
    shutil.copy(source / f"mapa_{land['id']}.webp", root / "res/raw")
    del land["nombre"]
    data = json.dumps(land, ensure_ascii=False, separators=(",", ":"))
    assert "$" not in data
    lines.append(f'    Land.{land["id"].upper()} ->\n        """{data}"""')
lines.append("}")
(root / "java/io/github/igonro/troulagames/EsmorgaMapData.kt").write_text("\n".join(lines) + "\n")
print(len(lands), "mapas,", sum((source / f"mapa_{land['id']}.webp").stat().st_size for land in lands) // 1024, "KB")
