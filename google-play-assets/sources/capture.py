"""Captures réelles de VOIPDFK Phone sur l'émulateur (adb), à plusieurs tailles d'écran.

Usage : python capture.py <dossier_sortie_brut>
Pour chaque format : règle la taille/densité de l'écran (adb shell wm), ouvre chaque onglet en touchant
son libellé (trouvé via uiautomator), enregistre la capture PNG et l'arbre d'interface XML
(utilisé ensuite par mask.py pour masquer extension et données de membres).
L'application n'est pas modifiée ; la taille d'écran est remise à l'origine à la fin.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET  # XML produit localement par uiautomator sur l'émulateur

ADB = os.path.join(os.environ["LOCALAPPDATA"], "Android", "Sdk", "platform-tools", "adb.exe")
OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)

FORMATS = {
    # nom : (taille px, densité dpi, onglets à capturer)
    "phone": ("1080x1920", 420, ["Téléphone", "Annuaire", "Contacts", "Paramètres"]),
    "tablet-7": ("1200x1920", 320, ["Téléphone", "Annuaire"]),
    "tablet-10": ("1600x2560", 320, ["Contacts", "Paramètres"]),
}


def adb(*args, binary=False):
    r = subprocess.run([ADB, *args], capture_output=True)
    if r.returncode != 0:
        raise RuntimeError(r.stderr.decode(errors="replace"))
    return r.stdout if binary else r.stdout.decode(errors="replace")


def dump():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    return adb("shell", "cat", "/sdcard/ui.xml")


def tap_text(label):
    # Le libellé le plus bas est celui de la barre d'onglets (« Téléphone » existe aussi dans Paramètres → Langue).
    root = ET.fromstring(dump())
    hits = [tuple(map(int, re.findall(r"\d+", n.get("bounds")))) for n in root.iter("node")
            if n.get("text") == label or n.get("content-desc") == label]
    if not hits:
        raise RuntimeError(f"onglet introuvable : {label}")
    x1, y1, x2, y2 = max(hits, key=lambda b: b[1])
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def demo_status_bar():
    """Barre d'état propre (mode démo de l'interface système Android, pas de l'application)."""
    adb("shell", "settings", "put", "global", "sysui_demo_allowed", "1")
    for extra in (
        ["-e", "command", "exit"],  # repartir de zéro : chaque commande « network » ajoute sinon une icône Wi-Fi
        ["-e", "command", "enter"],
        ["-e", "command", "clock", "-e", "hhmm", "1000"],
        ["-e", "command", "battery", "-e", "level", "100", "-e", "plugged", "false"],
        ["-e", "command", "network", "-e", "mobile", "hide", "-e", "wifi", "show", "-e", "level", "4", "-e", "fully", "true"],
    ):
        adb("shell", "am", "broadcast", "-a", "com.android.systemui.demo", *extra)


try:
    for name, (size, dpi, tabs) in FORMATS.items():
        adb("shell", "wm", "size", size)
        adb("shell", "wm", "density", str(dpi))
        time.sleep(5)
        demo_status_bar()
        for i, tab in enumerate(tabs, 1):
            tap_text(tab)
            time.sleep(3)
            base = os.path.join(OUT, f"{name}-{i}-{tab}")
            open(base + ".png", "wb").write(adb("exec-out", "screencap", "-p", binary=True))
            open(base + ".xml", "w", encoding="utf-8").write(dump())
            print("capturé", base)
finally:
    adb("shell", "wm", "size", "reset")
    adb("shell", "wm", "density", "reset")
