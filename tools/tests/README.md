# Integrationstests

End-to-End-Tests für `Kepler-Server` (v14-Spielprotokoll, RCON, DB) und `Kepler-Web` (HTTP). Jedes Szenario legt eine
eigene Datenbank an, startet die gebauten Distributionen (`distZip`) im Hintergrund auf freien Ports und prüft Pakete,
Seiten und Tabellen. Nur Python-Standardbibliothek.

## Voraussetzungen

- JDK 25 (Build und Server). Gesucht wird `KEPLER_TEST_JAVA_HOME`, dann `/usr/lib/jvm/java-25-openjdk-amd64`, dann `JAVA_HOME`.
- Lokale MariaDB mit Admin-Zugang über die CLI `mariadb` (oder `mysql`). Standard: `root` ohne Passwort über den Socket.
  Anders per Env: `KEPLER_TEST_MYSQL_USER`, `KEPLER_TEST_MYSQL_PASSWORD`, `KEPLER_TEST_MYSQL_HOST` (der Host gilt auch für die
  Server, Standard `127.0.0.1`). Die Server verbinden sich als `kepler`/`verysecret`; der User wird bei Bedarf angelegt und
  bekommt Rechte auf die Test-DBs.
- Python 3.8+.
- Optional für `browser/browser`: Node.js mit dem Modul `playwright` (lokal oder global, `npm root -g` wird gesucht) und
  dessen Chromium (`npx playwright install chromium`). Fehlt etwas, endet das Szenario mit SKIP (Exit 77) und Hinweis.

## Ausführen

```bash
python3 tools/tests/run_all.py                    # gradlew distZip, dann alle Szenarien nacheinander
python3 tools/tests/run_all.py --no-build web/core server/badges   # Auswahl (Name oder Glob, 'groups' = beide)
python3 tools/tests/run_all.py --no-build -j 3 'server/*'          # parallel (Szenarien sind unabhängig)
python3 tools/tests/run_all.py --list
python3 tools/tests/server/vouchers.py            # einzeln (braucht einen gebauten distZip)
```

`run_all.py` zeigt am Ende eine Tabelle (PASS/FAIL/SKIP/TIMEOUT) und endet mit Exit-Code 1, wenn etwas fehlschlug. Die
Ausgabe jedes Szenarios liegt in `/tmp/kepler-tests-logs.*`; bei Fehlern werden die letzten Zeilen direkt gezeigt (`-v`:
alles). Ein Szenario gibt jede Prüfung als `OK`/`FAIL` aus, endet mit einer Zusammenfassung und Exit-Code ≠ 0 bei Fehlern
(77 = übersprungen). Seriell dauert die Suite etwa 20 Minuten (Wartezeiten auf Scheduler, Watchdog und Spiele).

## CI

`.github/workflows/tests.yml` führt die Suite bei Pull Requests, Pushes auf `master` und manuell (`workflow_dispatch`) aus:
MariaDB 11.4 als Service-Container, Admin per `KEPLER_TEST_MYSQL_*` über TCP. Weil die Verbindungen dort nicht von
`localhost` kommen, legt der Job vorher `kepler@'%'` mit Rechten auf `kepler\_t\_%` an. Ohne Playwright endet der
Browser-Test mit SKIP. Die Szenarien laufen dort mit `-j 3`.

## Sicherheit

- Test-DBs heißen immer `kepler_t_<szenario>`; andere Namen (vor allem `kepler`) lehnt der Harness ab.
- Jede DB wird am Ende gelöscht (samt Grant für `kepler@localhost`), auch bei Fehlern, Exceptions und SIGTERM (Timeout in
  `run_all.py`); gestartete Server werden dann ebenfalls beendet, auch mitten im Hochfahren.
- Laufverzeichnisse der Server (entpackte Distribution, `server.ini`, Logs) liegen in `/tmp/kepler-test.*` und werden am
  Ende gelöscht; `KEPLER_TEST_KEEP=1` behält sie zur Fehlersuche. Ins Repo wird nichts geschrieben.

## Aufbau

| Pfad | Inhalt |
|---|---|
| `harness/v14client.py` | v14-Client (`V14Client`: Login per SSO, Räume, Chat, `send`/`recv_all`/`wait_for`), Kodierung (B64/VL64, `body()`, `Reader`), RCON (`rcon()`), DB-Helfer (`create_db`, `create_user`, `create_flat`, `sql`), `Server` (Kepler-Server im Hintergrund), `check()`/`done()` |
| `harness/webclient.py` | `WebClient` (Cookies, Redirects optional, `raw()`), `WebServer` (Kepler-Web, Templates aus `tools/www-tpl`), `create_web_user`/`hash_password` (echtes Argon2 über `Argon2Hash.java`) |
| `harness/smoke.py` | Kurztest des Spielservers: Login, Räume, Chat |
| `server/*.py` | ein Szenario pro portiertem Server-Feature, `features.py` alle zusammen, `migrations.py` prüft `tools/migrations` gegen `tools/kepler.sql` (und dass `update.1.9` bei Duplikaten bzw. `update.1.11` bei abweichenden Zeilen mit gleichem Key (Recycler, Spawn-Rotation, Fuseright in anderer Schreibweise, eigene Spalte) abbricht, ohne etwas zu löschen, und eine eigene AUTO_INCREMENT-Spalte verträgt), `races.py` gleichzeitige Registrierung/Gutscheine im Spiel |
| `web/*.py` | ein Szenario pro Web-Bereich (core, register, news, minimail, homes, groups, recommended, staff, site, deploy, login_throttle: Login-Sperre in der DB über Web-Neustart und Spiel-Login), `final.py` bereichsübergreifend inkl. Crawl aller GET-Routen, `races.py` gleichzeitige Registrierung, Gutscheine und HC-Kauf zwischen Website und Hotel (auch mit veraltetem Cache im Spielserver) |
| `browser/browser.py` + `browser.js` | echter Browser-Durchlauf (Chromium über Playwright): Formulare ausfüllen und klicken wie ein User (Registrierung als Mädchen, Logout/Login über Header- und Startseiten-Formular, `/client` mit `sw1`–`sw6`, Motto, Passwort mit Prüfung des alten, Gutschein im Purse, Homes, Tag-Suche, Housekeeping: News mit CSRF und Vorschau, User-Suche/Credits, Bann/Entbann, Raum-Werbung; normaler User abgewiesen). Danach: SSO-Ticket der Client-Seite = `users.sso_ticket` und v14-Login damit. Schlägt fehl bei 4xx/5xx eigener Seiten, Skriptfehlern und Konsolenfehlern, die nicht von der fehlenden web-gallery kommen |

## Browser-Test und web-gallery

Die Havana-web-gallery (CSS/JS/Bilder) ist nicht im Repo. `browser.js` erwartet daher 404 für `/web-gallery/*`,
`/c_images/*` (News-Bilder), `/habbo-imaging/*` (Avatar-Imager) und `/public/hk/*` (HK-CSS) und ersetzt die globalen Objekte der gallery (`$`, `HabboView`,
`Event.observe`, …, Liste `GALLERY`) durch leere Platzhalter, damit der Rest der eigenen Inline-Skripte trotzdem läuft. Externe
Hosts werden blockiert. Ohne gallery-JS nicht im Browser testbar (nur per HTTP in `web/*.py`): Minimail schreiben/lesen,
Gästebuch, Home-/Gruppen-Bearbeitung mit Drag & Drop und Web Store, Gruppe kaufen und Gruppen-Dialoge, Foren-Dialoge,
Freunde-Suche/-Verwaltung, Club-Kauf, „Enter Hotel“-Popup (ohne gallery öffnet der Link `/client` als normales Fenster). Purse
und Tag-Suche funktionieren auch ohne gallery (Enter schickt das Formular ab). Screenshots: `KEPLER_TEST_SHOTS=<dir>`.

## Neues Szenario

```python
#!/usr/bin/env python3
"""Was geprüft wird."""
import os, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from webclient import *            # oder: from v14client import *  (nur Spielserver)

db = DB_PREFIX + 'myfeature'
create_db(db)                                       # frische DB aus tools/kepler.sql, wird beim Beenden gelöscht
uid = create_user(db, 'alice', 'tA', rank=7)        # SSO-Ticket tA (nach dem Login verbraucht: vor Re-Login neu setzen)
room = create_flat(db, uid, 'My flat')
with Server(db) as srv:                             # extra_env={'KEY_NAME': ...} überschreibt server.ini-Keys
    c = V14Client().connect(port=srv.port)
    c.login_sso('tA')
    c.send(7)                                       # GET_INFO
    check('GET_INFO -> USER_OBJECT', find(c.recv_all(), 5) is not None)
    rcon(srv.rcon_port, 'refresh_credits', user_id=uid)
    check('error.log empty', srv.error_log() == '', srv.error_log())
done()
```

`V14Client(verbose=True)` gibt jedes Paket aus; Paketnamen kommen aus `MessageHandler.java` und `outgoing/**`.
Protokoll: Client→Server `B64(len,3) + B64(header,2) + body`, Server→Client `B64(header,2) + body + chr(1)`;
`writeInt` = VL64, `writeString` = Bytes + `chr(2)`, Zeichensatz ISO-8859-1.

## Manueller Test

Was nur ein echter v14-Client oder die web-gallery zeigt (Guide-Pakete, Mädchen-Figur, Loader/SSO, Gruppenbadge im
Hotel, Homes/Minimail/Gruppen-Dialoge, HK-CSS), steht als Checkliste in [`MANUELLER_TEST.md`](MANUELLER_TEST.md).
