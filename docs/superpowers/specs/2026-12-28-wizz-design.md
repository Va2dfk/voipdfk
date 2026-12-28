# Wizz (nudge) dans les messages — conception

Approuvée par VA2DFK le 2026-12-28.

- **But** : clin d'œil à MSN ; attirer l'attention d'un poste depuis sa conversation.
- **Approche retenue** : message normal « Wizz ! » + `<attention xmlns='urn:xmpp:attention:0'/>` (XEP-0224). Écartées : signal seul (invisible sur les anciennes versions, non archivé) ; texte seul (n'importe quel « Wizz » ferait trembler l'écran).
- **Réception, conversation à l'écran** : tremblement ~1 s, vibration, son maison (`res/raw/wizz.wav`).
- **Réception, ailleurs** : notification sur le canal `wizz_v1` (son et vibration propres).
- **Limite** : 1 Wizz / 10 s / poste, à l'envoi (bouton grisé) et à la réception (affiché, mais silencieux).
- **Silencieux / Ne pas déranger** : ni son ni vibration (même règle que la sonnerie, `ringAction`).
- **Rattrapage ou livraison tardive** : dans l'historique seulement, sans tremblement.
- **Hors périmètre** : réglage pour désactiver les Wizz (bloquer le poste suffit).
