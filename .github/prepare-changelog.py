"""Traslada las novedades pendientes al historial antes de compilar el APK."""
import re
import sys
from datetime import datetime
from pathlib import Path
from zoneinfo import ZoneInfo

version, destination = sys.argv[1:]
path = Path("CHANGELOG.md")
header, pending, *history = re.split(r"(?m)^## ", path.read_text())
title, _, notes = pending.partition("\n")
if title != "[Sin publicar]":
    sys.exit("Falta la sección [Sin publicar] en CHANGELOG.md")

notes = notes.strip()
if history[0].startswith(f"[{version}] - "):
    # Puede haberse subido el historial y haber fallado la publicación en GitHub.
    if notes:
        sys.exit(f"Ya hay una entrada para {version} y novedades pendientes")
    notes = history[0].partition("\n")[2].strip()
elif notes:
    if not re.search(r"(?m)^- \S", notes):
        sys.exit("Añade al menos una novedad o deja vacía la sección [Sin publicar]")
    today = datetime.now(ZoneInfo("Europe/Madrid")).date()
    history.insert(0, f"[{version}] - {today}\n\n{notes}\n\n")
    path.write_text(header + "## [Sin publicar]\n\n## " + "## ".join(history))

Path(destination).write_text(notes)
