# Kepler

**English** | [Deutsch](README.de.md)

[![Tests](https://github.com/VIONYT/Kepler/actions/workflows/tests.yml/badge.svg)](https://github.com/VIONYT/Kepler/actions/workflows/tests.yml)
[![License: AGPL v3](https://img.shields.io/badge/License-AGPL_v3-blue.svg)](LICENSE.txt)

Kepler is a Habbo Hotel server emulator for the **v14 client** (2007). It is written in Java on top of Netty and
MariaDB and ships with **Kepler-Web**, a website (CMS) modelled on the one from Quackster's Havana emulator, that shares
the hotel database: news, registration, Habbo Homes, groups and forums, minimail, credits, Habbo Club and a staff
administration panel ("housekeeping").

This repository is a maintained fork of [Quackster/Kepler](https://github.com/Quackster/Kepler), which is discontinued.
The fork runs on JDK 25, Gradle 9, Netty 4.2, HikariCP 7 and MariaDB Connector/J 4, adds the Kepler-Web module and
ports many features from the upstream `develop` branch.

## Table of contents

- [Features](#features)
- [Screenshots](#screenshots)
- [Requirements](#requirements)
- [One-click installation](#one-click-installation)
- [Quick start with Docker](#quick-start-with-docker)
- [Manual installation](#manual-installation)
- [Configuration reference](#configuration-reference)
- [Administration](#administration)
- [Upgrading an existing installation](#upgrading-an-existing-installation)
- [Deploying publicly](#deploying-publicly)
- [Development](#development)
- [Troubleshooting](#troubleshooting)
- [Contributing](#contributing)
- [License](#license)
- [Credits](#credits)

## Features

### Game server

- **Login and registration** in the client (SSO ticket from the website or username/password), with login throttling.
- **Navigator**: public and private rooms, search, own rooms, favourites, recommended rooms; room creation, settings,
  rights, doorbell, kicking and rating.
- **Public rooms with their original logic**: Habbo Lido and Diving Deck (diving), Rooftop Rumble (Wobble Squabble),
  Infobus with polls, Space Café, Sun Terrace and walkways between public rooms.
- **Furni**: catalogue, presents, teleporters, dice, wheel of fortune, rollers, room dimmer, post-its, drinks,
  credit furni exchange, automatic rare cycler, furni recycler, collectables, trading.
- **Camera** (photos) over the MUS server.
- **Pets** (dog, cat, croc), **bots**, **sound machine and jukebox**.
- **Games**: BattleBall and SnowStorm (lobbies, game history), game halls with Chess, Poker, Tic Tac Toe and
  Battleships.
- **Social**: messenger console (friends, requests, messages, follow, invite), ignore list, room events, Habbo Club
  with monthly gifts, purse with credit log and vouchers, credits scheduler.
- **Community features**: tutorial and Welcoming Party guide program, achievements (awarded as badges), badges and
  room entry badges, group badges in rooms, user tags, word filter, room ads, account alerts, player statistics,
  transaction log.
- **Moderation**: Call for Help, moderator actions (alert, kick, ban, room alert/kick), chat log, audit log.
- **Chat commands** and an **RCON** interface for remote control (used by the website).

### Website (Kepler-Web)

- Front page, login, registration with image captcha, `/me`, and `/client` (v14 Shockwave loader with SSO login).
- News articles with archive and categories.
- Habbo Homes with stickers, notes, widgets, guestbook and ratings, plus a web store for stickers and backgrounds.
- Groups: purchase, group pages, members, badge editor and forums (threads, replies, moderation).
- Minimail, community page (recommended and top rated rooms, hot groups, recent topics, random Habbos, tag cloud),
  tag search.
- Account settings (privacy, word filter, trading, email, password, friends), credits with voucher redemption and
  transaction history, Habbo Club purchase, collectables, game highscores, FAQ.
- Housekeeping at `/allseeingeye/hk`: dashboard, news, bans, transactions, user editing, room ads, room badges and
  settings, with CSRF protection and an audit log.

Not implemented because the v14 client has no counterpart: wardrobe, messenger categories and pixels. Only the
Shockwave v14 client is supported (no Flash client). A detailed list of every ported feature and its limits is in the
German maintainer notes in [CLAUDE.md](CLAUDE.md).

## Screenshots

<details>
<summary>Show screenshots</summary>

**Hotel view**

![Hotel view](https://i.imgur.com/8eFvtdA.png)

**Automatic rare cycler**

![Automatic rare cycler](https://i.imgur.com/8RTFFqD.png)

**Camera**

![Camera](https://i.imgur.com/emseVbU.png)

**BattleBall**

![BattleBall lobby](https://i.imgur.com/a3MgkzU.png)

![BattleBall game](https://i.imgur.com/eUGmcwR.png)

**Chess**

![Chess](https://i.imgur.com/xundc8M.png)

**Tic Tac Toe**

![Tic Tac Toe](https://i.imgur.com/tTG5SVE.png)

</details>

## Requirements

| Component | Version | Needed for |
|---|---|---|
| JDK | 25 or newer | Building and running (not with Docker, the image brings it). Must be the active JDK (`java -version`, `JAVA_HOME`). |
| MariaDB | 11.4 (tested) | Always. Used by Docker and CI; older versions are not tested in CI. MySQL is not supported (MariaDB JDBC driver, MariaDB-only SQL syntax in `tools/kepler.sql`). |
| Fonts | any | The registration captcha, drawn with Java AWT (Docker image: `fontconfig`, `font-dejavu`). |
| v14 client files and web-gallery | [Quackster/Kepler-www](https://github.com/Quackster/Kepler-www/) | Playing and styled pages. Not included, see [Client files](#6-client-files-and-web-gallery). |
| Shockwave player | | Players. The v14 client is an Adobe Shockwave (Director) application; every player needs a browser or environment that can still run the Shockwave plugin. |
| Docker + Compose | current | Only the [one-click installation](#one-click-installation) (installs it if missing) and the [Docker quick start](#quick-start-with-docker). |
| Python | 3.8+ | Only the [integration tests](#tests). |

## One-click installation

`install.sh` sets up a complete hotel on a Linux server with Docker: game server, website, MariaDB, the v14 client
files and an administrator account. It targets Debian and Ubuntu; other distributions should work if Docker runs there
and they use apt, dnf, yum, zypper or pacman.
Windows is not supported: use WSL2 or the [Docker quick start](#quick-start-with-docker).

```bash
curl -fsSL https://raw.githubusercontent.com/VIONYT/Kepler/master/install.sh | sudo bash
```

The URL works once this installer is on `master`. To install another branch, take the script from that branch and
pass it on: `curl -fsSL https://raw.githubusercontent.com/VIONYT/Kepler/<branch>/install.sh | sudo bash -s -- --branch <branch>`.

Without questions, for example on a server with a domain:

```bash
curl -fsSL https://raw.githubusercontent.com/VIONYT/Kepler/master/install.sh | sudo bash -s -- --yes --host hotel.example.com
```

Inside a clone, `sudo ./install.sh` installs into that clone instead of `/opt/kepler`.

What it does:

1. Checks the system (Linux, memory, disk space, free ports) and asks for the settings; defaults are in brackets.
2. Installs missing tools (`git`, `curl`, `openssl`) and, after asking (with `--yes` without asking), Docker Engine
   with the Compose plugin through Docker's official script ([get.docker.com](https://get.docker.com)).
3. Clones the code into `/opt/kepler`, or updates an existing checkout (`git pull --ff-only`).
4. Creates `.env` from `.env.example` (`chmod 600`) with random database passwords and the URLs for the host.
5. Downloads the client files into `client/` (the website's site folder, `SITE_FILES_DIR` in `.env`) and points the
   `http://localhost/` URLs in `gamedata/external_variables.txt` and `external_texts.txt` at the website.
6. Runs `docker compose up -d --build` and waits until all three services are healthy.
7. Registers the administrator through the website, like a player, and gives it rank 7. The captcha is switched off
   for this registration and switched on again right after.
8. Prints the URLs (website, `/client`, housekeeping `/allseeingeye/hk`), the administrator login and the commands
   for logs, stop, start, update and uninstall.

| Option | Default | Meaning |
|---|---|---|
| `--yes` | | Ask nothing: installs Docker if missing and downloads the client files unless `--no-client`; takes options, defaults and generated passwords. |
| `--dir DIR` | `/opt/kepler`, or the clone the script is in | Install directory. |
| `--repo REPO`, `--branch BRANCH` | `VIONYT/Kepler`, `master` | Code to clone: GitHub `owner/name` or a git URL. |
| `--host HOST` | the machine's IPv4 address on the default route | Host name or IP that players use for the website and the game. Behind NAT, on a cloud server or for a public hotel, give the public IP or name; the installer warns about private addresses. |
| `--web-port PORT` | `8080` | Website port. |
| `--hotel-name NAME` | `Habbo` | Hotel name (`SITE_NAME`). |
| `--admin-user NAME` | `admin` | Administrator account. If it already exists, its password is kept; it is given rank 7 only if the name was set with this option or at the prompt. |
| `--admin-password PW` | generated | 6-32 characters with a letter and a number or special character, not the name. Only used when the account is created. Options are visible in the process list; prefer the prompt or the generated password. |
| `--admin-email EMAIL` | `admin@example.com` | Email of the administrator. |
| `--no-client` | | Do not download the client files; put them into `tools/www` yourself (`SITE_FILES_DIR`). |
| `--client-repo URL` | `https://github.com/Quackster/Kepler-www` | Source of the client files. |

Host, port and hotel name only apply to a new installation; later change them in `.env` (and the URLs in
`client/gamedata/external_variables.txt` and `external_texts.txt`) and run `docker compose up -d`.

> [!IMPORTANT]
> The client files (about 1.3 GB) are original Habbo client assets from the third-party repository
> [Quackster/Kepler-www](https://github.com/Quackster/Kepler-www/), not part of Kepler. The installer tells you before
> it downloads them; `--no-client` skips them. They are copyrighted by their owner (Sulake) and are not covered by
> Kepler's licence; you are responsible for having the right to use them.

**Running it again** keeps the data, `.env`, the passwords and the client files. It updates the code (if that changed
the installer, the new version continues), builds the new image (if that fails, the running hotel is not touched),
backs up the database to `backups/`, applies the migrations (see [Upgrading](#upgrading-an-existing-installation)) and
restarts the hotel. It does not ask for the administrator password again. To download the client files again, delete
`client/` first.

**Security notes**

- `install-credentials.txt` in the install directory (`chmod 600`) contains the administrator password. Change the
  password on the website (account settings) and delete the file.
- The installer does not change the firewall. Players need the website port (8080), the game port (12321) and the
  MUS port (12322) over TCP. Never open the RCON port (12309); `compose.yml` does not publish it. Docker publishes the
  ports past `ufw`, so restrict them in a cloud firewall or security group if needed.
- The installer sets up plain `http://`. For a public hotel, put an HTTPS reverse proxy in front of the website, see
  [Deploying publicly](#deploying-publicly).

## Quick start with Docker

Docker is the recommended way to run Kepler. One image contains the game server and the website; `compose.yml` starts
them together with MariaDB.

1. **Clone the repository.**

   ```bash
   git clone https://github.com/VIONYT/Kepler.git
   cd Kepler
   ```

2. **Create the environment file** and adjust it:

   ```bash
   cp .env.example .env
   ```

   Set `MYSQL_PASSWORD` and `MARIADB_ROOT_PASSWORD` before the first start; MariaDB only reads them when it creates the
   database volume. Keep `MYSQL_HOSTNAME=mariadb` (the name of the database service) and `MYSQL_PORT=3306`. See
   [Environment variables](#environment-variables) for the rest.

3. **Add the client files and web-gallery.** Copy the folders `dcr/`, `gamedata/`, `web-gallery/`, `c_images/` and
   `public/` from [Quackster/Kepler-www](https://github.com/Quackster/Kepler-www/) into `tools/www` of the repository
   (mounted read-only into `kepler-web`). The `LOADER_*` defaults in `.env` already point at these paths
   (`http://localhost:8080/dcr/...`, `http://localhost:8080/gamedata/...`). Without the web-gallery the pages work but
   are unstyled. Another folder can be used with `SITE_FILES_DIR` in `.env`. `gamedata/external_variables.txt` points
   the furniture downloads, images and figure data at `http://localhost/` (port 80), `external_texts.txt` has one such
   URL as well; replace that with your `STATIC_CONTENT_PATH`.

4. **Build and start.**

   ```bash
   docker compose up -d --build
   ```

   This starts three services: `mariadb`, `kepler` (game server) and `kepler-web` (website). On the first
   start MariaDB imports `tools/kepler.sql` into an empty volume. The ports `SERVER_PORT` (12321), `MUS_PORT` (12322)
   and `BIND_PORT` (8080) are published; RCON and MariaDB stay inside the Docker network.

5. **Open the website** at <http://localhost:8080> and register an account at `/register`.

6. **Make yourself an administrator** (replace `YourName`). The game server reads the rank at login, so reconnect if
   you are already in the hotel:

   ```bash
   echo "UPDATE users SET rank = 7 WHERE username = 'YourName';" | docker compose exec -T mariadb sh -c 'mariadb -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"'
   ```

7. **Enter the hotel** via `/client` (needs Shockwave, see [Requirements](#requirements)).

Useful commands:

```bash
docker compose logs -f kepler kepler-web   # follow the logs
git pull && docker compose up -d --build   # update; apply migrations first, see Upgrading
docker compose down                        # stop
docker compose down -v                     # stop and delete the database
```

Only the database is persistent (volume `kepler-mariadb`). Configuration, logs and website sessions inside the
containers are lost on every rebuild, so users have to log in again. Deleting the volume wipes all hotel data; the
next start imports `tools/kepler.sql` again. Database migrations are **not** applied automatically, see
[Upgrading](#upgrading-an-existing-installation).

> [!NOTE]
> Website settings set in `.env` (`SITE_PATH`, `LOADER_*`, ...) are written into the `settings` table every time
> `kepler-web` starts, so changing them in the housekeeping only lasts until the next restart. Change them in `.env`
> instead (see [Environment variables](#environment-variables)).

> [!NOTE]
> The image does not contain `tools/snowstorm_maps`. SnowStorm is disabled by default
> (`snowstorm.create.game.enabled = false`); before enabling it, mount the maps into the game server, for example with
> a `compose.override.yml`:
>
> ```yaml
> services:
>   kepler:
>     volumes:
>       - ./tools/snowstorm_maps:/kepler/tools/snowstorm_maps:ro
> ```

## Manual installation

The steps below are for Linux. On Windows use Docker or WSL (`gradlew.bat` is not in the repository); the built zips
also contain `.bat` start scripts.

### 1. Install the prerequisites and clone the repository

Install JDK 25, MariaDB and git, for example `openjdk-25-jdk` and `mariadb-server` on Debian/Ubuntu if your release
ships them, or [Eclipse Temurin](https://adoptium.net/) and the [MariaDB packages](https://mariadb.org/download/).

`java -version` must report 25, and if `JAVA_HOME` is set it must point to JDK 25 (`./gradlew` and the start scripts
prefer it over `PATH`). Check with `echo $JAVA_HOME` and `./gradlew --version` (Daemon JVM). If another JDK is the
default, set `JAVA_HOME` to the JDK 25 directory and put its `bin` first in `PATH`.

```bash
git clone https://github.com/VIONYT/Kepler.git
cd Kepler
```

All following commands start in this `Kepler` directory unless a step says otherwise.

### 2. Create the database

Kepler's defaults are database `kepler`, user `kepler`, password `verysecret` on `127.0.0.1:3306`. Replace the
placeholder `verysecret` with your own password and use it in steps 4 and 5.

```bash
sudo mariadb -e "CREATE DATABASE IF NOT EXISTS kepler;
CREATE USER IF NOT EXISTS 'kepler'@'localhost' IDENTIFIED BY 'verysecret';
GRANT ALL PRIVILEGES ON kepler.* TO 'kepler'@'localhost';"
```

Import the schema and data:

```bash
mariadb -u kepler -p kepler < tools/kepler.sql
```

`tools/kepler.sql` contains the complete current schema and seed data: every schema change is part of its table
definitions. A new installation imports only this file; the files in `tools/migrations` are only for upgrading existing
databases, and `update.1.34.sql` is not used at all. It creates no accounts.

### 3. Build the server and the website

**Build from source (recommended).** The first build downloads dependencies from Maven Central and jitpack.io.

```bash
./gradlew distZip
mkdir -p ../hotel
unzip -q Kepler-Server/build/distributions/Kepler-Server.zip -d ../hotel
unzip -q Kepler-Web/build/distributions/Kepler-Web.zip -d ../hotel
mkdir -p ../hotel/Kepler-Server/tools
cp -r tools/snowstorm_maps ../hotel/Kepler-Server/tools/
```

This gives you `../hotel/Kepler-Server` (start script `bin/Kepler-Server`, libraries in `lib/`) and
`../hotel/Kepler-Web` (`bin/Kepler-Web`, `lib/`, templates in `tools/www-tpl`, static files in `tools/www`). The server
reads the SnowStorm maps from `tools/snowstorm_maps` relative to its working directory, hence the copy.

**Release zips.** Instead of building, you can download the ready-built zips from the
[releases page](https://github.com/VIONYT/Kepler/releases) (see [CI](#continuous-integration-and-releases)):
`Kepler-<tag>.zip` (folder `Kepler-Server` with `run.sh`/`run.bat`, `tools/kepler.sql`, `tools/migrations` and
`tools/snowstorm_maps`), `Kepler-Web-<tag>.zip` (folder `Kepler-Web` with `run-web.sh`/`run-web.bat`) and
`SHA256SUMS.txt`. In the folder with the downloads:

```bash
sha256sum -c SHA256SUMS.txt
mkdir -p ../hotel
unzip -q Kepler-v1.33.zip -d ../hotel
unzip -q Kepler-Web-v1.33.zip -d ../hotel
```

The folders `../hotel/Kepler-Server` and `../hotel/Kepler-Web` then work as in the following steps, but start with
`sh run.sh` and `sh run-web.sh` (Windows: `run.bat` and `run-web.bat`) instead of `bin/Kepler-Server` and
`bin/Kepler-Web`. The 2022 development build `latest` there is the old code without Kepler-Web; do not use it.

### 4. Configure and start the game server

Start the server from its folder. Configuration files and logs are created in the **current working directory**.

```bash
cd ../hotel/Kepler-Server
bin/Kepler-Server
```

On Windows: `bin\Kepler-Server.bat`.

The first start writes `server.ini` and `log4j.properties`. If the database login fails, the server logs
`Could not connect` and exits; edit `server.ini` (see [server.ini](#serverini)) and start it again. Alternatively,
pass any key as an [environment variable](#environment-variables), for example
`MYSQL_PASSWORD=secret bin/Kepler-Server`.

A successful start logs these three lines (in any order):

```text
Multi User Server (MUS) is listening on 127.0.0.1:12322
RCON (remote connection) is listening on 127.0.0.1:12309
Game server is listening on 127.0.0.1:12321
```

All services bind to `127.0.0.1` by default. For players on other machines set `server.bind` and `mus.bind` to
`0.0.0.0` (or a specific address); keep `rcon.bind` on `127.0.0.1` (see [Deploying publicly](#deploying-publicly)).

### 5. Start the website

In a second terminal, from the `Kepler` directory:

```bash
cd ../hotel/Kepler-Web
bin/Kepler-Web
```

On Windows: `bin\Kepler-Web.bat`.

Run it from inside the `Kepler-Web` folder: templates (`tools/www-tpl`), static files (`tools/www`), session files
(`tmp/`) and the configuration are resolved relative to the working directory. The first start writes
`webserver-config.ini` and `log4j.web.properties`; the database defaults are the same as the server's. If the
database login fails (`Could not connect`), set the same `[Database]` values in `webserver-config.ini` as in
`server.ini` (or pass `MYSQL_PASSWORD=... bin/Kepler-Web`) and start again. The log ends with
`Web server is listening on 127.0.0.1:8080`.

Start order: MariaDB, then the game server, then the website. Both processes insert missing default rows into the
`settings` table. Stop either process with Ctrl+C (SIGINT) or SIGTERM; the game server logs `Shutting down server!`.

### 6. Client files and web-gallery

These files are not part of the repository and are supplied by the operator. The simplest source is
[Quackster/Kepler-www](https://github.com/Quackster/Kepler-www/): its folders `dcr/`, `gamedata/`, `web-gallery/`,
`c_images/` and `public/` can be copied straight into the website's static folder (`../hotel/Kepler-Web/tools/www`
for a manual install; for Docker the folder in `SITE_FILES_DIR`, by default `tools/www` in the repository and
`client/` after the one-click installer) and match the default loader URLs.

- **v14 client**: `habbo.dcr` and the other DCR files, `external_variables.txt` and `external_texts.txt`. Serve them
  from the website's static folder (for example `tools/www/dcr/14.1_b8/` and `tools/www/gamedata/`) or from any other
  web server, and point the `loader.*` settings at them (step 7).
- **web-gallery** (CSS, JavaScript and images of the CMS): put it into `tools/www` so that
  `<static.content.path>/web-gallery/...` serves it. Without it the pages work but are unstyled. The housekeeping CSS
  goes to `tools/www/public/hk/css/`, news images to `tools/www/c_images/`.

### 7. Configure the site

Site and loader settings live in the `settings` table (full list in [Settings table](#settings-table)). Set them with
SQL, in the housekeeping (settings page, rank 7) or as environment variables when starting Kepler-Web
(`SITE_PATH=https://hotel.example.com bin/Kepler-Web`).

The defaults suit a local setup except the client URLs, which point to port 80. If you serve the client from
`tools/www` (step 6), run these statements in `mariadb -u kepler -p kepler`:

```sql
UPDATE settings SET value = 'http://localhost:8080/dcr/14.1_b8/habbo.dcr' WHERE setting = 'loader.dcr';
UPDATE settings SET value = 'http://localhost:8080/gamedata/external_variables.txt' WHERE setting = 'loader.external.variables';
UPDATE settings SET value = 'http://localhost:8080/gamedata/external_texts.txt' WHERE setting = 'loader.external.texts';
```

If you changed `bind.port` or the game/MUS ports, adjust these URLs, `loader.game.port`/`loader.mus.port` and
`site.path`/`static.content.path` accordingly. For a public hotel, `site.path`, `static.content.path` and
`loader.game.ip`/`loader.mus.ip` must change as well (see [Deploying publicly](#deploying-publicly)).
`loader.game.ip`/`loader.mus.ip` and their ports are the addresses the **player's browser** connects to, not the bind
addresses. The website applies changes within 30 seconds.

### 8. Create an administrator account and connect

1. Register at `/register` (or in the client).
2. Promote the account in the same database client as in step 7 and log in again (rank and rights are loaded at login):

   ```sql
   UPDATE users SET rank = 7 WHERE username = 'YourName';
   ```

3. Open `/client`. The loader logs in with a fresh SSO ticket on every page load.
4. Housekeeping: `/allseeingeye/hk` (rank 6 or higher); you enter your password there a second time.

## Configuration reference

### Ports

| Service | Default | Setting | Expose publicly |
|---|---|---|---|
| Game | 12321 | `server.bind` / `server.port` in `server.ini` | yes |
| MUS (camera) | 12322 | `mus.bind` / `mus.port` in `server.ini` | yes |
| RCON | 12309 | `rcon.bind` / `rcon.port` in `server.ini`; Kepler-Web uses `rcon.ip` / `rcon.port` | **never** |
| Website | 8080 | `bind.ip` / `bind.port` in `webserver-config.ini` | via reverse proxy |

For the game, MUS and RCON servers, an empty bind address or port `0` disables that listener (an error is logged).

### server.ini

Created in the game server's working directory on first start.

| Section | Key | Default |
|---|---|---|
| `[Server]` | `server.bind`, `server.port` | `127.0.0.1`, `12321` |
| `[Rcon]` | `rcon.bind`, `rcon.port` | `127.0.0.1`, `12309` |
| `[Mus]` | `mus.bind`, `mus.port` | `127.0.0.1`, `12322` |
| `[Database]` | `mysql.hostname`, `mysql.port` | `127.0.0.1`, `3306` |
| `[Database]` | `mysql.user`, `mysql.password`, `mysql.database` | `kepler`, `verysecret`, `kepler` |
| `[Logging]` | `log.received.packets`, `log.sent.packets` | `false` (set `true` to log every packet with its header ID) |
| `[Console]` | `debug` | `false` (currently unused) |

### webserver-config.ini

Created in Kepler-Web's working directory on first start.

| Section | Key | Default |
|---|---|---|
| `[Site]` | `site.directory` | `tools/www` (static files, web-gallery) |
| `[Global]` | `bind.ip`, `bind.port` | `127.0.0.1`, `8080` |
| `[Global]` | `trusted.proxies` | empty (comma-separated IPs of reverse proxies, exact match) |
| `[Rcon]` | `rcon.ip`, `rcon.port` | `127.0.0.1`, `12309` (the game server's RCON) |
| `[Database]` | `mysql.*` | same as `server.ini` |
| `[Template]` | `template.directory`, `template.name`, `page.encoding` | `tools/www-tpl`, `default-en`, `utf-8` |

### Environment variables

Every key in `server.ini` and `webserver-config.ini` can be overridden by an environment variable: replace `.` with
`_` and use upper case (`mysql.hostname` -> `MYSQL_HOSTNAME`). A set, non-empty variable wins over the file. Boolean
keys (`log.received.packets`, `log.sent.packets`) can only be set in `server.ini`; `LOG_RECEIVED_PACKETS`,
`LOG_SENT_PACKETS` and `DEBUG` in `.env.example` have no effect.

Kepler-Web also writes every key of the [website settings](#settings-table) table from the environment at every start,
named by the same rule (`site.path` -> `SITE_PATH`, `loader.dcr` -> `LOADER_DCR`). Game server settings cannot be set
this way.

### Settings table

Gameplay and site settings are stored in the database table `settings`. `tools/kepler.sql` ships it empty; the game
server and the website insert every missing key with its default on startup. Change values with SQL, `:setconfig`,
or the housekeeping settings page. The website picks up changes within 30 seconds, the game server after
`:reload settings` or the RCON command `reload_settings` (saving in the housekeeping reloads both the website and the
game server). A few values, such as
`rare.cycle.pages`, are only read at startup.

Website settings:

| Key | Default | Purpose |
|---|---|---|
| `site.name` | `Habbo` | Hotel name |
| `site.path` | `http://localhost:8080` | Public URL of the website (`https://` makes the session cookie `Secure`) |
| `static.content.path` | `http://localhost:8080` | Base URL of the web-gallery and other static files |
| `loader.game.ip`, `loader.game.port` | `127.0.0.1`, `12321` | Game server address used by the client |
| `loader.mus.ip`, `loader.mus.port` | `127.0.0.1`, `12322` | MUS (camera) address used by the client |
| `loader.dcr` | `http://localhost/dcr/14.1_b8/habbo.dcr` | URL of the v14 client |
| `loader.external.variables`, `loader.external.texts` | `http://localhost/gamedata/...` | URLs of `external_variables.txt` / `external_texts.txt` |
| `hotel.check.online` | `true` | Show the hotel status by probing the RCON port (`false` = always online) |
| `maintenance` | `false` | Redirect every page except the housekeeping to `/maintenance` |
| `registration.disabled` | `false` | Disable the website registration form |
| `registration.captcha` | `true` | Captcha for registration and forum posts |
| `registration.figure.male`, `registration.figure.female` | v14 figures | Look of new accounts |
| `group.purchase.cost` | `20` | Price of a group in credits |
| `discussions.per.page`, `discussions.replies.per.page` | `10` | Forum page sizes |
| `housekeeping.min.rank` | `6` | Minimum rank for the housekeeping |

Selected game server settings:

| Key | Default | Purpose |
|---|---|---|
| `max.connections.per.ip` | `2` | Concurrent game connections per IP |
| `welcome.message.enabled` | `false` | Show `welcome.message.content` after login |
| `credits.scheduler.enabled` | `true` | Hand out `credits.scheduler.amount` (20) credits every `credits.scheduler.interval` (15) minutes to active players |
| `battleball.create.game.enabled` | `true` | Allow creating BattleBall games |
| `snowstorm.create.game.enabled` | `false` | Allow creating SnowStorm games (needs `tools/snowstorm_maps`) |
| `tutorial.enabled` | `true` | Award `ACH_Graduate` when a user finishes the tutorial (does not turn the v14 tutorial off) |
| `guides.group.id` | `0` | Group whose members act as guides (`0` = off) |
| `wordfilter.enabled` | `true` | Word filter (replacement `wordfilter.word.replacement`, default `bobba`) |
| `vouchers.enabled` | `true` | Show the voucher field in the in-game purse (client flag only; redemption on the website is unaffected) |
| `room.bots.enabled` | `true` | Bots in rooms |
| `reset.sso.after.login` | `true` | Invalidate an SSO ticket once it was used |

## Administration

### Ranks

| Rank | Name |
|---|---|
| 1 | Normal (default) |
| 2 | Community Manager |
| 3 | Guide |
| 4 | Hobba |
| 5 | Super Hobba |
| 6 | Moderator |
| 7 | Administrator |

Rights are defined in code (`Fuseright`); the `rank_fuserights` table in the database is not used. Rank changes take
effect at the next login.

### Chat commands

| For | Commands |
|---|---|
| Everyone | `:help`, `:about`, `:givedrink`, `:sit`, `:uptime`, `:poof`, `:pickall`, `:usersonline`, `:rgb`, `:afk`, `:motto`, `:chooser`, `:furni`, `:events` |
| Administrators (rank 7) | `:coords`, `:givebadge`, `:removebadge`, `:packet`, `:reload`, `:shutdown`, `:setprice`, `:setconfig`, `:hotelalert`, `:ufos`, `:talk`, `:infobus`, `:givecredits` |

`:pickall` and `:rgb` only work in your own room (administrators: any room); `:chooser` and `:furni` need Habbo Club.
`:help` lists the commands available to you.

### RCON

The website controls the game server through RCON (default `127.0.0.1:12309`). RCON has **no authentication**, so it
must never be reachable from untrusted networks. Commands: `hotel_alert`, `refresh_looks`, `refresh_hand`,
`refresh_club`, `refresh_credits`, `refresh_settings`, `reload_settings`, `refreshroombadges`, `refreshgroupperms`,
`refreshgroup`, `groupdeleted`, `refreshads`, `disconnect_user`, `remove_friend`, `friend_request`.
[`tools/rcon.php`](tools/rcon.php) is a PHP example client.

## Upgrading an existing installation

1. **Back up the database**: `mariadb-dump -u kepler -p kepler > kepler-backup.sql`.
2. **Stop the hotel**: `docker compose stop kepler kepler-web`, or stop both processes.
3. **Update the code**: `git pull`.
4. **Apply the migrations** your database is missing from [`tools/migrations`](tools/migrations) (Docker: the
   `mariadb` service must be running).
5. **Rebuild and start**: `./gradlew distZip` and unpack as in [step 3](#3-build-the-server-and-the-website), or
   `docker compose up -d --build`.

The file numbers do not reflect the order, and `update.1.34.sql` does not match the schema in `tools/kepler.sql`; do
not apply it. A database created from `tools/kepler.sql` of the last upstream version needs `update.1.5.sql` (upstream
never added it to its `tools/kepler.sql`) and the fork migrations:

| Migration | Content |
|---|---|
| `update.1.5.sql` | Pet food, water bowls and toys (upstream) |
| `update.1.7.sql` | Tables and columns of the ported server features |
| `update.1.8.sql` | Kepler-Web tables |
| `update.1.9.sql` | Unique keys on `users.username` and `vouchers_history` |
| `update.1.10.sql` | Login throttling (`users_login_attempts`) and `users.last_login` |
| `update.1.11.sql` | Removes the doubled rows of `recycler_rewards`, `games_player_spawns` and `rank_fuserights`, adds keys |

They are idempotent: run all six, already applied ones change nothing (one password prompt per file). A hotel set up
with [`install.sh`](#one-click-installation) is updated by running it again: it does all of these steps.

```bash
for v in 5 7 8 9 10 11; do mariadb -u kepler -p kepler < tools/migrations/update.1.$v.sql; done
```

With Docker:

```bash
for v in 5 7 8 9 10 11; do docker compose exec -T mariadb sh -c 'mariadb -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' < tools/migrations/update.1.$v.sql; done
```

`update.1.9.sql` aborts with `Duplicate entry` if the hotel already has duplicate usernames (case-insensitive) or
duplicate voucher redemptions. The failed statement changes nothing. Find the duplicates with the queries at the top
of the file, rename the extra accounts or delete the extra `vouchers_history` rows (keep one per voucher and user),
then run the migrations again.

`update.1.11.sql` deletes only exact copies (all columns equal). It aborts with `Duplicate entry` before changing
anything if two rows share a key but differ (e.g. two different recycler rewards with the same `id`); find them with
the queries at the top of the file, keep one row per key and run it again. Columns you added to these tables yourself
count too (e.g. your own `AUTO_INCREMENT` id): if copies differ there, it aborts as well; then delete the copies by hand.

Databases older than the last upstream version first need the upstream migrations they are missing, in this order:
`update.1.16.sql`, `1.17`, `1.18`, `1.19`, `1.20`, `1.21`, `1.22`, `1.22.5`, `1.22.6`, `1.3`, `1.32`, `1.4` (formerly
`1.33`), `1.5`; then the fork migrations `1.7` to `1.11`.

## Deploying publicly

- **HTTPS**: put a reverse proxy (nginx, Caddy, ...) with TLS in front of Kepler-Web and set `site.path` and
  `static.content.path` to the `https://` URL. The session cookie then gets the `Secure` flag.
- **Client IPs**: list the proxy's IP in `trusted.proxies` (`TRUSTED_PROXIES` in Docker). Only those peers may set
  `X-Real-IP` / `X-Forwarded-For`; otherwise every player appears with the proxy's IP, which breaks IP logs, IP bans
  and the login throttling. Kepler-Web compares the socket address exactly, and only IPv4 proxy addresses can be
  listed. With Docker, a proxy on the host usually reaches the container from the Docker network gateway (for example
  `172.18.0.1`), not from `127.0.0.1`: trust the address that actually shows up in `users_ip_logs` after a login
  through the proxy (`SELECT ip_address FROM users_ip_logs ORDER BY created_at DESC LIMIT 1`), or run the proxy in the
  same compose network with a fixed `ipv4_address` and trust that (container IPs otherwise change when containers are
  recreated). Do this only once the website port is no longer published publicly, otherwise outside clients reaching
  it through the same gateway could fake their IP.
- **Website port**: if the proxy runs on the same host, publish the website only locally, for example
  `"127.0.0.1:${BIND_PORT}:${BIND_PORT}"` in `compose.yml`, or `bind.ip=127.0.0.1` without Docker.
- **Game ports**: open the game port (12321) and the MUS port (12322) in the firewall and set `loader.game.ip` /
  `loader.mus.ip` (`LOADER_GAME_IP` / `LOADER_MUS_IP`) to the public host name or IP of the game server.
- **RCON**: never expose port 12309. The production `compose.yml` does not publish it; `dev.compose.yml` does, so do
  not use the development setup on a public host.
- **Passwords**: use non-default database passwords. With Docker, set `MYSQL_PASSWORD` and `MARIADB_ROOT_PASSWORD`
  before the first start; to change them later, run `ALTER USER` in MariaDB and then update `.env`. Without Docker,
  change the password in MariaDB and in both `server.ini` and `webserver-config.ini`.

## Development

### Building

| Command | Result |
|---|---|
| `./gradlew build` | Compile both modules |
| `./gradlew distZip` | `Kepler-Server/build/distributions/Kepler-Server.zip` and `Kepler-Web/build/distributions/Kepler-Web.zip` |
| `./gradlew fatJar` | `Kepler-Server/build/libs/Kepler-Server-all.jar` (game server only, run with `java -jar`) |
| `./gradlew :Kepler-Server:run` | Run the game server (working directory `Kepler-Server/`) |
| `./gradlew :Kepler-Web:run` | Run the website (working directory: repository root) |

Run the two `run` tasks in separate terminals. A plain `./gradlew run` starts both tasks one after the other, so the
website never starts while the game server is running. `:Kepler-Server:run` does not find `tools/snowstorm_maps`
(different working directory); if you need SnowStorm, run `./gradlew fatJar` and then
`java -jar Kepler-Server/build/libs/Kepler-Server-all.jar` from the repository root (it then uses its own `server.ini`
and logs in the root, which git ignores).

### Project layout

```text
Kepler-Server/   game server (org.alexdev.kepler): game logic, DAOs, packets, Netty, MUS and RCON servers
Kepler-Web/      website (org.alexdev.http.kepler): controllers, DAOs, Pebble templates, uses Kepler-Server as a library
tools/
  kepler.sql     complete database schema and data
  migrations/    update.<version>.sql for existing databases
  www-tpl/       website templates
  www/           static website files (site.directory)
  scripts/       start scripts and packing script (package-release.sh) of the release zips
  tests/         integration tests
```

Conventions and the per-feature notes are in the German maintainer notes in [CLAUDE.md](CLAUDE.md). Schema changes
need a new file in `tools/migrations/` (for existing databases) and the same change in `tools/kepler.sql`, written into
the table's `CREATE TABLE` and seed data at its place, not appended as `ALTER TABLE` (the `migrations` test checks
both).

### Docker development setup

```bash
docker compose -f dev.compose.yml watch
```

Rebuilds the containers when sources or build files change, syncs template changes into `kepler-web` and restarts it,
and adds phpMyAdmin on <http://localhost:8081>. It also publishes RCON and uses the same database volume
(`kepler-mariadb`) as `compose.yml`.

### Tests

There are no unit tests. [`tools/tests`](tools/tests/README.md) (German) contains end-to-end tests written with the Python
standard library: a v14 protocol client, an HTTP client, and one scenario per feature, each in its own database
`kepler_t_*`. They need JDK 25, a local MariaDB with admin access and Python 3.8+; the optional browser test needs
Node.js with Playwright.

```bash
python3 tools/tests/run_all.py                    # build, then run all scenarios
python3 tools/tests/run_all.py --no-build -j 3    # parallel, without rebuilding
python3 tools/tests/run_all.py --list             # list scenarios
```

Checks that need a real v14 client or the web-gallery are listed in
[`tools/tests/MANUELLER_TEST.md`](tools/tests/MANUELLER_TEST.md) (German).

### Continuous integration and releases

- [`tests.yml`](.github/workflows/tests.yml) runs the integration tests against MariaDB 11.4 on pushes to `master`,
  pull requests and manual dispatch.
- [`ci.yml`](.github/workflows/ci.yml) builds a full release, started by hand (Actions → Release → Run workflow, or
  `gh workflow run ci.yml -f tag=v1.34`). It checks the tag and `SERVER_VERSION`, runs the integration tests on
  exactly that commit, packs the zips with [`package-release.sh`](tools/scripts/package-release.sh) and publishes them
  with checksums and release notes as the latest release (as an ordinary release if a higher version is already out).
  A tag that does not exist yet is created on the current `master` commit (run the workflow on `master`); an existing
  tag must be on `master`. An earlier release of the same tag is replaced (title and notes are generated again).
- [`pre-release.yml`](.github/workflows/pre-release.yml) runs when a version tag `vX.Y` or `vX.Y.Z` is pushed and
  publishes the same zips without tests as a pre-release. If the tag already has a release (made by hand or by
  `ci.yml`), it keeps its title, notes and status and only gets the new zips. Run by hand with an existing tag
  (Actions → Create Pre-Release → Run workflow, or `gh workflow run pre-release.yml -f tag=v1.33`), it builds that
  tag's zips again.

Version numbers continue the upstream tags (`v1.31`, `v1.32`, ...); the current version is `v1.33`. They are not the
numbers of the files in `tools/migrations`. Before a release, set `SERVER_VERSION` in
[`Kepler.java`](Kepler-Server/src/main/java/org/alexdev/kepler/Kepler.java) to the new tag and commit it to `master`;
both workflows stop without a release otherwise. Then:

```bash
gh workflow run ci.yml -f tag=v1.34
```

To move an existing tag to a newer commit, delete its release and the tag first:
`gh release delete v1.34 --cleanup-tag -y`.

## Troubleshooting

| Problem | Cause and fix |
|---|---|
| Build fails with `release version 25 not supported` | Gradle runs on an older JDK; set `JAVA_HOME` to JDK 25. |
| Start fails with `UnsupportedClassVersionError ... class file version 69.0` | The start script uses an older Java; set `JAVA_HOME` (or `PATH`) to JDK 25. |
| Server exits right after start with `Could not connect` | Wrong database settings in `server.ini` / `webserver-config.ini`, or MariaDB is not running. |
| Client loads but cannot connect | `loader.game.ip`/`loader.mus.ip` and ports must be reachable from the player's machine, the server must bind to a reachable address (`server.bind`, `mus.bind`) and the firewall must allow the ports. |
| Check what the loader uses | View the source of `/client`: `sw2` = game, `sw4` = MUS, `sw6` = SSO ticket. |
| Client does not load at all | Open the `loader.dcr` and `loader.external.*` URLs directly in the browser. |
| Pages are unstyled | The web-gallery is missing under `static.content.path` (`tools/www`; Docker: the folder in `SITE_FILES_DIR`, `client/` after the one-click installer). |
| Captcha image missing | No fonts installed; install `fontconfig` and a font package (for example DejaVu), or set `registration.captcha` to `false`. |
| Website shows the hotel as offline | Kepler-Web probes `rcon.ip:rcon.port`; check it, or set `hotel.check.online` to `false`. |
| Setting changes are ignored | See [Settings table](#settings-table) and, for Docker, [Environment variables](#environment-variables). |
| Admin commands do not work after setting rank 7 | Log out and in again; rank is loaded at login. |
| SnowStorm does not work | `tools/snowstorm_maps` must exist in the game server's working directory. |

Log files are written to each process's working directory:

| Process | Files | Docker location |
|---|---|---|
| Game server | `server.log`, `error.log` | `/kepler` in the `kepler` container |
| Website | `server.web.log`, `error.web.log` | `/kepler/web` in the `kepler-web` container |

In Docker, `docker compose logs` shows the console output.

## Contributing

Pull requests are welcome on [VIONYT/Kepler](https://github.com/VIONYT/Kepler/pulls). Please run the
integration tests before opening a pull request, include a migration for every schema change, and test changes that
affect the client with the [manual checklist](tools/tests/MANUELLER_TEST.md) (German) where possible.

## License

Kepler is licensed under the [GNU Affero General Public License v3.0](LICENSE.txt).

## Credits

Kepler was created by [Quackster](https://github.com/Quackster). Thanks to Hoshiko, ThuGie, Ascii, Lightbulb,
Raptosaur, Romuald, Glaceon, Nillus, the Holo Team, wackfx, Meth0d, office.boy, Leon Hartley and Alito.
