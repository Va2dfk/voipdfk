# Messages texte par XMPP — serveur Prosody sur servervoip

> **À appliquer par l'administrateur sur servervoip.** L'app (et Claude) ne touche jamais au serveur (`CLAUDE.md`).
> Remplace `docs/MESSAGES_ASTERISK.md` (messages SIP), qui n'est plus nécessaire.

But : un serveur XMPP léger sur la même machine qu'Asterisk/FreePBX. Les comptes XMPP sont les extensions FreePBX, avec le même mot de passe : `1000@pbx.voipdfk.com`. Aucun compte à créer.

Ce que l'app utilise : messages 1:1, messages hors ligne, historique serveur (MAM), accusés de livraison, gestion de flux (reprise après coupure réseau). Salon de groupe : préparé plus bas, désactivé.

## 1. Paquets (Debian 12)

```
apt install prosody lua-dbi-mysql
prosodyctl about        # noter la version (0.12.x attendue)
```

## 2. Authentification sur les extensions FreePBX

FreePBX garde le mot de passe de chaque poste dans `asterisk.sip` (`keyword = 'secret'`). Vérifier :

```
mysql -e "SELECT id, keyword FROM asterisk.sip WHERE keyword='secret' LIMIT 3"
```

Créer une base séparée avec une **vue en lecture seule** au format attendu par `mod_auth_sql` (table `authreg` : `username`, `realm`, `password`) ; rien n'est ajouté dans la base de FreePBX :

```sql
CREATE DATABASE xmpp_auth;
CREATE SQL SECURITY DEFINER VIEW xmpp_auth.authreg AS
  SELECT id AS username, 'pbx.voipdfk.com' AS realm, data AS password
  FROM asterisk.sip WHERE keyword = 'secret';
CREATE USER 'prosody_auth'@'localhost' IDENTIFIED BY '<MOT_DE_PASSE_LONG>';
GRANT SELECT ON xmpp_auth.authreg TO 'prosody_auth'@'localhost';
```

Module communautaire :

```
prosodyctl install --server=https://modules.prosody.im/rocks/ mod_auth_sql
```

> `mod_auth_sql` n'annonce officiellement que d'anciennes versions de Prosody : **tester** (étape 6). S'il ne fonctionne pas, repli : `mod_auth_external_insecure` avec un petit script qui lit la même vue.

Les mots de passe transitent en clair **dans** TLS (SASL PLAIN) : le chiffrement est donc obligatoire (étape 4).

## 3. Configuration

`/etc/prosody/conf.d/voipdfk.cfg.lua` :

```lua
-- Debian inclut conf.d/ après VirtualHost "localhost" : revenir à la section globale,
-- sinon les options ci-dessous ne s'appliqueraient qu'à localhost.
Host "*"

-- Pas de fédération : seulement nos clients.
modules_disabled = { "s2s" }
allow_registration = false
c2s_require_encryption = true
c2s_ports = { 5222 }
storage = "internal"                     -- messages, archives : fichiers locaux de Prosody

VirtualHost "pbx.voipdfk.com"
  authentication = "sql"                 -- seule l'authentification lit MySQL
  sql = { driver = "MySQL", database = "xmpp_auth", host = "localhost",
          username = "prosody_auth", password = "<MOT_DE_PASSE_LONG>" }
  modules_enabled = {
    "mam";        -- historique serveur (XEP-0313)
    "carbons";    -- plusieurs appareils pour un même poste
    "smacks";     -- reprise de session (XEP-0198)
    "csi_simple"; -- économie de batterie quand l'app est en arrière-plan
    "blocklist";  -- bloquer un poste (exigence Google Play)
  }
  archive_expires_after = "3m"           -- historique gardé 3 mois
  default_archive_policy = true

-- Salon de groupe (plus tard) : décommenter.
-- Component "salon.pbx.voipdfk.com" "muc"
--   modules_enabled = { "muc_mam" }
```

Le fichier contient le mot de passe MySQL : `chown root:prosody` et `chmod 640`.

Dans `/etc/prosody/prosody.cfg.lua`, vérifier que `log` écrit le niveau `info` dans `/var/log/prosody/prosody.log` (pour fail2ban).

## 4. Certificat TLS pour pbx.voipdfk.com

Pas de serveur web ici : Let's Encrypt avec **défi DNS** (ex. certbot + plugin de ton fournisseur DNS), puis :

```
prosodyctl --root cert import /etc/letsencrypt/live
```

Ajouter la même commande en crochet de renouvellement certbot (`--deploy-hook`).

## 5. Pare-feu, fail2ban, Zabbix

```
ufw allow 5222/tcp comment 'XMPP clients VoipDFK'
```

`/etc/fail2ban/filter.d/prosody-auth.conf` :

```
[Definition]
failregex = Failed authentication attempt \(not-authorized\) for user .* from IP: <HOST>
```

`/etc/fail2ban/jail.d/prosody.conf` :

```
[prosody-auth]
enabled  = true
port     = 5222
filter   = prosody-auth
logpath  = /var/log/prosody/prosody.log
maxretry = 5
bantime  = 1h
```

> Vérifier la ligne exacte d'un échec dans le journal avant d'activer (un mauvais mot de passe volontaire), puis `fail2ban-regex /var/log/prosody/prosody.log /etc/fail2ban/filter.d/prosody-auth.conf`.
> Important : un même mot de passe sert à SIP et XMPP ; un bannissement sur l'un doit être pris au sérieux sur l'autre.

Zabbix : élément `net.tcp.service[tcp,,5222]` et `proc.num[lua5.4,,,prosody]` (adapter au nom du processus), déclencheur si 0.

## 6. Vérification

```
systemctl restart prosody && prosodyctl check
```

1. Depuis un client de test (ex. Conversations ou Gajim sur ton téléphone/PC) : connexion `1000@pbx.voipdfk.com` avec le mot de passe SIP du 1000.
2. Mauvais mot de passe 5 fois : l'IP est bannie (`fail2ban-client status prosody-auth`).
3. Message de 1000 vers 1001 hors ligne, puis connexion de 1001 : le message arrive.
4. `prosodyctl check connectivity pbx.voipdfk.com` (ou test du port 5222 de l'extérieur).

## 7. Messages vocaux (partage de fichiers, XEP-0363)

Module `http_file_share`, inclus dans Prosody 0.12. Aucun nouveau nom DNS ni certificat : les liens utilisent `pbx.voipdfk.com` et son certificat déjà importé.

Ajouter **à la fin** de `/etc/prosody/conf.d/voipdfk.cfg.lua` :

```lua
-- Messages vocaux de l'app : seulement des fichiers audio, gardés 3 mois comme les messages.
Component "upload.pbx.voipdfk.com" "http_file_share"
  http_host = "pbx.voipdfk.com"                     -- liens https://pbx.voipdfk.com:5281/file_share/...
  modules_disabled = { "s2s" }
  http_file_share_allowed_file_types = { "audio/*" }
  http_file_share_size_limit = 1024*1024            -- 1 Mo ; l'app s'arrête à 2 min (≈ 500 Ko)
  http_file_share_expires_after = 90*24*3600        -- 3 mois (en secondes dans Prosody 0.12)
  http_file_share_daily_quota = 20*1024*1024        -- 20 Mo par poste et par jour
  http_file_share_global_quota = 2*1024*1024*1024   -- 2 Go au total sur le disque
```

Le port HTTPS par défaut de Prosody est 5281, ouvert sur toutes les interfaces. Le certificat est choisi automatiquement d'après le nom demandé (`pbx.voipdfk.com`).

```
ufw allow 5281/tcp comment 'Prosody messages vocaux VoipDFK'
systemctl restart prosody && prosodyctl check
```

Vérification de l'extérieur : `curl -sI https://pbx.voipdfk.com:5281/file_share/` doit répondre sans erreur de certificat (un code 404 ou 405 est normal).

- Les fichiers sont dans `/var/lib/prosody/` (stockage `internal`) ; surveiller l'espace disque.
- Un lien de fichier est secret mais pas protégé par mot de passe : quiconque a le lien peut écouter le message jusqu'à son expiration.
- Après le renouvellement du certificat, le même `prosodyctl cert import` + redémarrage couvre aussi le port 5281.

## Points connus

- Changer le mot de passe d'un poste dans FreePBX change aussi son mot de passe XMPP (même source), sans rien redémarrer.
- Un poste supprimé dans FreePBX ne peut plus se connecter ; ses archives restent jusqu'à expiration (3 mois).
- Les Yealink/Cisco ne reçoivent pas ces messages (décision : l'app est la priorité).
