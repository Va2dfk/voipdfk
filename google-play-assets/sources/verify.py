"""Vérifie les fichiers de google-play-assets contre les exigences de Google Play Console.

Usage : python verify.py <dossier_google-play-assets>
Règles (Play Console, fiche de l'application) :
- Icône : PNG 512x512, 1 Mo max.
- Bannière (feature graphic) : PNG 24 bits sans transparence ou JPEG, 1024x500, 15 Mo max.
- Captures : PNG 24 bits sans transparence ou JPEG, 8 Mo max, côtés 320–3840 px,
  le grand côté au plus le double du petit ; téléphone : 2 à 8 captures.
- Tablette 10 pouces : côtés de 1080 à 7680 px.
"""
import sys
from pathlib import Path

root = Path(sys.argv[1])
MB = 1024 * 1024
errors = []


def info(p):
    b = p.read_bytes()
    if b[:8] != b"\x89PNG\r\n\x1a\n":
        errors.append(f"{p.name} : pas un PNG")
        return 0, 0, -1, len(b)
    return int.from_bytes(b[16:20], "big"), int.from_bytes(b[20:24], "big"), b[25], len(b)


def check(p, size=None, max_bytes=8 * MB, no_alpha=True, side=(320, 3840)):
    w, h, ctype, n = info(p)
    ok = []
    if size and (w, h) != size:
        errors.append(f"{p} : {w}x{h} au lieu de {size[0]}x{size[1]}")
    if not size:
        if not (side[0] <= min(w, h) and max(w, h) <= side[1]):
            errors.append(f"{p} : côtés hors limites {side}")
        if max(w, h) > 2 * min(w, h):
            errors.append(f"{p} : rapport largeur/hauteur supérieur à 2")
        if h < w:
            errors.append(f"{p} : pas en portrait")
    if no_alpha and ctype in (4, 6):
        errors.append(f"{p} : PNG avec transparence (non accepté)")
    if n > max_bytes:
        errors.append(f"{p} : {n} octets, dépasse {max_bytes}")
    print(f"{p.relative_to(root)} : {w}x{h}, {n / 1024:.0f} Ko, {'RGB' if ctype == 2 else 'RGBA' if ctype == 6 else ctype}")


check(root / "voipdfk-play-icon.png", (512, 512), 1 * MB, no_alpha=False)
check(root / "voipdfk-play-banner.png", (1024, 500), 15 * MB)
phones = sorted((root / "phone").glob("*.png"))
for p in phones:
    check(p)
for p in sorted((root / "tablet-7").glob("*.png")):
    check(p)
for p in sorted((root / "tablet-10").glob("*.png")):
    check(p, side=(1080, 7680))
if not 2 <= len(phones) <= 8:
    errors.append(f"{len(phones)} captures de téléphone (2 à 8 attendues)")

print("\n" + ("\n".join("ERREUR " + e for e in errors) if errors else "Tous les fichiers respectent les exigences."))
sys.exit(1 if errors else 0)
