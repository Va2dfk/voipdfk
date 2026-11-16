"""Masque les renseignements sensibles des captures (flou) puis écrit les PNG finaux.

Usage : python mask.py <dossier_brut> <dossier_google-play-assets> <extension>
Repère les zones à masquer grâce à l'arbre d'interface (XML uiautomator) enregistré avec chaque capture :
- l'extension SIP de l'utilisateur (bandeau d'état, Paramètres) ;
- dans l'Annuaire, les noms, indicatifs et extensions des membres.
Le rendu passe par Chrome sans interface (aucune bibliothèque d'image à installer).
"""
import re
import subprocess
import sys
import xml.etree.ElementTree as ET  # XML produit localement par uiautomator sur l'émulateur
from pathlib import Path

RAW, OUT, EXT = Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3]
CHROME = r"C:\Program Files\Google\Chrome\Application\chrome.exe"
MEMBER = re.compile(r"^(V[AEOY]\d[A-Z]{1,3}\b|\d{3,6} · )")  # « VE2XXX Prénom » ou « 1001 · VE2XXX »

TARGETS = {
    "phone-1-Téléphone": "phone/02-clavier.png",
    "phone-2-Annuaire": "phone/03-annuaire.png",
    "phone-3-Contacts": "phone/04-contacts.png",
    "phone-4-Paramètres": "phone/05-parametres.png",
    "tablet-7-1-Téléphone": "tablet-7/01-clavier.png",
    "tablet-7-2-Annuaire": "tablet-7/02-annuaire.png",
    "tablet-10-1-Contacts": "tablet-10/01-contacts.png",
    "tablet-10-2-Paramètres": "tablet-10/02-parametres.png",
}


def png_size(p):
    b = p.read_bytes()[16:24]
    return int.from_bytes(b[:4], "big"), int.from_bytes(b[4:], "big")


for stem, target in TARGETS.items():
    png, xml = RAW / f"{stem}.png", RAW / f"{stem}.xml"
    w, h = png_size(png)
    boxes = []
    for n in ET.parse(xml).getroot().iter("node"):
        text = (n.get("text") or "").strip()
        if text == EXT or MEMBER.match(text):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
            boxes.append((x1 - 6, y1 - 4, x2 + 6, y2 + 4))
    divs = "\n".join(
        f'<div class="m" style="left:{x1}px;top:{y1}px;width:{x2 - x1}px;height:{y2 - y1}px"></div>'
        for x1, y1, x2, y2 in boxes
    )
    html = RAW / f"{stem}.html"
    html.write_text(f"""<!doctype html><html><head><meta charset="utf-8"><style>
html,body{{margin:0;width:{w}px;height:{h}px;overflow:hidden}}
body{{background:url("{png.as_uri()}") no-repeat 0 0/{w}px {h}px;position:relative}}
.m{{position:absolute;border-radius:8px;backdrop-filter:blur(14px);background:rgba(6,19,38,.25)}}
</style></head><body>{divs}</body></html>""", encoding="utf-8")
    dest = OUT / target
    dest.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=1",
                    "--allow-file-access-from-files", f"--window-size={w},{h}", f"--screenshot={dest}", html.as_uri()],
                   capture_output=True, check=True)
    print(f"{target}: {w}x{h}, {len(boxes)} zone(s) masquée(s)")
