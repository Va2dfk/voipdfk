"""Vidéo de démonstration pour les déclarations Play (services de premier plan), sur l'émulateur.

Usage : python record_demo.py <fichier_mp4_sortie>
Prérequis : app connectée à un vrai compte sur l'émulateur. Le script verrouille l'écran puis attend
un vrai appel entrant (jusqu'à 5 min) ; il filme alors : sonnerie écran verrouillé, réponse, appel
poursuivi en arrière-plan (notification « En appel »), raccrochage, notification « Connecté », Quitter.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET  # XML local produit par uiautomator

ADB = os.path.join(os.environ["LOCALAPPDATA"], "Android", "Sdk", "platform-tools", "adb.exe")
OUT = sys.argv[1]
REMOTE = "/sdcard/voipdfk-demo.mp4"


def adb(*a):
    return subprocess.run([ADB, *a], capture_output=True).stdout.decode(errors="replace")


def tap(label, lowest=False):
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    root = ET.fromstring(adb("shell", "cat", "/sdcard/ui.xml"))
    hits = [tuple(map(int, re.findall(r"\d+", n.get("bounds")))) for n in root.iter("node")
            if label in (n.get("text"), n.get("content-desc"))]
    if not hits:
        print("introuvable :", label)
        return False
    x1, y1, x2, y2 = max(hits, key=lambda b: b[1]) if lowest else hits[0]
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    return True


adb("shell", "input", "keyevent", "HOME")
time.sleep(1)
adb("shell", "input", "keyevent", "SLEEP")
print("PRÊT : écran verrouillé, en attente d'un appel entrant…", flush=True)
for _ in range(300):
    if "state=RINGING" in adb("shell", "dumpsys", "telecom"):
        break
    time.sleep(1)
else:
    sys.exit("Aucun appel reçu en 5 minutes.")

rec = subprocess.Popen([ADB, "shell", "screenrecord", "--time-limit", "120", REMOTE])
print("Appel reçu : enregistrement lancé", flush=True)
time.sleep(5)                                   # sonnerie plein écran, écran verrouillé
adb("shell", "input", "keyevent", "HEADSETHOOK")  # répondre (bouton de casque, via Android Telecom)
time.sleep(7)                                   # écran d'appel
adb("shell", "wm", "dismiss-keyguard")
adb("shell", "input", "keyevent", "HOME")       # l'appel continue en arrière-plan
time.sleep(3)
adb("shell", "cmd", "statusbar", "expand-notifications")
time.sleep(6)                                   # notification « En appel avec … »
adb("shell", "cmd", "statusbar", "collapse")
adb("shell", "monkey", "-p", "com.voipdfk.phone", "1")
time.sleep(3)
tap("Raccrocher")
time.sleep(3)
adb("shell", "cmd", "statusbar", "expand-notifications")
time.sleep(5)                                   # notification « Connecté — extension … » + Quitter
tap("Quitter")
time.sleep(4)
adb("shell", "cmd", "statusbar", "collapse")
time.sleep(1)
adb("shell", "pkill", "-INT", "screenrecord")
rec.wait(timeout=30)
time.sleep(2)
subprocess.run([ADB, "pull", REMOTE, OUT], check=True)
adb("shell", "rm", REMOTE)
print("Vidéo :", OUT)
