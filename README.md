# Kepler

Kepler is a Habbo Hotel emulator that is designed to fully emulate the v14 version from 2007 era. 
The server is written in Java and using various libraries, such as Netty, an asynchronous networking library, Log4j and the Apache commons libraries.

It is quite possibly the most complete v14 Habbo Hotel released to date, and has been in development since January 2018.

#### This project is _discontinued_ and is no longer in active development. Pull requests are always welcome however.

# Screenshots

(Hotel view)

![https://i.imgur.com/8eFvtdA.png](https://i.imgur.com/8eFvtdA.png)

(Automatic rare cycler)

![https://i.imgur.com/8RTFFqD.png](https://i.imgur.com/8RTFFqD.png)

(Camera)

![https://i.imgur.com/emseVbU.png](https://i.imgur.com/emseVbU.png)

(BattleBall)

![https://i.imgur.com/a3MgkzU.png](https://i.imgur.com/a3MgkzU.png)

![https://i.imgur.com/eUGmcwR.png](https://i.imgur.com/eUGmcwR.png)

(Chess)

![https://i.imgur.com/xundc8M.png](https://i.imgur.com/xundc8M.png)

(Tic Tac Toe)

![https://i.imgur.com/tTG5SVE.png](https://i.imgur.com/tTG5SVE.png)

# Download

Download the latest development build from the [releases page](https://github.com/Quackster/Kepler/releases).

### Requirements

To be honest, this server doesn't require much. I'd argue that the MariaDB server is more resource demanding than the emulator itself. 

- JDK >= 25
- MariaDB server

# Installation

Install MariaDB server, connect to the database server and import Kepler.sql (located in /tools/Kepler.sql).

Download the latest development build from the [releases page](https://github.com/Quackster/Kepler/releases) and rename the files to remove the short build hash version, for convenience. 

Install any JDK version that is equal or above >= 25 to run the jar files.

Open run.sh (Linux) or run.bat (Windows) to start Kepler.

❗ Once registered as an admin, make yourself admin by setting your ``rank`` to 7 in the ``users`` table.

As for the client, you can find version 14 DCRs: https://github.com/Quackster/Kepler-www/

Setup the loader files on a web server, and once Kepler is started, ensure the loader is connecting to the correct IP and ports for both the standard connection and MUS connection. The MUS connection is used for the camera.

# Kepler-Web (CMS)

Kepler-Web is a Havana-style website for the hotel (news, registration, homes and guestbooks, minimail, groups and
forums, sticker store, credits/club, housekeeping under `/allseeingeye/hk`). It uses the same database as the server.

Run `./gradlew :Kepler-Web:distZip` (or download `Kepler-Web-<version>.zip` from the releases page), unzip it and start
`run-web.sh` (Linux) or `run-web.bat` (Windows) from that folder. With the Gradle zip, use `bin/Kepler-Web` instead. The
first start writes `webserver-config.ini` (bind address/port, default `127.0.0.1:8080`, RCON address of the game server,
MySQL, template folder `tools/www-tpl`, site folder `tools/www`). Behind a reverse proxy, list its IP in `trusted.proxies`
(comma separated), otherwise the website sees every player with the proxy's IP (registration, IP logs and IP bans use
it). Only connections from those IPs may set `X-Real-IP`/`X-Forwarded-For`.

Site settings live in the `settings` table (`site.path`, `static.content.path`, `loader.game.ip`, `loader.dcr`, ...).
Set `site.path` to the public URL of the site and the `loader.*` values to the host, ports and v14 DCR/gamedata URLs
players should connect to.

The Habbo `web-gallery` (CSS, JavaScript, images) is **not** included. Put it into the site folder (`tools/www`). The
pages work without it, but they are unstyled.

# Docker installation

Install [Docker](https://docs.docker.com/engine/install/) and [git](https://git-scm.com/downloads) (optional) on your device.

### 1. Clone repository

```shell
git clone https://github.com/Quackster/Kepler.git
```

_You can also [download](https://github.com/Quackster/Kepler/archive/refs/heads/master.zip) this repository and unzip it._

### 2. Configure variables

Copy `.env.example` file to `.env` :

```shell
cp .env.example .env
```

You can now configure all variables in `.env` file with values needed.

_Don't change `MYSQL_HOST` except if you change the name of the service `mariadb` in Docker compose file._

_You neither should change `MYSQL_PORT`._

### 3. Start Kepler

You just need to run Docker compose inside of Kepler directory :

```shell
docker compose up -d
```

This starts MariaDB, the game server (`kepler`) and the website (`kepler-web`, port `BIND_PORT`, default 8080). The
`SITE_PATH`, `STATIC_CONTENT_PATH`, `LOADER_*` values in `.env` are written into the `settings` table every time
`kepler-web` starts, so changes to them in the housekeeping are replaced on the next restart. `tools/www` is mounted
read-only as the site folder: put the web-gallery and, if you serve them from here, the v14 DCRs and gamedata there.

For a public hotel, put an HTTPS reverse proxy in front of `kepler-web` and set `SITE_PATH`/`STATIC_CONTENT_PATH` to
`https://...`: the session cookie then gets the `Secure` flag. If the proxy runs on the same host, publish the port only
locally (`"127.0.0.1:${BIND_PORT}:${BIND_PORT}"` in `compose.yml`).

To stop Kepler :

```shell
docker compose down
```

### Docker FAQ

#### Reset MariaDB database

You need to first stop Kepler, then remove MariaDB volume :

```shell
docker compose down && docker volume rm kepler-mariadb
```

You can now start Kepler again, database will be wiped out !

## License

This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.


## Cloning this repository

```
$ git clone --recursive https://github.com/Quackster/Kepler
```

**or**

```
$ git clone https://github.com/Quackster/Kepler
$ git submodule update --init --recursive
```

# Thanks to

* Hoshiko
* ThuGie
* Ascii
* Lightbulb
* Raptosaur
* Romuald
* Glaceon
* Nillus
* Holo Team
* wackfx
* Meth0d
* office.boy
* Leon Hartley
* Alito
* wackfx
