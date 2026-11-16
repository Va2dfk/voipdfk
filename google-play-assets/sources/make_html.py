"""Génère icon.html et banner.html à partir des ressources réelles de l'app (aucun logo redessiné).

- Icône : ic_launcher_background.xml + ic_launcher_foreground.xml (icône de lancement de l'app).
- Bannière : logo de l'app tel que dessiné par VoipDfkLogo (ui/components/Common.kt) :
  cercle dégradé ElectricBlue -> Turquoise, combiné Material « Call » en NightBlue, « VOIP » blanc + « DFK » turquoise.
Couleurs : ui/theme/Color.kt.
"""
import re
import sys
from pathlib import Path

root = Path(sys.argv[1])  # D:/claude/appvoipdfk
res = root / "app/src/main/res/drawable"
colors_kt = (root / "app/src/main/java/com/voipdfk/phone/ui/theme/Color.kt").read_text(encoding="utf-8")
C = {m[0]: "#" + m[1][2:] for m in re.findall(r"val (\w+) = Color\(0x([0-9A-Fa-f]{8})\)", colors_kt)}

fg = (res / "ic_launcher_foreground.xml").read_text(encoding="utf-8")
bg = (res / "ic_launcher_background.xml").read_text(encoding="utf-8")
handset = re.search(r'pathData="([^"]+)"', fg).group(1)
fg_color = re.search(r'fillColor="([^"]+)"', fg).group(1)
bg_color = re.search(r'fillColor="([^"]+)"', bg).group(1)
tx, ty = re.search(r'translateX="([\d.]+)"', fg).group(1), re.search(r'translateY="([\d.]+)"', fg).group(1)
sc = re.search(r'scaleX="([\d.]+)"', fg).group(1)

out = Path(__file__).parent
(out / "icon.html").write_text(f"""<!doctype html>
<html><head><meta charset="utf-8"><title>icon</title>
<style>html,body{{margin:0;width:512px;height:512px;overflow:hidden;background:{bg_color}}}</style></head>
<body>
<svg width="512" height="512" viewBox="0 0 108 108" xmlns="http://www.w3.org/2000/svg">
  <rect width="108" height="108" fill="{bg_color}"/>
  <g transform="translate({tx},{ty}) scale({sc})"><path fill="{fg_color}" d="{handset}"/></g>
</svg>
</body></html>
""", encoding="utf-8")

(out / "banner.html").write_text(f"""<!doctype html>
<html lang="fr"><head><meta charset="utf-8"><title>banner</title>
<style>
  html,body{{margin:0;width:1024px;height:500px;overflow:hidden}}
  body{{background:radial-gradient(ellipse 70% 90% at 80% 15%, {C['DeepBlue']} 0, {C['NightBlue']} 70%);
       font-family:Roboto,"Segoe UI",sans-serif;color:{C['White']};
       display:flex;align-items:center;justify-content:center}}
  .wrap{{display:flex;align-items:center;gap:44px}}
  .badge{{width:196px;height:196px;border-radius:50%;flex:none;
         background:linear-gradient(135deg,{C['ElectricBlue']},{C['Turquoise']});
         display:flex;align-items:center;justify-content:center;
         box-shadow:0 0 0 10px rgba(67,229,212,.08),0 18px 50px rgba(0,0,0,.35)}}
  .mark{{font-weight:900;font-size:96px;line-height:1;letter-spacing:-2px}}
  .mark .dfk{{color:{C['Turquoise']}}}
  .mark .phone{{font-weight:300;letter-spacing:0;margin-left:14px}}
  .sub{{color:{C['ElectricBlue']};font-size:17px;letter-spacing:8px;font-weight:500;margin:14px 0 26px 4px}}
  .rule{{width:72px;height:4px;border-radius:2px;background:{C['Turquoise']};margin:26px 0 22px 4px}}
  .slogan{{font-size:30px;font-weight:400;color:#dbeaf5;margin-left:2px}}
</style></head>
<body><div class="wrap">
  <div class="badge">
    <svg width="108" height="108" viewBox="0 0 24 24"><path fill="{C['NightBlue']}" d="{handset}"/></svg>
  </div>
  <div>
    <div class="mark">VOIP<span class="dfk">DFK</span><span class="phone">Phone</span></div>
    <div class="rule"></div>
    <div class="slogan">La VoIP au service des radioamateurs.</div>
  </div>
</div></body></html>
""", encoding="utf-8")
print("ok", C)
