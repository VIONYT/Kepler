# Kepler

[English](README.md) | **Deutsch**

[![Tests](https://github.com/VIONYT/Kepler/actions/workflows/tests.yml/badge.svg)](https://github.com/VIONYT/Kepler/actions/workflows/tests.yml)
[![License: AGPL v3](https://img.shields.io/badge/License-AGPL_v3-blue.svg)](LICENSE.txt)

Kepler ist ein Habbo-Hotel-Server-Emulator für den **v14-Client** (2007). Er ist in Java auf Basis von Netty und
MariaDB geschrieben und bringt mit **Kepler-Web** eine Website (CMS) nach dem Vorbild des Havana-Emulators von
Quackster mit, die dieselbe Hotel-Datenbank nutzt: News, Registrierung, Habbo Homes, Gruppen und Foren, Minimail,
Credits, Habbo Club und ein Administrationsbereich für Staff-Mitglieder („Housekeeping“).

Dieses Repository ist ein gepflegter Fork von [Quackster/Kepler](https://github.com/Quackster/Kepler), dessen
Entwicklung eingestellt ist. Der Fork läuft mit JDK 25, Gradle 9, Netty 4.2, HikariCP 7 und MariaDB Connector/J 4,
ergänzt das Modul Kepler-Web und portiert viele Funktionen aus dem Upstream-Branch `develop`.

## Inhaltsverzeichnis

- [Funktionen](#funktionen)
- [Screenshots](#screenshots)
- [Voraussetzungen](#voraussetzungen)
- [Installation mit einem Befehl](#installation-mit-einem-befehl)
- [Schnellstart mit Docker](#schnellstart-mit-docker)
- [Manuelle Installation](#manuelle-installation)
- [Konfigurationsreferenz](#konfigurationsreferenz)
- [Administration](#administration)
- [Bestehende Installation aktualisieren](#bestehende-installation-aktualisieren)
- [Öffentlicher Betrieb](#öffentlicher-betrieb)
- [Entwicklung](#entwicklung)
- [Fehlerbehebung](#fehlerbehebung)
- [Mitwirken](#mitwirken)
- [Lizenz](#lizenz)
- [Danksagung](#danksagung)

## Funktionen

### Spielserver

- **Login und Registrierung** im Client (SSO-Ticket von der Website oder Benutzername/Passwort), mit Begrenzung von
  Fehlversuchen.
- **Navigator**: öffentliche und private Räume, Suche, eigene Räume, Favoriten, empfohlene Räume; Räume anlegen,
  Einstellungen, Rechte, Klingel, Rauswerfen und Bewertungen.
- **Öffentliche Räume mit ihrer Originallogik**: Habbo Lido und Diving Deck (Springen), Rooftop Rumble (Wobble
  Squabble), Infobus mit Umfragen, Space Café, Sun Terrace und Durchgänge zwischen öffentlichen Räumen.
- **Möbel**: Katalog, Geschenke, Teleporter, Würfel, Glücksrad, Roller, Raumdimmer, Post-its, Getränke, Tausch von
  Credit-Möbeln, automatischer Rare-Wechsel, Möbel-Recycler, Sammelobjekte, Handel.
- **Kamera** (Fotos) über den MUS-Server.
- **Haustiere** (Hund, Katze, Krokodil), **Bots**, **Soundmaschine und Jukebox**.
- **Spiele**: BattleBall und SnowStorm (Lobbys, Spielverlauf), Spielhallen mit Schach, Poker, Tic Tac Toe und
  Schiffe versenken.
- **Soziales**: Messenger-Konsole (Freunde, Anfragen, Nachrichten, Folgen, Einladen), Ignorierliste, Raum-Events,
  Habbo Club mit monatlichen Geschenken, Geldbörse (Purse) mit Credit-Log und Gutscheinen, Credit-Scheduler.
- **Community-Funktionen**: Tutorial und Guide-Programm „Welcoming Party“, Achievements (als Badges vergeben), Badges
  und Raum-Eintritts-Badges, Gruppen-Badges in Räumen, User-Tags, Wortfilter, Raum-Werbung, Account-Alerts,
  Spielerstatistiken, Transaktions-Log.
- **Moderation**: Call for Help, Moderatoraktionen (Alert, Rauswurf, Bann, Raum-Alert/-Rauswurf), Chatlog,
  Audit-Log.
- **Chat-Befehle** und eine **RCON**-Schnittstelle zur Fernsteuerung (wird von der Website genutzt).

### Website (Kepler-Web)

- Startseite, Login, Registrierung mit Bild-Captcha, `/me` und `/client` (v14-Shockwave-Loader mit SSO-Login).
- News-Artikel mit Archiv und Kategorien.
- Habbo Homes mit Stickern, Notizen, Widgets, Gästebuch und Bewertungen sowie ein Web Store für Sticker und
  Hintergründe.
- Gruppen: Kauf, Gruppenseiten, Mitglieder, Badge-Editor und Foren (Threads, Antworten, Moderation).
- Minimail, Community-Seite (empfohlene und bestbewertete Räume, Hot Groups, neueste Themen, zufällige Habbos,
  Tag-Wolke), Tag-Suche.
- Kontoeinstellungen (Privatsphäre, Wortfilter, Handel, E-Mail, Passwort, Freunde), Credits mit Gutschein-Einlösung
  und Transaktionsverlauf, Habbo-Club-Kauf, Sammelobjekte, Spiel-Highscores, FAQ.
- Housekeeping unter `/allseeingeye/hk`: Dashboard, News, Banns, Transaktionen, User bearbeiten, Raum-Werbung,
  Raum-Badges und Einstellungen, mit CSRF-Schutz und Audit-Log.

Nicht umgesetzt, weil der v14-Client kein Gegenstück hat: Garderobe, Messenger-Kategorien und Pixel. Unterstützt wird
nur der Shockwave-v14-Client (kein Flash-Client). Eine ausführliche Liste aller portierten Funktionen und ihrer
Grenzen steht in den Entwicklernotizen in [CLAUDE.md](CLAUDE.md).

## Screenshots

<details>
<summary>Screenshots anzeigen</summary>

**Hotel-Ansicht**

![Hotel-Ansicht](https://i.imgur.com/8eFvtdA.png)

**Automatischer Rare-Wechsel**

![Automatischer Rare-Wechsel](https://i.imgur.com/8RTFFqD.png)

**Kamera**

![Kamera](https://i.imgur.com/emseVbU.png)

**BattleBall**

![BattleBall-Lobby](https://i.imgur.com/a3MgkzU.png)

![BattleBall-Spiel](https://i.imgur.com/eUGmcwR.png)

**Schach**

![Schach](https://i.imgur.com/xundc8M.png)

**Tic Tac Toe**

![Tic Tac Toe](https://i.imgur.com/tTG5SVE.png)

</details>

## Voraussetzungen

| Komponente | Version | Benötigt für |
|---|---|---|
| JDK | 25 oder neuer | Bauen und Ausführen (bei Docker nicht nötig, das Image bringt es mit). Muss das aktive JDK sein (`java -version`, `JAVA_HOME`). |
| MariaDB | 11.4 (getestet) | Immer. Wird von Docker und der CI genutzt; ältere Versionen werden in der CI nicht getestet. MySQL wird nicht unterstützt (MariaDB-JDBC-Treiber, MariaDB-eigene SQL-Syntax in `tools/kepler.sql`). |
| Schriftarten | beliebig | Das Captcha der Registrierung, gezeichnet mit Java AWT (Docker-Image: `fontconfig`, `font-dejavu`). |
| v14-Client-Dateien und web-gallery | [Quackster/Kepler-www](https://github.com/Quackster/Kepler-www/) | Spielen und gestylte Seiten. Nicht enthalten, siehe [Client-Dateien](#6-client-dateien-und-web-gallery). |
| Shockwave Player | | Spieler. Der v14-Client ist eine Adobe-Shockwave-Anwendung (Director); jeder Spieler braucht einen Browser oder eine Umgebung, die das Shockwave-Plugin noch ausführen kann. |
| Docker + Compose | aktuell | Nur für die [Installation mit einem Befehl](#installation-mit-einem-befehl) (installiert es, falls es fehlt) und den [Schnellstart mit Docker](#schnellstart-mit-docker). |
| Python | 3.8+ | Nur für die [Integrationstests](#tests). |

## Installation mit einem Befehl

`install.sh` richtet auf einem Linux-Server mit Docker ein komplettes Hotel ein: Spielserver, Website, MariaDB, die
v14-Client-Dateien und einen Administrator-Account. Ziel sind Debian und Ubuntu; andere Distributionen sollten
funktionieren, wenn Docker dort läuft und sie apt, dnf, yum, zypper oder pacman nutzen. Windows wird nicht unterstützt: dort WSL2 oder den
[Schnellstart mit Docker](#schnellstart-mit-docker) verwenden.

```bash
curl -fsSL https://raw.githubusercontent.com/VIONYT/Kepler/master/install.sh | sudo bash
```

Die URL funktioniert, sobald dieser Installer auf `master` liegt. Für einen anderen Branch das Skript aus diesem Branch
nehmen und ihn weitergeben: `curl -fsSL https://raw.githubusercontent.com/VIONYT/Kepler/<branch>/install.sh | sudo bash -s -- --branch <branch>`.

Ohne Rückfragen, zum Beispiel auf einem Server mit Domain:

```bash
curl -fsSL https://raw.githubusercontent.com/VIONYT/Kepler/master/install.sh | sudo bash -s -- --yes --host hotel.example.com
```

In einem Klon installiert `sudo ./install.sh` in diesen Klon statt nach `/opt/kepler`.

Was es macht:

1. Prüft das System (Linux, Arbeitsspeicher, Speicherplatz, freie Ports) und fragt die Einstellungen ab;
   Standardwerte stehen in Klammern.
2. Installiert fehlende Werkzeuge (`git`, `curl`, `openssl`) und nach Rückfrage (mit `--yes` ohne Rückfrage) Docker
   Engine mit Compose-Plugin über das offizielle Skript von Docker ([get.docker.com](https://get.docker.com)).
3. Klont den Code nach `/opt/kepler` oder aktualisiert einen bestehenden Checkout (`git pull --ff-only`).
4. Legt `.env` aus `.env.example` an (`chmod 600`), mit zufälligen Datenbank-Passwörtern und den URLs für den Host.
5. Lädt die Client-Dateien nach `client/` (Site-Ordner der Website, `SITE_FILES_DIR` in `.env`) und stellt die
   `http://localhost/`-URLs in `gamedata/external_variables.txt` und `external_texts.txt` auf die Website um.
6. Führt `docker compose up -d --build` aus und wartet, bis alle drei Dienste gesund sind.
7. Registriert den Administrator über die Website wie einen Spieler und gibt ihm Rang 7. Das Captcha ist für diese
   Registrierung abgeschaltet und wird direkt danach wieder eingeschaltet.
8. Zeigt die URLs (Website, `/client`, Housekeeping `/allseeingeye/hk`), den Administrator-Login und die Befehle für
   Logs, Stoppen, Starten, Update und Deinstallation.

| Option | Standard | Bedeutung |
|---|---|---|
| `--yes` | | Nichts fragen: installiert Docker, falls es fehlt, und lädt die Client-Dateien, außer mit `--no-client`; nimmt Optionen, Standardwerte und erzeugte Passwörter. |
| `--dir DIR` | `/opt/kepler` bzw. der Klon, in dem das Skript liegt | Installationsverzeichnis. |
| `--repo REPO`, `--branch BRANCH` | `VIONYT/Kepler`, `master` | Zu klonender Code: GitHub `owner/name` oder eine Git-URL. |
| `--host HOST` | IPv4-Adresse des Rechners an der Standardroute | Hostname oder IP, über die Spieler Website und Spiel erreichen. Hinter NAT, auf einem Cloud-Server oder für ein öffentliches Hotel die öffentliche IP bzw. den öffentlichen Namen angeben; der Installer warnt bei privaten Adressen. |
| `--web-port PORT` | `8080` | Port der Website. |
| `--hotel-name NAME` | `Habbo` | Name des Hotels (`SITE_NAME`). |
| `--admin-user NAME` | `admin` | Administrator-Account. Gibt es ihn schon, behält er sein Passwort; Rang 7 bekommt er nur, wenn der Name mit dieser Option oder in der Abfrage angegeben wurde. |
| `--admin-password PW` | erzeugt | 6–32 Zeichen mit Buchstabe und Zahl oder Sonderzeichen, nicht gleich dem Namen. Nur beim Anlegen des Accounts verwendet. Optionen sind in der Prozessliste sichtbar; besser die Abfrage oder das erzeugte Passwort nutzen. |
| `--admin-email EMAIL` | `admin@example.com` | E-Mail des Administrators. |
| `--no-client` | | Client-Dateien nicht herunterladen; sie selbst nach `tools/www` legen (`SITE_FILES_DIR`). |
| `--client-repo URL` | `https://github.com/Quackster/Kepler-www` | Quelle der Client-Dateien. |

Host, Port und Hotelname gelten nur für eine neue Installation; später in `.env` (und die URLs in
`client/gamedata/external_variables.txt` und `external_texts.txt`) ändern und `docker compose up -d` ausführen.

> [!IMPORTANT]
> Die Client-Dateien (etwa 1,3 GB) sind originale Habbo-Client-Dateien aus dem Fremd-Repository
> [Quackster/Kepler-www](https://github.com/Quackster/Kepler-www/), nicht Teil von Kepler. Der Installer weist vor dem
> Herunterladen darauf hin; `--no-client` überspringt sie. Sie sind urheberrechtlich geschützt (Sulake) und fallen
> nicht unter Keplers Lizenz; für ihre Nutzung ist der Betreiber verantwortlich.

**Erneut ausführen** behält die Daten, `.env`, die Passwörter und die Client-Dateien. Es aktualisiert den Code (hat
sich dabei der Installer geändert, macht die neue Version weiter), baut das neue Image (schlägt das fehl, bleibt das
laufende Hotel unberührt), sichert die Datenbank nach `backups/`, spielt die Migrationen ein (siehe
[Bestehende Installation aktualisieren](#bestehende-installation-aktualisieren)) und startet das Hotel neu. Das
Administrator-Passwort fragt es nicht noch einmal ab. Um die Client-Dateien neu zu laden, vorher `client/` löschen.

**Sicherheitshinweise**

- `install-credentials.txt` im Installationsverzeichnis (`chmod 600`) enthält das Administrator-Passwort. Das Passwort
  auf der Website (Kontoeinstellungen) ändern und die Datei löschen.
- Der Installer ändert die Firewall nicht. Spieler brauchen den Website-Port (8080), den Spiel-Port (12321) und den
  MUS-Port (12322) über TCP. Den RCON-Port (12309) nie öffnen; `compose.yml` veröffentlicht ihn nicht. Docker
  veröffentlicht die Ports an `ufw` vorbei, also bei Bedarf in einer Cloud-Firewall bzw. Security Group einschränken.
- Der Installer richtet nur `http://` ein. Für ein öffentliches Hotel einen HTTPS-Reverse-Proxy vor die Website
  setzen, siehe [Öffentlicher Betrieb](#öffentlicher-betrieb).

## Schnellstart mit Docker

Docker ist der empfohlene Weg, Kepler zu betreiben. Ein Image enthält Spielserver und Website; `compose.yml` startet
beide zusammen mit MariaDB.

1. **Repository klonen.**

   ```bash
   git clone https://github.com/VIONYT/Kepler.git
   cd Kepler
   ```

2. **Umgebungsdatei anlegen** und anpassen:

   ```bash
   cp .env.example .env
   ```

   `MYSQL_PASSWORD` und `MARIADB_ROOT_PASSWORD` vor dem ersten Start setzen; MariaDB liest sie nur beim Anlegen des
   Datenbank-Volumes. `MYSQL_HOSTNAME=mariadb` (der Name des Datenbank-Dienstes) und `MYSQL_PORT=3306` beibehalten.
   Alles Weitere steht unter [Umgebungsvariablen](#umgebungsvariablen).

3. **Client-Dateien und web-gallery hinzufügen.** Die Ordner `dcr/`, `gamedata/`, `web-gallery/`, `c_images/` und
   `public/` aus [Quackster/Kepler-www](https://github.com/Quackster/Kepler-www/) nach `tools/www` im Repository
   kopieren (wird schreibgeschützt in `kepler-web` eingebunden). Die `LOADER_*`-Standardwerte in `.env` zeigen
   bereits auf diese Pfade (`http://localhost:8080/dcr/...`, `http://localhost:8080/gamedata/...`). Ohne web-gallery
   funktionieren die Seiten, sind aber ungestylt. Ein anderer Ordner lässt sich mit `SITE_FILES_DIR` in `.env`
   einbinden. `gamedata/external_variables.txt` lässt Möbel-Downloads, Bilder und Figurdaten von `http://localhost/`
   (Port 80) laden, `external_texts.txt` enthält ebenfalls eine solche URL; das durch den eigenen
   `STATIC_CONTENT_PATH` ersetzen.

4. **Bauen und starten.**

   ```bash
   docker compose up -d --build
   ```

   Das startet drei Dienste: `mariadb`, `kepler` (Spielserver) und `kepler-web` (Website). Beim ersten Start
   importiert MariaDB `tools/kepler.sql` in ein leeres Volume. Die Ports `SERVER_PORT` (12321), `MUS_PORT` (12322)
   und `BIND_PORT` (8080) werden veröffentlicht; RCON und MariaDB bleiben im Docker-Netzwerk.

5. **Website öffnen** unter <http://localhost:8080> und unter `/register` einen Account registrieren.

6. **Sich selbst zum Administrator machen** (`YourName` ersetzen). Der Spielserver liest den Rang beim Login, also
   neu verbinden, falls man schon im Hotel ist:

   ```bash
   echo "UPDATE users SET rank = 7 WHERE username = 'YourName';" | docker compose exec -T mariadb sh -c 'mariadb -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"'
   ```

7. **Hotel betreten** über `/client` (braucht Shockwave, siehe [Voraussetzungen](#voraussetzungen)).

Nützliche Befehle:

```bash
docker compose logs -f kepler kepler-web   # Logs verfolgen
git pull && docker compose up -d --build   # aktualisieren (vorher Migrationen einspielen, siehe „Bestehende Installation aktualisieren“)
docker compose down                        # stoppen
docker compose down -v                     # stoppen und Datenbank löschen
```

Dauerhaft gespeichert wird nur die Datenbank (Volume `kepler-mariadb`). Konfiguration, Logs und Website-Sessions in
den Containern gehen beim Neuerstellen der Container verloren, User müssen sich dann neu einloggen. Das Löschen des
Volumes entfernt alle Hotel-Daten; der nächste Start importiert `tools/kepler.sql` erneut. Datenbank-Migrationen
werden **nicht** automatisch eingespielt, siehe
[Bestehende Installation aktualisieren](#bestehende-installation-aktualisieren).

> [!NOTE]
> In `.env` gesetzte Website-Einstellungen (`SITE_PATH`, `LOADER_*`, …) werden bei jedem Start von `kepler-web` in
> die Tabelle `settings` geschrieben; Änderungen daran im Housekeeping gelten also nur bis zum nächsten Neustart.
> Stattdessen in `.env` ändern (siehe [Umgebungsvariablen](#umgebungsvariablen)).

> [!NOTE]
> Das Image enthält `tools/snowstorm_maps` nicht. SnowStorm ist standardmäßig deaktiviert
> (`snowstorm.create.game.enabled = false`); vor dem Aktivieren die Maps in den Spielserver einbinden, zum Beispiel
> mit einer `compose.override.yml`:
>
> ```yaml
> services:
>   kepler:
>     volumes:
>       - ./tools/snowstorm_maps:/kepler/tools/snowstorm_maps:ro
> ```

## Manuelle Installation

Die folgenden Schritte gelten für Linux. Unter Windows Docker oder WSL verwenden (`gradlew.bat` ist nicht im
Repository); die gebauten Zips enthalten aber auch `.bat`-Startskripte.

### 1. Voraussetzungen installieren und Repository klonen

JDK 25, MariaDB und Git installieren, zum Beispiel `openjdk-25-jdk` und `mariadb-server` unter Debian/Ubuntu, sofern
die Distribution sie anbietet, oder [Eclipse Temurin](https://adoptium.net/) und die
[MariaDB-Pakete](https://mariadb.org/download/).

`java -version` muss 25 melden, und falls `JAVA_HOME` gesetzt ist, muss es auf JDK 25 zeigen (`./gradlew` und die
Startskripte bevorzugen es gegenüber `PATH`). Prüfen mit `echo $JAVA_HOME` und `./gradlew --version` (Daemon JVM).
Ist ein anderes JDK der Standard, `JAVA_HOME` auf das JDK-25-Verzeichnis setzen und dessen `bin` in `PATH` nach vorne
stellen.

```bash
git clone https://github.com/VIONYT/Kepler.git
cd Kepler
```

Alle folgenden Befehle werden im Verzeichnis `Kepler` ausgeführt, sofern ein Schritt nichts anderes angibt.

### 2. Datenbank anlegen

Kepler verwendet standardmäßig die Datenbank `kepler`, den Datenbankbenutzer `kepler` und das Passwort `verysecret`
auf `127.0.0.1:3306`. Den Platzhalter `verysecret` durch ein eigenes Passwort ersetzen und dieses in den Schritten 4
und 5 verwenden.

```bash
sudo mariadb -e "CREATE DATABASE IF NOT EXISTS kepler;
CREATE USER IF NOT EXISTS 'kepler'@'localhost' IDENTIFIED BY 'verysecret';
GRANT ALL PRIVILEGES ON kepler.* TO 'kepler'@'localhost';"
```

Schema und Daten importieren:

```bash
mariadb -u kepler -p kepler < tools/kepler.sql
```

`tools/kepler.sql` enthält das vollständige aktuelle Schema mit allen Grunddaten: Jede Schemaänderung steht direkt in
der jeweiligen Tabellendefinition. Eine neue Installation importiert nur diese Datei; die Dateien in `tools/migrations`
dienen nur zum Aktualisieren bestehender Datenbanken, `update.1.34.sql` wird gar nicht verwendet. Es werden keine
Accounts angelegt.

### 3. Server und Website bauen

**Aus dem Quellcode bauen (empfohlen).** Der erste Build lädt Abhängigkeiten von Maven Central und jitpack.io.

```bash
./gradlew distZip
mkdir -p ../hotel
unzip -q Kepler-Server/build/distributions/Kepler-Server.zip -d ../hotel
unzip -q Kepler-Web/build/distributions/Kepler-Web.zip -d ../hotel
mkdir -p ../hotel/Kepler-Server/tools
cp -r tools/snowstorm_maps ../hotel/Kepler-Server/tools/
```

Das ergibt `../hotel/Kepler-Server` (Startskript `bin/Kepler-Server`, Bibliotheken in `lib/`) und
`../hotel/Kepler-Web` (`bin/Kepler-Web`, `lib/`, Templates in `tools/www-tpl`, statische Dateien in `tools/www`). Der
Server liest die SnowStorm-Maps aus `tools/snowstorm_maps` relativ zu seinem Arbeitsverzeichnis, daher die Kopie.

**Release-Zips.** Statt selbst zu bauen, kann man die fertigen Zips von der
[Releases-Seite](https://github.com/VIONYT/Kepler/releases) laden (siehe [CI](#continuous-integration-und-releases)):
`Kepler-<tag>.zip` (Ordner `Kepler-Server` mit `run.sh`/`run.bat`, `tools/kepler.sql`, `tools/migrations` und
`tools/snowstorm_maps`), `Kepler-Web-<tag>.zip` (Ordner `Kepler-Web` mit `run-web.sh`/`run-web.bat`) und
`SHA256SUMS.txt`. Im Ordner mit den Downloads:

```bash
sha256sum -c SHA256SUMS.txt
mkdir -p ../hotel
unzip -q Kepler-v1.33.zip -d ../hotel
unzip -q Kepler-Web-v1.33.zip -d ../hotel
```

Die Ordner `../hotel/Kepler-Server` und `../hotel/Kepler-Web` funktionieren dann wie in den folgenden Schritten, nur
mit `sh run.sh` und `sh run-web.sh` (Windows: `run.bat` und `run-web.bat`) statt `bin/Kepler-Server` und
`bin/Kepler-Web` starten. Der Entwicklungs-Build `latest` von 2022 dort ist der alte Code ohne Kepler-Web; nicht
verwenden.

### 4. Spielserver konfigurieren und starten

Den Server aus seinem Ordner starten. Konfigurationsdateien und Logs entstehen im **aktuellen Arbeitsverzeichnis**.

```bash
cd ../hotel/Kepler-Server
bin/Kepler-Server
```

Unter Windows: `bin\Kepler-Server.bat`.

Der erste Start schreibt `server.ini` und `log4j.properties`. Schlägt die Datenbankanmeldung fehl, loggt der Server
`Could not connect` und beendet sich; dann `server.ini` anpassen (siehe [server.ini](#serverini)) und erneut starten.
Alternativ lässt sich jeder Key als [Umgebungsvariable](#umgebungsvariablen) übergeben, zum Beispiel
`MYSQL_PASSWORD=secret bin/Kepler-Server`.

Nach einem erfolgreichen Start stehen diese drei Zeilen im Log (in beliebiger Reihenfolge):

```text
Multi User Server (MUS) is listening on 127.0.0.1:12322
RCON (remote connection) is listening on 127.0.0.1:12309
Game server is listening on 127.0.0.1:12321
```

Alle Dienste binden standardmäßig an `127.0.0.1`. Für Spieler auf anderen Rechnern `server.bind` und `mus.bind` auf
`0.0.0.0` (oder eine bestimmte Adresse) setzen; `rcon.bind` bleibt auf `127.0.0.1` (siehe
[Öffentlicher Betrieb](#öffentlicher-betrieb)).

### 5. Website starten

In einem zweiten Terminal, ausgehend vom `Kepler`-Verzeichnis:

```bash
cd ../hotel/Kepler-Web
bin/Kepler-Web
```

Unter Windows: `bin\Kepler-Web.bat`.

Aus dem Ordner `Kepler-Web` heraus starten: Templates (`tools/www-tpl`), statische Dateien (`tools/www`),
Session-Dateien (`tmp/`) und die Konfiguration werden relativ zum Arbeitsverzeichnis aufgelöst. Der erste Start
schreibt `webserver-config.ini` und `log4j.web.properties`; die Datenbank-Standardwerte sind dieselben wie beim
Server. Schlägt die Datenbankanmeldung fehl (`Could not connect`), in `webserver-config.ini` dieselben
`[Database]`-Werte wie in `server.ini` eintragen (oder `MYSQL_PASSWORD=... bin/Kepler-Web` übergeben) und erneut
starten. Das Log endet mit `Web server is listening on 127.0.0.1:8080`.

Startreihenfolge: MariaDB, dann der Spielserver, dann die Website. Beide Prozesse legen fehlende Standardzeilen in der
Tabelle `settings` an und lassen sich mit Strg+C (SIGINT) oder SIGTERM beenden; der Spielserver loggt
`Shutting down server!`.

### 6. Client-Dateien und web-gallery

Diese Dateien sind nicht Teil des Repositorys und werden vom Betreiber bereitgestellt. Die einfachste Quelle ist
[Quackster/Kepler-www](https://github.com/Quackster/Kepler-www/): Die Ordner `dcr/`, `gamedata/`, `web-gallery/`,
`c_images/` und `public/` lassen sich direkt in den statischen Ordner der Website kopieren
(`../hotel/Kepler-Web/tools/www` bei manueller Installation; für Docker der Ordner in `SITE_FILES_DIR`, standardmäßig
`tools/www` im Repository und `client/` nach dem Installer mit einem Befehl) und passen zu den Standard-URLs des
Loaders.

- **v14-Client**: `habbo.dcr` und die übrigen DCR-Dateien, `external_variables.txt` und `external_texts.txt`. Aus dem
  statischen Ordner der Website ausliefern (zum Beispiel `tools/www/dcr/14.1_b8/` und `tools/www/gamedata/`) oder von
  einem beliebigen anderen Webserver, und die `loader.*`-Einstellungen darauf zeigen lassen (Schritt 7).
- **web-gallery** (CSS, JavaScript und Bilder des CMS): nach `tools/www` legen, sodass sie unter
  `<static.content.path>/web-gallery/...` erreichbar ist. Ohne sie funktionieren die Seiten, sind aber ungestylt.
  Das Housekeeping-CSS gehört nach `tools/www/public/hk/css/`, News-Bilder nach `tools/www/c_images/`.

### 7. Website konfigurieren

Website- und Loader-Einstellungen liegen in der Tabelle `settings` (vollständige Liste unter
[Tabelle settings](#tabelle-settings)). Setzen lassen sie sich per SQL, im Housekeeping (Einstellungsseite, Rang 7)
oder als Umgebungsvariablen beim Start von Kepler-Web (`SITE_PATH=https://hotel.example.com bin/Kepler-Web`).

Die Standardwerte passen für eine lokale Installation, außer den Client-URLs, die auf Port 80 zeigen. Wird der
Client aus `tools/www` ausgeliefert (Schritt 6), diese Anweisungen in `mariadb -u kepler -p kepler` ausführen:

```sql
UPDATE settings SET value = 'http://localhost:8080/dcr/14.1_b8/habbo.dcr' WHERE setting = 'loader.dcr';
UPDATE settings SET value = 'http://localhost:8080/gamedata/external_variables.txt' WHERE setting = 'loader.external.variables';
UPDATE settings SET value = 'http://localhost:8080/gamedata/external_texts.txt' WHERE setting = 'loader.external.texts';
```

Wurden `bind.port` oder die Game-/MUS-Ports geändert, diese URLs, `loader.game.port`/`loader.mus.port` und
`site.path`/`static.content.path` entsprechend anpassen. Für ein öffentliches Hotel müssen außerdem `site.path`,
`static.content.path` und `loader.game.ip`/`loader.mus.ip` geändert werden (siehe
[Öffentlicher Betrieb](#öffentlicher-betrieb)). `loader.game.ip`/`loader.mus.ip` und ihre Ports sind die Adressen,
mit denen sich der **Browser des Spielers** verbindet, nicht die Bind-Adressen. Die Website übernimmt Änderungen
innerhalb von 30 Sekunden.

### 8. Administrator-Account anlegen und Hotel betreten

1. Unter `/register` (oder im Client) registrieren.
2. Den Account mit demselben Datenbank-Client wie in Schritt 7 hochstufen und neu einloggen (Rang und Rechte werden
   beim Login geladen):

   ```sql
   UPDATE users SET rank = 7 WHERE username = 'YourName';
   ```

3. `/client` öffnen. Der Loader meldet sich bei jedem Seitenaufruf mit einem neuen SSO-Ticket an.
4. Housekeeping: `/allseeingeye/hk` (ab Rang 6); dort das Passwort ein zweites Mal eingeben.

## Konfigurationsreferenz

### Ports

| Dienst | Standard | Einstellung | Öffentlich freigeben |
|---|---|---|---|
| Game | 12321 | `server.bind` / `server.port` in `server.ini` | ja |
| MUS (Kamera) | 12322 | `mus.bind` / `mus.port` in `server.ini` | ja |
| RCON | 12309 | `rcon.bind` / `rcon.port` in `server.ini`; Kepler-Web nutzt `rcon.ip` / `rcon.port` | **niemals** |
| Website | 8080 | `bind.ip` / `bind.port` in `webserver-config.ini` | über einen Reverse Proxy |

Beim Game-, MUS- und RCON-Server deaktiviert eine leere Bind-Adresse oder Port `0` den jeweiligen Listener (es wird
ein Fehler geloggt).

### server.ini

Wird beim ersten Start im Arbeitsverzeichnis des Spielservers angelegt.

| Abschnitt | Key | Standard |
|---|---|---|
| `[Server]` | `server.bind`, `server.port` | `127.0.0.1`, `12321` |
| `[Rcon]` | `rcon.bind`, `rcon.port` | `127.0.0.1`, `12309` |
| `[Mus]` | `mus.bind`, `mus.port` | `127.0.0.1`, `12322` |
| `[Database]` | `mysql.hostname`, `mysql.port` | `127.0.0.1`, `3306` |
| `[Database]` | `mysql.user`, `mysql.password`, `mysql.database` | `kepler`, `verysecret`, `kepler` |
| `[Logging]` | `log.received.packets`, `log.sent.packets` | `false` (`true` loggt jedes Paket mit seiner Header-ID) |
| `[Console]` | `debug` | `false` (derzeit ungenutzt) |

### webserver-config.ini

Wird beim ersten Start im Arbeitsverzeichnis von Kepler-Web angelegt.

| Abschnitt | Key | Standard |
|---|---|---|
| `[Site]` | `site.directory` | `tools/www` (statische Dateien, web-gallery) |
| `[Global]` | `bind.ip`, `bind.port` | `127.0.0.1`, `8080` |
| `[Global]` | `trusted.proxies` | leer (kommagetrennte IPs von Reverse Proxys, exakter Vergleich) |
| `[Rcon]` | `rcon.ip`, `rcon.port` | `127.0.0.1`, `12309` (RCON des Spielservers) |
| `[Database]` | `mysql.*` | wie in `server.ini` |
| `[Template]` | `template.directory`, `template.name`, `page.encoding` | `tools/www-tpl`, `default-en`, `utf-8` |

### Umgebungsvariablen

Jeder Key in `server.ini` und `webserver-config.ini` lässt sich durch eine Umgebungsvariable überschreiben: `.` durch
`_` ersetzen und Großbuchstaben verwenden (`mysql.hostname` → `MYSQL_HOSTNAME`). Eine gesetzte, nicht leere Variable
hat Vorrang vor der Datei. Boolesche Keys (`log.received.packets`, `log.sent.packets`) lassen sich nur in `server.ini`
setzen; `LOG_RECEIVED_PACKETS`, `LOG_SENT_PACKETS` und `DEBUG` in `.env.example` haben keine Wirkung.

Außerdem schreibt Kepler-Web bei jedem Start alle [Website-Einstellungen](#tabelle-settings), die als
Umgebungsvariable gesetzt sind, in die Tabelle `settings` (Name nach derselben Regel: `site.path` → `SITE_PATH`,
`loader.dcr` → `LOADER_DCR`).
Einstellungen des Spielservers lassen sich so nicht setzen.

### Tabelle settings

Spiel- und Website-Einstellungen liegen in der Datenbanktabelle `settings`. In `tools/kepler.sql` ist die Tabelle leer;
Spielserver und Website legen beim Start jeden fehlenden Key mit seinem Standardwert an. Werte lassen sich per SQL,
mit `:setconfig` oder auf der Einstellungsseite im Housekeeping ändern. Die Website übernimmt Änderungen innerhalb
von 30 Sekunden, der Spielserver nach `:reload settings` oder dem RCON-Befehl `reload_settings` (Speichern im
Housekeeping lädt Website und Spielserver neu). Einige Werte, etwa `rare.cycle.pages`, werden nur beim Start gelesen.

Website-Einstellungen:

| Key | Standard | Zweck |
|---|---|---|
| `site.name` | `Habbo` | Name des Hotels |
| `site.path` | `http://localhost:8080` | Öffentliche URL der Website (bei `https://` bekommt das Session-Cookie das Flag `Secure`) |
| `static.content.path` | `http://localhost:8080` | Basis-URL der web-gallery und anderer statischer Dateien |
| `loader.game.ip`, `loader.game.port` | `127.0.0.1`, `12321` | Adresse des Spielservers für den Client |
| `loader.mus.ip`, `loader.mus.port` | `127.0.0.1`, `12322` | MUS-Adresse (Kamera) für den Client |
| `loader.dcr` | `http://localhost/dcr/14.1_b8/habbo.dcr` | URL des v14-Clients |
| `loader.external.variables`, `loader.external.texts` | `http://localhost/gamedata/...` | URLs von `external_variables.txt` / `external_texts.txt` |
| `hotel.check.online` | `true` | Hotel-Status über eine Prüfung des RCON-Ports anzeigen (`false` = immer online) |
| `maintenance` | `false` | Jede Seite außer dem Housekeeping auf `/maintenance` umleiten |
| `registration.disabled` | `false` | Registrierungsformular der Website deaktivieren |
| `registration.captcha` | `true` | Captcha für Registrierung und Forenbeiträge |
| `registration.figure.male`, `registration.figure.female` | v14-Figuren | Aussehen neuer Accounts |
| `group.purchase.cost` | `20` | Preis einer Gruppe in Credits |
| `discussions.per.page`, `discussions.replies.per.page` | `10` | Seitengrößen der Foren |
| `housekeeping.min.rank` | `6` | Mindestrang für das Housekeeping |

Ausgewählte Einstellungen des Spielservers:

| Key | Standard | Zweck |
|---|---|---|
| `max.connections.per.ip` | `2` | Gleichzeitige Spielverbindungen pro IP |
| `welcome.message.enabled` | `false` | `welcome.message.content` nach dem Login anzeigen |
| `credits.scheduler.enabled` | `true` | Aktive Spieler erhalten alle `credits.scheduler.interval` (15) Minuten `credits.scheduler.amount` (20) Credits |
| `battleball.create.game.enabled` | `true` | Erstellen von BattleBall-Spielen erlauben |
| `snowstorm.create.game.enabled` | `false` | Erstellen von SnowStorm-Spielen erlauben (braucht `tools/snowstorm_maps`) |
| `tutorial.enabled` | `true` | `ACH_Graduate` vergeben, wenn ein User das Tutorial abschließt (schaltet das v14-Tutorial nicht ab) |
| `guides.group.id` | `0` | Gruppe, deren Mitglieder als Guides agieren (`0` = aus) |
| `wordfilter.enabled` | `true` | Wortfilter (Ersatzwort `wordfilter.word.replacement`, Standard `bobba`) |
| `vouchers.enabled` | `true` | Gutscheinfeld in der Geldbörse im Spiel anzeigen (nur Client-Flag; das Einlösen auf der Website ist nicht betroffen) |
| `room.bots.enabled` | `true` | Bots in Räumen |
| `reset.sso.after.login` | `true` | SSO-Ticket nach der Verwendung ungültig machen |

## Administration

### Ränge

| Rang | Name |
|---|---|
| 1 | Normal (Standard) |
| 2 | Community Manager |
| 3 | Guide |
| 4 | Hobba |
| 5 | Super Hobba |
| 6 | Moderator |
| 7 | Administrator |

Rechte sind im Code definiert (`Fuseright`); die Tabelle `rank_fuserights` in der Datenbank wird nicht genutzt.
Rangänderungen gelten ab dem nächsten Login.

### Chat-Befehle

| Für | Befehle |
|---|---|
| Alle | `:help`, `:about`, `:givedrink`, `:sit`, `:uptime`, `:poof`, `:pickall`, `:usersonline`, `:rgb`, `:afk`, `:motto`, `:chooser`, `:furni`, `:events` |
| Administratoren (Rang 7) | `:coords`, `:givebadge`, `:removebadge`, `:packet`, `:reload`, `:shutdown`, `:setprice`, `:setconfig`, `:hotelalert`, `:ufos`, `:talk`, `:infobus`, `:givecredits` |

`:pickall` und `:rgb` funktionieren nur im eigenen Raum (Administratoren: in jedem Raum); `:chooser` und `:furni`
brauchen Habbo Club. `:help` listet die verfügbaren Befehle auf.

### RCON

Die Website steuert den Spielserver über RCON (Standard `127.0.0.1:12309`). RCON hat **keine Authentifizierung** und
darf daher nie aus nicht vertrauenswürdigen Netzen erreichbar sein. Befehle: `hotel_alert`, `refresh_looks`,
`refresh_hand`, `refresh_club`, `refresh_credits`, `refresh_settings`, `reload_settings`, `refreshroombadges`,
`refreshgroupperms`, `refreshgroup`, `groupdeleted`, `refreshads`, `disconnect_user`, `remove_friend`,
`friend_request`. [`tools/rcon.php`](tools/rcon.php) ist ein Beispiel-Client in PHP.

## Bestehende Installation aktualisieren

1. **Datenbank sichern**: `mariadb-dump -u kepler -p kepler > kepler-backup.sql`.
2. **Hotel stoppen**: `docker compose stop kepler kepler-web` oder beide Prozesse beenden.
3. **Code aktualisieren**: `git pull`.
4. **Fehlende Migrationen** aus [`tools/migrations`](tools/migrations) **einspielen** (siehe unten; bei Docker muss
   der Dienst `mariadb` laufen).
5. **Neu bauen und starten**: `./gradlew distZip` und entpacken wie in [Schritt 3](#3-server-und-website-bauen) oder
   `docker compose up -d --build`.

Die Dateinummern spiegeln nicht die Reihenfolge wider, und `update.1.34.sql` passt nicht zum Schema in
`tools/kepler.sql`; nicht einspielen. Eine Datenbank, die aus `tools/kepler.sql` der letzten Upstream-Version angelegt
wurde, braucht `update.1.5.sql` (Upstream hat sie nie in sein `tools/kepler.sql` übernommen) und die Migrationen des
Forks:

| Migration | Inhalt |
|---|---|
| `update.1.5.sql` | Tierfutter, Wassernäpfe und Spielzeug (Upstream) |
| `update.1.7.sql` | Tabellen und Spalten der portierten Serverfunktionen |
| `update.1.8.sql` | Tabellen von Kepler-Web |
| `update.1.9.sql` | Unique-Keys auf `users.username` und `vouchers_history` |
| `update.1.10.sql` | Begrenzung von Login-Fehlversuchen (`users_login_attempts`) und `users.last_login` |
| `update.1.11.sql` | Entfernt die doppelten Zeilen von `recycler_rewards`, `games_player_spawns` und `rank_fuserights`, legt Keys an |

Sie sind idempotent: Alle sechs ausführen, bereits eingespielte ändern nichts (eine Passwortabfrage pro Datei). Ein mit
[`install.sh`](#installation-mit-einem-befehl) eingerichtetes Hotel wird aktualisiert, indem man es erneut ausführt: Es
erledigt alle diese Schritte.

```bash
for v in 5 7 8 9 10 11; do mariadb -u kepler -p kepler < tools/migrations/update.1.$v.sql; done
```

Mit Docker:

```bash
for v in 5 7 8 9 10 11; do docker compose exec -T mariadb sh -c 'mariadb -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' < tools/migrations/update.1.$v.sql; done
```

`update.1.9.sql` bricht mit `Duplicate entry` ab, wenn das Hotel bereits doppelte Benutzernamen (Groß-/Kleinschreibung
egal) oder doppelte Gutschein-Einlösungen hat. Die fehlgeschlagene Anweisung ändert nichts. Die Duplikate mit den
Abfragen am Anfang der Datei finden, überzählige Accounts umbenennen bzw. überzählige `vouchers_history`-Zeilen
löschen (eine pro Gutschein und User behalten) und die Migrationen erneut ausführen.

`update.1.11.sql` löscht nur exakte Kopien (alle Spalten gleich). Haben zwei Zeilen denselben Key, unterscheiden sich
aber (z. B. zwei verschiedene Recycler-Belohnungen mit derselben `id`), bricht sie mit `Duplicate entry` ab, bevor sie
etwas ändert; die Zeilen mit den Abfragen am Anfang der Datei finden, eine pro Key behalten und sie erneut ausführen.
Selbst angelegte Spalten zählen mit (z. B. eine eigene `AUTO_INCREMENT`-id): unterscheiden sich Kopien dort, bricht
sie ebenfalls ab; dann die Kopien von Hand löschen.

Datenbanken, die älter als die letzte Upstream-Version sind, brauchen zuerst die fehlenden Upstream-Migrationen in
dieser Reihenfolge: `update.1.16.sql`, `1.17`, `1.18`, `1.19`, `1.20`, `1.21`, `1.22`, `1.22.5`, `1.22.6`, `1.3`,
`1.32`, `1.4` (früher `1.33`), `1.5`; danach die Fork-Migrationen `1.7` bis `1.11`.

## Öffentlicher Betrieb

- **HTTPS**: Einen Reverse Proxy (nginx, Caddy, …) mit TLS vor Kepler-Web setzen und `site.path` sowie
  `static.content.path` auf die `https://`-URL stellen. Das Session-Cookie bekommt dann das Flag `Secure`.
- **Client-IPs**: Die IP des Proxys in `trusted.proxies` eintragen (`TRUSTED_PROXIES` bei Docker). Ohne diesen
  Eintrag erscheint jeder Spieler mit der IP des Proxys, was IP-Logs, IP-Banns und die Begrenzung von
  Login-Fehlversuchen aushebelt. Nur eingetragene Adressen dürfen `X-Real-IP` / `X-Forwarded-For` setzen.
  Kepler-Web vergleicht die Socket-Adresse exakt, und es lassen sich nur IPv4-Adressen von Proxys eintragen. Bei
  Docker erreicht ein Proxy auf dem Host den Container meist über das Gateway des Docker-Netzwerks (zum Beispiel
  `172.18.0.1`), nicht über `127.0.0.1`. In `trusted.proxies` die Adresse eintragen, die nach einem Login über den
  Proxy tatsächlich in `users_ip_logs` auftaucht
  (`SELECT ip_address FROM users_ip_logs ORDER BY created_at DESC LIMIT 1`), oder den Proxy im selben
  Compose-Netzwerk mit fester `ipv4_address` betreiben und diese eintragen (Container-IPs ändern sich sonst, wenn
  Container neu erstellt werden). Das erst tun, wenn der Website-Port nur noch lokal veröffentlicht ist, sonst
  könnten externe Clients, die über dasselbe Gateway kommen, ihre IP fälschen.
- **Website-Port**: Läuft der Proxy auf demselben Host, die Website nur lokal veröffentlichen, zum Beispiel
  `"127.0.0.1:${BIND_PORT}:${BIND_PORT}"` in `compose.yml` oder `bind.ip=127.0.0.1` ohne Docker.
- **Spiel-Ports**: Den Game-Port (12321) und den MUS-Port (12322) in der Firewall freigeben und `loader.game.ip` /
  `loader.mus.ip` (`LOADER_GAME_IP` / `LOADER_MUS_IP`) auf den öffentlichen Hostnamen oder die IP des Spielservers
  setzen.
- **RCON**: Port 12309 niemals freigeben. Die Produktions-`compose.yml` veröffentlicht ihn nicht; `dev.compose.yml`
  schon, daher die Entwicklungsumgebung nicht auf einem öffentlichen Host verwenden.
- **Passwörter**: Keine Standard-Datenbankpasswörter verwenden. Bei Docker `MYSQL_PASSWORD` und
  `MARIADB_ROOT_PASSWORD` vor dem ersten Start setzen; um sie später zu ändern, `ALTER USER` in MariaDB ausführen und
  danach `.env` anpassen. Ohne Docker das Passwort in MariaDB sowie in `server.ini` und `webserver-config.ini` ändern.

## Entwicklung

### Bauen

| Befehl | Ergebnis |
|---|---|
| `./gradlew build` | Beide Module kompilieren |
| `./gradlew distZip` | `Kepler-Server/build/distributions/Kepler-Server.zip` und `Kepler-Web/build/distributions/Kepler-Web.zip` |
| `./gradlew fatJar` | `Kepler-Server/build/libs/Kepler-Server-all.jar` (nur Spielserver, Start mit `java -jar`) |
| `./gradlew :Kepler-Server:run` | Spielserver starten (Arbeitsverzeichnis `Kepler-Server/`) |
| `./gradlew :Kepler-Web:run` | Website starten (Arbeitsverzeichnis: Repository-Root) |

Die beiden `run`-Tasks in getrennten Terminals starten. Ein einfaches `./gradlew run` startet beide Tasks
nacheinander, die Website startet also nie, solange der Spielserver läuft. `:Kepler-Server:run` findet
`tools/snowstorm_maps` nicht (anderes Arbeitsverzeichnis); wer SnowStorm braucht, führt `./gradlew fatJar` und danach
`java -jar Kepler-Server/build/libs/Kepler-Server-all.jar` im Repository-Root aus (`server.ini` und Logs entstehen
dann im Repository-Root und werden von Git ignoriert).

### Projektstruktur

```text
Kepler-Server/   Spielserver (org.alexdev.kepler): Spiellogik, DAOs, Pakete, Netty-, MUS- und RCON-Server
Kepler-Web/      Website (org.alexdev.http.kepler): Controller, DAOs, Pebble-Templates, nutzt Kepler-Server als Bibliothek
tools/
  kepler.sql     vollständiges Datenbankschema mit Daten
  migrations/    update.<version>.sql für bestehende Datenbanken
  www-tpl/       Templates der Website
  www/           statische Dateien der Website (site.directory)
  scripts/       Startskripte und Packskript (package-release.sh) der Release-Zips
  tests/         Integrationstests
```

Konventionen und die Notizen zu jeder Funktion stehen in den Entwicklernotizen in [CLAUDE.md](CLAUDE.md).
Schemaänderungen brauchen eine neue Datei in `tools/migrations/` (für bestehende Datenbanken) und dieselbe Änderung in
`tools/kepler.sql`, und zwar direkt im `CREATE TABLE` der Tabelle und in ihren Grunddaten an der passenden Stelle, nicht
als angehängtes `ALTER TABLE` (der Test `migrations` prüft beides).

### Docker-Entwicklungsumgebung

```bash
docker compose -f dev.compose.yml watch
```

Der Befehl baut die Container neu, wenn sich Quellcode oder Build-Dateien ändern, synchronisiert Template-Änderungen
in den Container `kepler-web` und startet ihn neu. Zusätzlich läuft phpMyAdmin unter <http://localhost:8081>.
Außerdem wird RCON veröffentlicht und dasselbe Datenbank-Volume (`kepler-mariadb`) wie in `compose.yml` verwendet.

### Tests

Es gibt keine Unit-Tests. [`tools/tests`](tools/tests/README.md) enthält End-to-End-Tests, geschrieben mit der
Python-Standardbibliothek: ein Client für das v14-Protokoll, ein HTTP-Client und ein Szenario pro Funktion, jedes in
einer eigenen Datenbank `kepler_t_*`. Sie brauchen JDK 25, eine lokale MariaDB mit Admin-Zugang und Python 3.8+; der
optionale Browser-Test braucht Node.js mit Playwright.

```bash
python3 tools/tests/run_all.py                    # bauen, dann alle Szenarien ausführen
python3 tools/tests/run_all.py --no-build -j 3    # parallel, ohne neu zu bauen
python3 tools/tests/run_all.py --list             # Szenarien auflisten
```

Prüfungen, die einen echten v14-Client oder die web-gallery brauchen, stehen in
[`tools/tests/MANUELLER_TEST.md`](tools/tests/MANUELLER_TEST.md).

### Continuous Integration und Releases

- [`tests.yml`](.github/workflows/tests.yml) führt die Integrationstests gegen MariaDB 11.4 aus, bei Pushes auf
  `master`, bei Pull Requests und manuell.
- [`ci.yml`](.github/workflows/ci.yml) baut ein vollwertiges Release, von Hand gestartet (Actions → Release → Run
  workflow, oder `gh workflow run ci.yml -f tag=v1.34`). Es prüft Tag und `SERVER_VERSION`, führt die
  Integrationstests auf genau diesem Commit aus, packt die Zips mit
  [`package-release.sh`](tools/scripts/package-release.sh) und veröffentlicht sie mit Prüfsummen und Release-Notes als
  neuestes Release (Latest; nur als normales Release, wenn schon eine höhere Version draußen ist). Ein noch nicht
  vorhandener Tag wird auf dem aktuellen `master`-Commit angelegt (Workflow auf `master` starten); ein vorhandener Tag
  muss auf `master` liegen. Ein früheres Release desselben Tags wird ersetzt (Titel und Notes werden neu erzeugt).
- [`pre-release.yml`](.github/workflows/pre-release.yml) läuft, wenn ein Versions-Tag `vX.Y` oder `vX.Y.Z` gepusht
  wird, und veröffentlicht dieselben Zips ohne Tests als Pre-Release. Hat der Tag schon ein Release (von Hand oder von
  `ci.yml`), behält es Titel, Notes und Status und bekommt nur die neuen Zips. Von Hand mit einem bestehenden Tag
  gestartet (Actions → Create Pre-Release → Run workflow, oder `gh workflow run pre-release.yml -f tag=v1.33`), baut
  er die Zips dieses Tags neu.

Die Versionsnummern setzen die Upstream-Tags fort (`v1.31`, `v1.32`, ...); aktuell ist `v1.33`. Sie sind nicht die
Nummern der Dateien in `tools/migrations`. Vor einem Release `SERVER_VERSION` in
[`Kepler.java`](Kepler-Server/src/main/java/org/alexdev/kepler/Kepler.java) auf den neuen Tag setzen und auf `master`
committen, sonst brechen beide Workflows ohne Release ab. Dann:

```bash
gh workflow run ci.yml -f tag=v1.34
```

Um einen bestehenden Tag auf einen neueren Commit zu verschieben, vorher sein Release und den Tag löschen:
`gh release delete v1.34 --cleanup-tag -y`.

## Fehlerbehebung

| Problem | Ursache und Lösung |
|---|---|
| Build schlägt fehl mit `release version 25 not supported` | Gradle läuft auf einem älteren JDK; `JAVA_HOME` auf JDK 25 setzen. |
| Start schlägt fehl mit `UnsupportedClassVersionError ... class file version 69.0` | Das Startskript nutzt ein älteres Java; `JAVA_HOME` (oder `PATH`) auf JDK 25 setzen. |
| Server beendet sich direkt nach dem Start mit `Could not connect` | Falsche Datenbank-Einstellungen in `server.ini` / `webserver-config.ini`, oder MariaDB läuft nicht. |
| Client lädt, kann sich aber nicht verbinden | `loader.game.ip`/`loader.mus.ip` und die Ports müssen vom Rechner des Spielers erreichbar sein, der Server muss an eine erreichbare Adresse binden (`server.bind`, `mus.bind`) und die Firewall muss die Ports zulassen. |
| Prüfen, was der Loader verwendet | Quelltext von `/client` ansehen: `sw2` = Game, `sw4` = MUS, `sw6` = SSO-Ticket. |
| Client lädt überhaupt nicht | Die URLs `loader.dcr` und `loader.external.*` direkt im Browser öffnen. |
| Seiten sind ungestylt | Die web-gallery fehlt unter `static.content.path` (`tools/www`; Docker: der Ordner in `SITE_FILES_DIR`, `client/` nach dem Installer mit einem Befehl). |
| Captcha-Bild fehlt | Keine Schriftarten installiert; `fontconfig` und ein Schriftpaket (zum Beispiel DejaVu) installieren oder `registration.captcha` auf `false` setzen. |
| Website zeigt das Hotel als offline | Kepler-Web prüft `rcon.ip:rcon.port`; das kontrollieren oder `hotel.check.online` auf `false` setzen. |
| Änderungen an Einstellungen werden ignoriert | Siehe [Tabelle settings](#tabelle-settings) und bei Docker [Umgebungsvariablen](#umgebungsvariablen). |
| Admin-Befehle funktionieren nach dem Setzen von Rang 7 nicht | Aus- und wieder einloggen; der Rang wird beim Login geladen. |
| SnowStorm funktioniert nicht | `tools/snowstorm_maps` muss im Arbeitsverzeichnis des Spielservers liegen. |

Log-Dateien landen im Arbeitsverzeichnis des jeweiligen Prozesses:

| Prozess | Dateien | Ort bei Docker |
|---|---|---|
| Spielserver | `server.log`, `error.log` | `/kepler` im Container `kepler` |
| Website | `server.web.log`, `error.web.log` | `/kepler/web` im Container `kepler-web` |

Bei Docker zeigt `docker compose logs` die Konsolenausgabe.

## Mitwirken

Pull Requests sind auf [VIONYT/Kepler](https://github.com/VIONYT/Kepler/pulls) willkommen. Bitte vor dem Öffnen eines
Pull Requests die Integrationstests ausführen, zu jeder Schemaänderung eine Migration beilegen und Änderungen, die den
Client betreffen, nach Möglichkeit mit der [manuellen Checkliste](tools/tests/MANUELLER_TEST.md) testen.

## Lizenz

Kepler steht unter der [GNU Affero General Public License v3.0](LICENSE.txt).

## Danksagung

Kepler wurde von [Quackster](https://github.com/Quackster) ins Leben gerufen. Dank an Hoshiko, ThuGie, Ascii, Lightbulb,
Raptosaur, Romuald, Glaceon, Nillus, das Holo Team, wackfx, Meth0d, office.boy, Leon Hartley und Alito.
