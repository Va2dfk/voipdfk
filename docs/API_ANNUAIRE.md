# Contrat API — Annuaire VOIPDFK pour l'app Android

## État actuel (vérifié le 2026-11-15)

| Endpoint | Existe ? | Usage dans l'app |
|---|---|---|
| `https://services.voipdfk.com/export.php?format=csv` | **Oui** (56 lignes) | Source de repli, utilisée aujourd'hui |
| `https://services.voipdfk.com/export.php?format=vcf` | Oui | Non utilisé |
| `https://services.voipdfk.com/api/android/directory.json` | **Non — proposé** | Source principale dès qu'il existera |

Format CSV observé : `Extension,Indicatif,Nom,Composer`, UTF-8 avec BOM, champs entre guillemets.

L'app essaie d'abord le JSON. S'il échoue (404, réseau, format), elle lit le CSV.
Le dernier annuaire valide est conservé en cache (DataStore) et sert hors ligne.
Actualisation automatique : au lancement si le cache a plus de 24 h ; manuelle via « Actualiser ».

## Endpoint JSON proposé

`GET https://services.voipdfk.com/api/android/directory.json`

- HTTPS obligatoire (l'app refuse `http://`).
- Public en lecture, comme l'export CSV actuel (aucune donnée sensible). Si une
  authentification devient nécessaire, prévoir HTTP Basic avec l'extension/mot de passe SIP
  et le signaler : l'app devra alors l'envoyer (non implémenté).
- `Content-Type: application/json; charset=utf-8`
- Recommandé : `ETag` / `Cache-Control: max-age=3600`.

```json
{
  "version": 1,
  "generated": "2026-11-15T10:00:00Z",
  "entries": [
    { "extension": "1000", "callsign": "VA2DFK", "name": "VA2DFK David" },
    { "extension": "1001", "callsign": "VE2VB",  "name": "VE2VB Benoît" }
  ],
  "conferences": [
    { "number": "302245", "label": "Conférence principale" }
  ]
}
```

Règles :
- `extension` : chaîne de chiffres, unique. Les entrées sans extension sont ignorées.
- `callsign`, `name` : chaînes, peuvent être vides.
- Champs supplémentaires ignorés par l'app (ajout compatible).
- `conferences` : optionnel, pas encore lu par l'app (liste codée en dur dans `VoipDfkConferences`).
- Un tableau JSON racine `[ {...}, ... ]` est aussi accepté.

Les alias et favoris de l'utilisateur restent **locaux** : l'app n'écrit jamais sur le serveur.
