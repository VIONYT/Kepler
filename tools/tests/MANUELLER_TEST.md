# Manueller Test mit echtem v14-Client und web-gallery

Die automatischen Tests (`run_all.py`) sprechen das v14-Protokoll mit einem Python-Client und testen die Website per HTTP und
headless Chromium **ohne** web-gallery. Was davon nur ein echter Shockwave-Client oder das JavaScript der web-gallery zeigt,
steht hier. Jeder Punkt: **Tun** → **Erwartet** → **Wenn nicht**.

## Vorbereitung

Installation und Konfiguration stehen ausführlich in der README
([Manuelle Installation](../../README.de.md#manuelle-installation) bzw.
[Schnellstart mit Docker](../../README.de.md#schnellstart-mit-docker)); hier nur, was für den Test zusätzlich gilt.

1. Datenbank frisch aus `tools/kepler.sql` (alle Strukturänderungen schon eingearbeitet, ohne `update.1.34.sql`). Eine
   bestehende DB vom letzten Upstream-Stand bekommt `tools/migrations/update.1.5.sql` und `update.1.7.sql` bis
   `update.1.10.sql` in dieser Reihenfolge (README,
   [Bestehende Installation aktualisieren](../../README.de.md#bestehende-installation-aktualisieren),
   `update.1.34.sql` nicht einspielen).
2. Server starten:
   - **Start:** Spielserver mit `./gradlew :Kepler-Server:run` (Arbeitsverzeichnis `Kepler-Server/`: dort entstehen
     `server.ini`, `server.log`, `error.log`), in einem zweiten Terminal die Website mit `./gradlew :Kepler-Web:run`
     (Arbeitsverzeichnis Repo-Root, Standard `http://localhost:8080`). Nicht `./gradlew run`: das startet beide Tasks
     nacheinander, die Website also erst nach dem Ende des Spielservers.
   - **SnowStorm** (Schritt 18): `:Kepler-Server:run` findet `tools/snowstorm_maps` nicht. Stattdessen das Fat-JAR aus
     dem Repo-Root starten (eigene `server.ini` und Logs im Repo-Root, von Git ignoriert) oder die Distribution wie in
     der README, und `snowstorm.create.game.enabled` = `true` setzen:

     ```bash
     ./gradlew fatJar
     java -jar Kepler-Server/build/libs/Kepler-Server-all.jar
     ```

   - **Paket-Log:** in `server.ini` `log.received.packets=true` und `log.sent.packets=true` setzen (nur in der Datei,
     Umgebungsvariablen wirken bei diesen Keys nicht): dann steht jedes Paket mit Header-ID im Log des Spielservers.
3. web-gallery (CSS/JS/Bilder des Havana-CMS) und HK-CSS nach `tools/www` legen, z. B. die Ordner `web-gallery/`,
   `c_images/` und `public/` aus https://github.com/Quackster/Kepler-www/, sodass
   `http://localhost:8080/web-gallery/...` die Dateien liefert.
4. Client-Dateien und `loader.*` wie in der README, Schritte [6](../../README.de.md#6-client-dateien-und-web-gallery)
   und [7](../../README.de.md#7-website-konfigurieren); bei Ablage in `tools/www` brauchen die URLs Port 8080.

   Die Website liest `settings` alle 30 s neu, der Spielserver nach `:reload settings` (Änderungen im Housekeeping
   gelten in beiden sofort).
5. Zwei Accounts über `/register` anlegen (A wird Admin, B bleibt normaler User), A per
   `UPDATE users SET rank = 7 WHERE username = '<A>'` zum Admin machen und A neu einloggen (Rang und Rechte lädt der
   Server beim Login). Logs: Spielserver `error.log`/`server.log` in `Kepler-Server/` (Fat-JAR: Repo-Root), Website
   `error.web.log`/`server.web.log` im Repo-Root (Docker: `docker compose logs`, Dateien unter `/kepler` bzw.
   `/kepler/web` im Container).

## Spiel (v14-Client)

| # | Tun | Erwartet | Wenn nicht |
|---|---|---|---|
| 1 | Auf der Website einloggen, „Enter Hotel“ bzw. `/client` öffnen | Shockwave lädt, Login ohne Passworteingabe (SSO), Hotelansicht | Quelltext von `/client`: `sw2` (Game), `sw4` (MUS), `sw6` (`use.sso.ticket=1;sso.ticket=…`, muss gleich `users.sso_ticket` sein); Ladefehler → `loader.*`-URLs im Browser direkt öffnen; Verbindungsfehler → Ports/Firewall, Paket-Log |
| 2 | `/client` neu laden | Wieder Login (jedes Mal neues Ticket) | `users.sso_ticket` vor/nach vergleichen |
| 3 | Mit Account aus der Registrierung als **Mädchen** einloggen | Avatar wird vollständig angezeigt (Figur `registration.figure.female`, Standard `5150160001700017250163001`) | Fehlende Körperteile → im Hotel-Editor eine gültige Mädchen-Figur speichern, deren `users.figure` in `registration.figure.female` eintragen |
| 4 | Kurz aus- und wieder einloggen | Badge `ACH_Login1` (bzw. höhere Stufe am Folgetag) in der Badge-Liste; bei Registrierung vor ≥ 1 Monat `ACH_RegistrationDuration…` | Tabellen `achievements` (Definitionen), `users_achievements` |
| 5 | Motto im Hotel ändern | Badge `ACH_Motto1` | wie 4 |
| 6 | Zeile in `cms_alerts` (`user_id`, `alert_type`, `message`, `is_disabled` = 0) anlegen, dann einloggen | Nach der Willkommensnachricht ein Alert mit dem Text, danach `is_disabled` = 1 | Paket-Log: `ALERT` (139) |
| 7 | `INSERT INTO rooms_entry_badges (room_id, badge) VALUES (<Raum>, 'XXX')`, RCON `refreshroombadges`, Raum betreten | Badge `XXX` erscheint sofort in der Badge-Liste | `users_badges`, RCON-Log |
| 8 | `INSERT INTO rooms_ads (room_id, url, image, enabled, is_loading_ad) VALUES (<Raum>, '<Klick-URL>', '<Bild-URL>', 1, 0)`, `:reload ads`, Raum betreten | Werbebild im Raum, Klick öffnet die URL | Paket-Log: `GETROOMAD` (126) → `ROOM_AD` (208); Bild-URL muss vom Browser/Client ladbar sein |
| 9 | Wort in `wordfilter` eintragen, `:reload wordfilter`; B sagt es im Raum und schickt es per Konsole an A | A sieht `bobba` (`wordfilter.word.replacement`), B im eigenen Chat das Original | `users.wordfilter_enabled` von A muss 1 sein |
| 10 | Über die Website eine Gruppe kaufen (`/me` → „My Groups“), als Lieblingsgruppe setzen, mit dem Hotel einen Raum betreten | Gruppenbadge neben dem Avatar; Klick zeigt Gruppeninfo (Name, Beschreibung) | Paket-Log: `GROUP_BADGES` (309), `GET_GROUP_INFO` (231) → `GROUP_INFO` (311); Website-Log: RCON `refreshgroupperms` |
| 11 | Gruppe auf der Website umbenennen / Badge ändern | Andere User im Raum sehen nach Neubetreten das neue Badge | RCON `refreshgroup` im Website-Log |
| 12 | Tag für A per DB (`users_tags`, `room_id` = 0, `group_id` = 0), B klickt A an → Info-Stand „Show tags“ | Tag-Liste wird angezeigt | Paket-Log: `GET_USER_TAGS` (263) → `TAG_LIST` (350) |
| 13 | `UPDATE users SET trade_ban_expiration = UNIX_TIMESTAMP() + 3600 WHERE id = <B>`, Handel mit B starten | Alert, Handel öffnet nicht | Paket-Log `TRADE_OPEN` |
| 14 | Collectable anlegen (`catalogue_collectables`: `store_page`, `admin_page`, `class_names`, `lifetime`, `expiry`), `:reload collectables`, Katalogseite `store_page` öffnen | Nur das aktive Sammelobjekt sichtbar und kaufbar; nach `lifetime` Sekunden nächstes Sprite | `CLAUDE.md` (Collectables) |
| 15 | Gutschein (`vouchers`, `credits` = 10) im Purse einlösen, danach denselben auf der Website `/credits` | Hotel: +10 Credits; Website lehnt ab (schon eingelöst) | `vouchers_history` (Unique-Key Gutschein+User) |
| 16 | **Welcoming Party** (Guides): `settings` `guides.group.id` = Id einer Gruppe, B ist Mitglied und online. Neuer User C (Tutorial nicht beendet, `users.tutorial_finished` = 0) im **eigenen** Raum lädt über die Tutorial-/Einladungs-Oberfläche Guides ein | C: „Guides verfügbar“, Einladung wird verschickt; B bekommt die Einladung, nimmt an → B landet in C's Raum, beide sind Freunde; ohne Annahme nach `guide.search.timeout.minutes` (Standard 2) Hinweis „abgelaufen“ | **Paket-IDs sind aus Upstream und hier ungeprüft:** im Paket-Log nachsehen, ob der Client `GET_TUTORS_AVAILABLE` (355), `INVITE_TUTORS` (356), `ACCEPT_TUTOR_INVITATION` (357), `REJECT_TUTOR_INVITATION` (358), `CANCEL_TUTOR_INVITATIONS` (359) sendet und ob er auf die Antworten `INVITATION` (355), `TUTORS_AVAILABLE` (356), `INVITATION_EXISTS` (358), `INVITATION_FOLLOW_FAILED` (359) reagiert. Abweichende IDs in `MessageHandler` bzw. `getHeader()` korrigieren |
| 17 | B nach Annahme `guide.completion.minutes` (Standard 60) Online-Zeit von C abwarten, C loggt sich aus und ein | `users_statistics.players_guided` von B +1, Alert | `users_statistics.guided_by`, `guided_at_online_time` |
| 18 | BattleBall- oder SnowStorm-Spiel zu Ende spielen | Danach Badge `ACH_GamePlayed…`; Spiel steht in der Lobby-Liste, auch nach Neustart des Servers | `games_played_history`, `users_statistics` |
| 19 | Auf der Website im Housekeeping B bannen, während B im Hotel ist | B fliegt mit Bann-Meldung raus, Login auf Website und im Hotel abgelehnt | RCON `disconnect_user`, Tabelle `users_bans` |
| 20 | Auf der Website im Housekeeping B Credits geben, während B im Hotel ist | Kontostand im Purse aktualisiert sich ohne Relog | RCON `refresh_credits` |
| 21 | Motto auf der Website (`/me` oder Einstellungen) ändern, während A im Hotel ist | Neues Motto sofort im Hotel | RCON `refresh_looks` |
| 22 | Freundschaftsanfrage auf der Website („Search Habbos“) an B, B ist im Hotel | Anfrage erscheint sofort in B's Konsole; Freund über die Website entfernen → verschwindet aus der Konsole | RCON `friend_request` / `remove_friend` |
| 22a | A ist im Hotel und schaltet in den Website-Einstellungen „Online-Status zeigen“ aus | B (Freund, im Hotel) sieht A nach dem nächsten Konsolen-Update offline, ohne dass A neu einloggt; Anfragen/Folgen/Wortfilter ebenso sofort | RCON `refresh_settings` |

## Website (mit web-gallery)

| # | Tun | Erwartet | Wenn nicht |
|---|---|---|---|
| 1 | Startseite, `/me`, `/community`, `/articles`, `/credits`, `/games`, `/help` öffnen | Gestylt wie das Havana-CMS, keine Fehler in der Browser-Konsole (F12) außer fehlenden Bildern | 404 auf `/web-gallery/...` → Pfad in `tools/www` bzw. `static.content.path` prüfen |
| 2 | `/register`: Captcha-Bild, Formular ausfüllen | Captcha-Bild sichtbar; danach eingeloggt auf `/me` | Kein Bild → Schriftarten (fontconfig) fehlen, notfalls `registration.captcha` = `false` |
| 3 | Minimail auf `/me`: B als Freund, Nachricht schreiben, Antwort, Papierkorb, leeren | minimail.js-Oberfläche funktioniert, Zähler „unread“ stimmt | Konsole: Fehler in `minimail.js`? Endpunkte `/minimail/*` (siehe CLAUDE.md) |
| 4 | Eigene Home-Seite `/home/<name>`: „Edit“, Sticker aus dem Web Store kaufen, per Drag & Drop platzieren, Notiz, Hintergrund, speichern | Kauf zieht Credits ab (nur wenn nicht im Hotel eingeloggt), Positionen bleiben nach Neuladen | `cms_stickers`, `users_transactions`; Hinweis „nicht im Hotel“ ist Absicht |
| 5 | Gästebuch auf B's Home schreiben, als B löschen | Eintrag erscheint/verschwindet ohne Neuladen | `cms_guestbook_entries` |
| 6 | Home von B bewerten | Sterne-Widget speichert, eigener Home nicht bewertbar | `homes_ratings` |
| 7 | Gruppe kaufen (GroupPurchase-Dialog), Gruppen-Home bearbeiten, Badge-Editor, Einstellungen, Mitglied B aufnehmen (exklusive Gruppe) | Dialoge öffnen und speichern | `groups_details`, `groups_memberships`, `groups_edit_sessions` |
| 8 | Forum der Gruppe: Thread starten (Captcha), antworten, als Owner anheften/schließen/löschen | Thread-Liste, „NEW“-Markierung, Moderation | `cms_forum_threads`, `cms_forum_replies` |
| 9 | Club kaufen (`/club`), Freunde verwalten (`/profile?tab=…`), Tag-Suche `/tag/<tag>` | Dialoge funktionieren, Credits abgezogen, HC-Ablauf verlängert | `users.club_expiration`, `users_transactions` |
| 10 | Housekeeping `/allseeingeye/hk` als A (Rang ≥ `housekeeping.min.rank`, Standard 6) mit HK-CSS | Gestylte Seiten; News anlegen erscheint unter `/articles`; als B → Weiterleitung zum HK-Login, POST → 403 | `housekeeping_audit_log` |
| 11 | Website über HTTPS hinter Reverse-Proxy (`site.path` = `https://…`) | Session-Cookie hat `Secure`; Client-IP stimmt nur mit `trusted.proxies` in `webserver-config.ini` | Response-Header `Set-Cookie` prüfen |

Gefundene Abweichungen bitte mit Schritt-Nummer, Paket-Log-Auszug bzw. Browser-Konsole und Log-Dateien melden.
