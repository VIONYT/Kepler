# CLAUDE.md

Kepler ist ein Habbo-Hotel-Emulator (Server) für den **v14-Client (2007)**. Das Projekt ist upstream eingestellt (Quackster/Kepler); PRs werden noch angenommen.

## Tech-Stack

| Bereich | Technologie |
|---|---|
| Sprache | Java **25** (`options.release = 25`, Build braucht JDK ≥ 25; Laufzeit/CI/Docker: JDK 25) |
| Build | Gradle 9.9.3 (Wrapper), Module `Kepler-Server` und `Kepler-Web` (nutzt `Kepler-Server` als Library), Plugins `java` + `application` |
| Netzwerk | Netty 4.2.22 (`netty-all`, Event-Loops via `MultiThreadIoEventLoopGroup` + Epoll/NIO-`IoHandler`) – drei Server: Game, MUS (Kamera), RCON |
| Datenbank | MariaDB 11.4 über JDBC (`mariadb-java-client` 4.0) + HikariCP 7, rohes SQL, kein ORM |
| Logging | SLF4J → reload4j (log4j-1-Fork), `log4j.properties` wird beim Start erzeugt |
| Konfiguration | Apache commons-configuration2, `server.ini` (auto-generiert), Env-Variablen überschreiben |
| Passwörter | Spring Security Crypto 7.2 (`Argon2PasswordEncoder`) + BouncyCastle 1.87 |
| Web (CMS) | `Kepler-Web`: duckHTTPD (`com.github.Quackster:duckHTTPD:master-47407f7f8a-1` via jitpack, ohne Metadaten → keine transitiven Abhängigkeiten) + Pebble 3.2.4 (Auto-Escaping an), Sessions als Dateien in `tmp/`, Port `8080` |
| Sonstiges | commons-lang3, `chesslib` 1.3.7 (via **jitpack.io**, für Schach); Gson und commons-validator sind deklariert, aber ungenutzt |
| Deployment | Docker (Alpine, Multi-Stage, nur Game-Server), `compose.yml` (Kepler + MariaDB), `dev.compose.yml` (+ phpMyAdmin, `compose watch`) |
| CI | GitHub Actions `.github/workflows/pre-release.yml`: bei Tag `vX.Y.Z` → `gradlew distZip` → Pre-Release-ZIP |
| Tests | **Keine** – es gibt kein `src/test` |

## Befehle

```bash
./gradlew build            # kompilieren
./gradlew distZip          # Distribution (Kepler-Server/build/distributions/Kepler-Server.zip)
./gradlew fatJar           # Fat-JAR mit allen Libs (Kepler-Server-all.jar)
./gradlew run              # lokal starten (braucht laufende MariaDB)
./gradlew :Kepler-Web:run      # Web/CMS lokal starten (Arbeitsverzeichnis = Repo-Root, http://localhost:8080)
./gradlew :Kepler-Web:distZip  # Kepler-Web/build/distributions/Kepler-Web.zip (inkl. tools/www-tpl)
docker compose up -d --build                     # Prod-ähnlich
docker compose -f dev.compose.yml watch          # Dev mit Auto-Rebuild
```

Start im Release: `tools/scripts/run.sh` (`java --enable-native-access=ALL-UNNAMED -classpath "kepler.jar:lib/*" org.alexdev.kepler.Kepler`). `gradlew run` und das Fat-JAR setzen das Flag selbst.

Web: beim ersten Start entstehen `webserver-config.ini` (Bind-IP/Port, RCON, MySQL – Standard wie der Server, Templates `tools/www-tpl/default-en`, statische Dateien aus `site.directory` = `tools/www`) und `log4j.web.properties`; Env-Override wie beim Server (`bind.port` → `BIND_PORT`). Seiten-Einstellungen (`site.path`, `loader.*` für den v14-Loader, `maintenance`) stehen in der DB-Tabelle `settings`. Die Habbo-web-gallery ist nicht im Repo, der Betreiber legt sie in `site.directory` (ohne sie sind die Seiten nur ungestylt).

## Projektstruktur

```
Kepler-Server/src/main/java/org/alexdev/kepler/
  Kepler.java          Einstiegspunkt: Config laden, DB verbinden, Manager-Singletons initialisieren, Server starten
  dao/Storage.java     HikariCP-Pool, prepare()/closeSilently()/logError()
  dao/mysql/*Dao       statische DAO-Klassen pro Tabelle/Feature
  game/                Spiellogik: *Manager-Singletons (getInstance()), room, item, player, catalogue,
                       messenger, navigator, games (battleball, snowstorm, wobblesquabble, gamehalls: Schach/Poker/TicTacToe),
                       commands (Chat-Befehle), pathfinder, pets, bot, recycler, infobus, ...
  game/GameScheduler   1-Sekunden-Tick (ScheduledExecutorService) für Credits, Events, CFH, Chatlog
  messages/            MessageHandler (Packet-ID → Handler), incoming/<feature>/*, outgoing/<feature>/*
  server/netty         Game-Server (Codec, ConnectionHandler, Idle-Handler, NettyRequest/NettyResponse)
  server/mus           MUS-Server (Kamera/Fotos)
  server/rcon          RCON-Server (Fernsteuerung, siehe tools/rcon.php)
  util/                config, encoding (Base64/VL64 – Habbo-Protokoll), Hilfsklassen
Kepler-Web/src/main/java/org/alexdev/http/kepler/
  KeplerWeb.java       Einstiegspunkt: Config, DB, GameConfiguration, Watchdog (30 s), Routen, HTTP-Server
  Routes.java          URL → Controller (duckHTTPD RouteManager); "" = BaseController vor jedem Request
  controllers/         BaseController (Session-Cookie, Pfad-Check, Wartung), site/* (Login, /me, /client)
  template/            TwigTemplate (Pebble), binders/ (site, session, alert)
  util/                SessionUtil (Login/Logout/getUser), HtmlUtil + BBCode (Ausgabe escapen), RconUtil
  dao/SiteDao          Web-eigene SQL-Abfragen
tools/
  kepler.sql           komplettes DB-Schema + Daten (Docker importiert es beim ersten Start)
  migrations/          update.<version>.sql für bestehende DBs
  gamedata/, snowstorm_maps/   Client-/Spieldaten
  www/                 statische Web-Dateien (site.directory; web-gallery liefert der Betreiber)
  www-tpl/default-en/  Pebble-Templates des CMS (*.tpl, Upstream-Kopie)
```

## Konventionen

- **Pakete (Netzwerk)**: Klassen heißen wie das Protokoll-Paket in GROSSBUCHSTABEN (z. B. `GENERATEKEY`, `G_HMAP`).
  - Eingehend: `implements MessageEvent` → `handle(Player, NettyRequest)`; Registrierung in `MessageHandler` via `registerEvent(<id>, new X())`.
  - Ausgehend: `extends MessageComposer` → `compose(NettyResponse)` + `getHeader()`; Versand mit `player.send(new X(...))`.
- **DAO**: Für INSERT/UPDATE/DELETE immer `executeUpdate()`/`execute()`, nie `executeQuery()` (MariaDB-Treiber 4 wirft sonst, nachdem das Statement schon lief).
- **DAO**: statische Methoden, Muster `Connection/PreparedStatement/ResultSet` holen über `Storage.getStorage()`, im `finally` mit `Storage.closeSilently(...)` schließen, Fehler über `Storage.logError(e)`. Immer Prepared Statements.
- **Manager**: Singletons mit `getInstance()`, werden in `Kepler.main` in fester Reihenfolge initialisiert.
- **Chat-Befehle**: `extends Command` (`addPermissions`, `handleCommand`, `getDescription`), registriert in `CommandManager` (`commands.put(new String[]{"alias"}, ...)`). Rechte über Fuserights.
- **Konfiguration**: `server.ini` (Netzwerk, MySQL, Logging) via `ServerConfiguration`; Spieleinstellungen in der DB-Tabelle `settings` via `GameConfiguration`. Env-Override: Key mit `.`→`_` und Großbuchstaben (`mysql.hostname` → `MYSQL_HOSTNAME`), siehe `.env.example`.
- Standard-Ports: Game `12321`, MUS `12322`, RCON `12309`.
- DB-Schemaänderungen: neue Datei in `tools/migrations/` **und** `tools/kepler.sql` anpassen.
- Javadoc-Kommentare auf öffentlichen Methoden sind üblich; 4 Spaces Einrückung.

## Geplante Features

Vorbild ist der Upstream-Branch `develop` von https://github.com/Quackster/Kepler (Stand `8672987`, 2026-04; Kern-Commit „Groups, achievements and code parity with Havana“).
Dort ist alles fertig implementiert, aber **nicht direkt mergebar**:
- Pakete heißen dort `net.h4bbo.kepler` statt `org.alexdev.kepler`.
- Java 17, Netty 4.1, HikariCP 3, MariaDB-Treiber 2.x.
- Etwa 60.000 Zeilen Unterschied.

Darum Feature für Feature portieren, jeweils mit eigener Migration in `tools/migrations/`. Die Upstream-Datei `update.1.6.sql` dient als Vorlage.

Server (`game/…`, DAO, Pakete):
- [x] **Gruppen**: Group, GroupMember mit Rängen und Rechten, Gruppen-Badges im Raum (`GROUP_INFO`, `GROUP_BADGES`, `GROUP_MEMBERSHIP_UPDATE`), Lieblingsgruppe (`users.favourite_group`).
  - v14 (nur Anzeige, Gruppen verwaltet das CMS): Tabellen `groups_details`/`groups_memberships`, `users.favourite_group`, `rooms.group_id` (nur fürs CMS). Beim Betreten (`G_STAT`) zeigt der Raum das Badge der Lieblingsgruppe (`GROUP_BADGES` 309, `GROUP_MEMBERSHIP_UPDATE` 310 mit Rang Owner/Admin/Member); `GET_GROUP_BADGES` (230) und `GET_GROUP_INFO` (231 → `GROUP_INFO` 311) beim Anklicken. Nach Änderungen im CMS per RCON `refreshgroupperms` (userId), `refreshgroup` bzw. `groupdeleted` (groupId) neu laden. Gelöschte/verlassene/ausstehende Lieblingsgruppen werden einfach ausgeblendet. Schreibzugriffe, Foren-Rechte, Hintergründe usw. nicht portiert (nur CMS).
- [x] **Achievements**: AchievementManager, UserAchievementManager und Progressionen. Die Progressionen sind: Login, Registrierungsdauer, Avatar-Looks, Motto, Tags, Raum-Betreten, gespielte Games, Habbo Club, Happy Hour, E-Mail-Verifikation, Guide, Student/Graduate. Dazu kommen `GET_POSSIBLE_ACHIEVEMENTS`, `ACHIEVEMENT_NOTIFICATION` und die Tabellen `achievements`/`users_achievements`.
  - v14 hat kein Achievement-Fenster (370/436/437 sind Havana, nicht portiert): Stufen vergeben nur Badges `<achievement><level>` (z. B. `ACH_Login3`, ersetzt die Vorstufe), sichtbar über die Badge-Liste. Aktiv: Login-Serie und Happy Hour (`happy.hour.weekday/weekend.start/end`) und Registrierungsdauer beim Login, Motto/Looks (`UPDATE`, `:changemotto`), Graduate (Tutorial beendet), Raum-Betreten (verschiedene Flats, Tabelle `room_visits`), gespielte BattleBall/SnowStorm-Games. Definitionen in `achievements` (`:reload achievements`), Fortschritt in `users_achievements`; `users.badge`/`users_badges.badge` auf varchar(50) erweitert. Nicht umgesetzt: HC (v14 berechnet HC1/HC2 selbst), Tags/Guide/Student (kein v14-Auslöser: Tags setzt nur das CMS, Guide-/Student-Achievements bewusst weggelassen), E-Mail-Verifikation (gibt es nicht), Pixel-Belohnung (v14 ohne Pixel).
- [x] **Badge-Manager**: Badges als eigenes Objekt, Befehle `:givebadge`/`:removebadge`, `GETAVAILABLEBADGES`/`GETSELECTEDBADGES`, Raum-Eintritts-Badges (`rooms_entry_badges`).
  - v14: `player.getBadgeManager()` (hasBadge/tryAddBadge/removeBadge, Client und Raum sehen Änderungen sofort), `:givebadge`/`:removebadge <user> <badge>` (Admin, auch offline), Tabelle `rooms_entry_badges` (Badge beim Betreten von Raum `room_id`, neu laden per RCON `refreshroombadges`). Auswahl bleibt in `users.badge`/`badge_active` (v14 kennt nur ein Badge), `GETSELECTEDBADGES` und das Badge-Objekt mit Slots nicht portiert (erst ab v26, Header 159 ist in v14 `GETINSTANCELIST`).
- [x] **Voucher-System neu**: VoucherManager mit Einlöse-Modi und Status (`VOUCHER_REDEEM_OK`/`_ERROR`).
  - Einlösen im Purse (`REDEEM_VOUCHER` 129) über `VoucherManager`/`VoucherDao` (ex-PurseDao); Einmal-Gutscheine werden erst nach allen Prüfungen gelöscht. Neue Spalte `vouchers.allow_new_users` (0 = Accounts von heute abgelehnt, ALERT). Website-Einlösemodus nicht portiert (v14 hat nur den Purse).
- [x] **Tags**: HabboTag, `GET_USER_TAGS`/`TAG_LIST`.
  - v14: Info-Stand „Show tags“ fragt `GET_USER_TAGS` (263, Account-ID eines Users im Raum, nur online) ab, Antwort `TAG_LIST` (350). Tags kommen aus Tabelle `users_tags` (nur Zeilen mit `room_id = 0` und `group_id = 0`); v14 kann Tags nicht im Spiel anlegen, das macht das CMS/die Datenbank. HabboTag, Tag-Suche, Raum-/Gruppen-Tags und `ACH_AvatarTags` nicht portiert (kein v14-Paket bzw. Auslöser).
- [x] **Wortfilter**: WordfilterManager, Tabelle `wordfilter`, pro User abschaltbar.
  - v14: Raum-Chat/Shout/Whisper und Konsolen-Nachrichten (live und offline) werden beim Empfänger gefiltert, wenn `users.wordfilter_enabled` = 1 (Standard; v14 hat keinen Schalter, nur per DB/CMS). Wörter aus Tabelle `wordfilter` (Groß/Klein egal, auch in Wörtern) werden durch `wordfilter.word.replacement` (Standard `bobba`) ersetzt; global per `wordfilter.enabled` (Standard `true`), neu laden mit `:reload wordfilter`. Gespeichert/geloggt wird der Originaltext. Auto-Bann (`is_bannable`) und Filter für Motto/Gruppennamen nicht portiert (upstream ungenutzt bzw. würde Daten verändern).
- [~] **Wardrobe** (gespeicherte Outfits, WardrobeDao).
  - nicht umgesetzt: Der v14-Client hat keine Garderobe (Outfit-Slots kamen erst mit späteren Clients): keine Wardrobe-Texte in `external_texts.txt` (nur Möbel `furni_doorB_name`), kein Paket zum Laden/Speichern von Outfits. Upstream ruft `WardrobeDao`/`Wardrobe` nirgends auf und hat keine Tabelle `users_wardrobes`, daher weder Code noch Tabelle portiert.
- [x] **Raum-Werbung**: AdManager, Tabelle `rooms_ads`.
  - v14: `GETROOMAD` (126) antwortet mit `ROOM_AD` (208) `<Bild-URL>TAB<Klick-URL>` aus einer zufälligen Zeile von `rooms_ads` mit `room_id` = Raum, `enabled = 1`, `is_loading_ad = 0`; ohne Zeile wie bisher „keine Werbung“. Neu laden mit `:reload ads` oder RCON `refreshads`. Ladebildschirm-Werbung (`is_loading_ad = 1`) kennt v14 nicht, Tabelle wird leer angelegt (upstream-Beispiel-URLs zeigen auf fremde Server).
- [x] **Guides-Programm**: GuideManager, Einladungen für Neulinge.
  - v14 = "Welcoming Party" (Texte `send_invitation_*`, `receive_invitation_text`, `invitation_*`): Neuling (Tutorial nicht beendet) im eigenen Raum fragt `GET_TUTORS_AVAILABLE` (355), lädt per `INVITE_TUTORS` (356) alle Online-Guides ein (Mitglieder der Gruppe `guides.group.id`, 0 = aus), erster Guide mit `ACCEPT_TUTOR_INVITATION` (357) wird in den Raum geschickt, beide werden Freunde (beidseitig), Neuling kann danach nie wieder einladen (`users_statistics.guided_by` bleibt, auch nach Tutorial-Neustart), das v14-Tutorial bleibt unverändert; sonst nach `guide.search.timeout.minutes` `INVITATION_EXPIRED`. Nach `guide.completion.minutes` Online-Zeit des Neulings ab der Führung (`guided_at_online_time`) zählt `users_statistics.players_guided` des Guides hoch (+ Alert beim Login des Neulings). Paket-IDs 355/356/359 aus Upstream, nicht mit echtem v14-Client geprüft. Nicht portiert: Havana-Guide-Tool (362/363/313/421-426), Upstream-Neuauslegung von 249/250, 30-Tage-Regel, Guide-/Student-Achievements.
- [x] **Sammelobjekte (Collectables)** im Katalog, Tabelle `catalogue_collectables`.
  - v14: Zeile in `catalogue_collectables` (`store_page`, `admin_page`, `class_names` = kommagetrennte Sprites, `lifetime` Sekunden, `expiry` Unix-Zeit) lässt die normale Katalogseite `store_page` (GCAP) nur das aktive Item zeigen: das sichtbare Item auf `admin_page` mit Sprite `class_names[current_position]`; der GameScheduler rotiert nach Ablauf zum nächsten Sprite und speichert Position/Ablauf. Das aktive Item ist auch kaufbar, wenn die Admin-Seite einen höheren Rang verlangt. Kein passendes Item (Tippfehler/versteckt) = normale Seite, leere Tabelle = aus. Änderungen per `:reload collectables`. Upstream-Transaktionspräfix "Collectible - " nicht portiert.
- [x] **Spieler-Statistiken**: `users_statistics`, `games_played_history`.
  - v14: Tabelle `users_statistics` (eine Zeile pro User, per Upsert angelegt) zählt `online_time` (Sekunden, beim Logout addiert) und `battleball_games_won`/`snowstorm_games_won` (Team mit den meisten Punkten bzw. bester Spieler bei SnowStorm mit einem Team, kein Sieg bei Gleichstand/0 Punkten, nur mit `<game>.increase.points`); nur für DB/CMS, v14 zeigt keine Statistik an. Beendete Spiele landen in `games_played_history` (Teams/Punkte als JSON) und stehen nach einem Neustart wieder in der Lobby-Liste (`INSTANCELIST`, letzte 15 je Spiel, ansehbar per `OBSERVEINSTANCE`); beendete Spiele haben jetzt eindeutige IDs. Punkte bleiben in `users.battleball_points`/`snowstorm_points` (nicht verschoben), die Login-Serie bleibt bei `ACH_Login`. PlayerStatisticManager-Cache, Monats-Scores/XP, Credit-Belohnungen und die übrigen Upstream-Spalten (Guides, Club, Passwort-Codes) nicht portiert (kein v14-Nutzer).
- [x] **Account-Alerts** (AccountAlert/AlertType).
  - v14: Tabelle `cms_alerts`; alle Zeilen mit `is_disabled` = 0 werden beim Login als ein `ALERT` (139, nach der Willkommensnachricht, getrennt mit `<br><br>`) angezeigt und danach auf `is_disabled` = 1 gesetzt (Zeile bleibt fürs CMS). Schreiben: Website (`HC_EXPIRED`, `PRESENT`, `CREDIT_DONATION`) oder Server (`TUTOR_SCORE`, wenn der Guide beim Gutschreiben offline ist). Upstream-`getOnlineFriends`/`countRequests` nicht portiert (fehlerhaft, ungenutzt).
- [~] **Figure-Daten serverseitig** (FigureManager: Sets, Parts, Farben).
  - nicht umgesetzt: Upstream-FigureManager/`FigureUtil.getRandomFigure` lesen eine `figuredata.xml` (nicht im Repo) im neueren Punkt-Format (`hr-100-61.hd-180-1`), v14 nutzt den 25-stelligen Zahlen-Figure-String; die v14-Partsets stecken nur in den Client-Casts, nicht in `tools/`. Upstream ruft den Code nirgends auf, daher kein toter Code portiert; v14-Figure-Prüfung bleibt wie bisher.
- [~] **Messenger-Kategorien** (`messenger_categories`).
  - nicht umgesetzt: Die v14-Konsole kennt keine Freundes-Kategorien: `MESSENGER_INIT` (12) und die Freundes-Einträge haben kein Kategorie-Feld, es gibt kein Paket zum Anlegen/Zuweisen und keine Texte in `external_texts.txt`. Upstream sendet die Kategorien auch nicht an den Client (nur DB/CMS + RCON-Refresh), daher weder Tabelle noch `category_id` noch `MessengerCategory` portiert; Freundesliste bleibt unverändert.
- [x] **User-Einstellungen**:
  - Online-Status und Profil sichtbar
  - Trade an/aus und Trade-Bann
  - Machine-ID, Online-Flag
  - Transaktions-Log (`users_transactions`)
  - v14 (Werte setzt nur das CMS/die DB): `users.is_online` = 1 beim Login, 0 beim Logout und beim Serverstart. `online_status_visible` = 0 zeigt den User in der Freundesliste als offline (Login nötig), Folgen meldet „offline“; sein `last_online` wird erst beim Logout geschrieben (Freunde sehen die letzte Abmeldung, nicht den Login). `trade_enabled` = 0 oder `trade_ban_expiration` (Unix-Zeit) in der Zukunft blockiert `TRADE_OPEN` mit ALERT (live aus der DB gelesen). `users_transactions` (nur fürs CMS, v14 hat kein Transaktions-Log) loggt Katalogkäufe/Geschenke, Gutschein-Credits und Credit-Möbel-Tausch, erst nach dem Abbuchen und ohne Exception. `profile_visible`, `machine_id`, `selected_room_id` nur als Spalten fürs CMS (kein v14-Paket); Transaction-Klasse/Lesezugriffe und Logs für Trades/Möbel in fremden Räumen nicht portiert.

Web (eigenes Modul `Kepler-Web`, Pebble-Templates + duckHTTPD, nutzt `Kepler-Server` als Library):
- [ ] **Havana-ähnliches CMS**:
  - Basis fertig: Modul, Config, Sessions (rotierende IDs, HttpOnly + SameSite=Lax), Login (Argon2 über `PlayerDao.login`, gleiche Fehlermeldung, max. 5 Fehlversuche pro Name in 15 Min.), Logout (nur POST), `/me`, `/client` (neues SSO-Ticket in `users.sso_ticket`, v14-Shockwave-Loader aus `settings`), Wartungsmodus, 404. Templates escapen automatisch, Benutzertext mit Markup nur über `BBCode.format(HtmlUtil.escape(...))`. Nicht portiert: Remember-me, Passwort vergessen, Flash-/Beta-Client, Havana-Login-Popups.
  - [x] News/Artikel
    - v14: `/articles` (neuester Artikel + Liste nach Heute/Gestern/Letzte Woche/Letzter Monat, „Dieses Jahr“ nur ohne neuere), `/articles/<id>-<slug>` (nur die ID zählt), `/articles/archive` und `/articles/category/<category_index>` (Liste nach Monaten, Links behalten `/in/archive` bzw. `/in/category/…`), 404 für fehlende/unveröffentlichte Artikel und unbekannte Kategorien. News-Box auf `/me` (3 Topstories + 2 Links) und „Latest news“ auf der Startseite, Header-Tab „News“. Tabellen `site_articles`, `article_categories` (11 Kategorien als Seed), `site_articles_categories` (Migration `update.1.8.sql`). Nur `is_published` = 1 ist öffentlich, ab Rang 2 (Community Manager) sieht man Entwürfe (`DRAFT:`/`*`); `is_future_published` = 1 veröffentlicht der Web-Watchdog, sobald `created_at` erreicht ist. Titel/Kurztext werden escaped, `full_story` ist BBCode (HTML escaped, Bilder erlaubt). Topstory-Bild aus `<static.content.path>/c_images/Top_Story_Images/<topstory>` oder `topstory_override` (Bilder liefert der Betreiber mit der web-gallery). Artikel schreibt Staff im Housekeeping (Editor kommt mit den Staff-Seiten). Nicht portiert: eigene Seiten `/community/events` und `/community/fansites` (dafür Kategorie-Links), Community-/Tags-Tabs, RSS (`/articles/rss.xml`), Aufrufzähler `views` (upstream ungenutzt), Archiv nach Kategorie (jetzt nach Monat).
  - [x] Foren (Threads und Replies)
    - v14 (mit den Gruppen-Seiten): Gruppe kaufen auf `/me` („My Groups“, GroupPurchase der web-gallery, `/grouppurchase/*`) für `group.purchase.cost` Credits (Standard 20; Abbuchung atomar in derselben Transaktion wie die Gruppe, `users_transactions` „Group purchase: …“, RCON `refresh_credits`), Name 1–30 Zeichen, Beschreibung max. 255 (Steuerzeichen werden entfernt, sie würden das v14-Protokoll brechen). Seite `/groups/<alias>` bzw. `/groups/<id>/id` (mit Alias immer Weiterleitung dorthin, sonst 404) mit Widgets Gruppeninfo (Badge, Raum, Mitgliederzahl, Tags nur lesend aus `users_tags.group_id`), Gästebuch (`cms_guestbook_entries.group_id`, löschen Gruppen-Admins und Autor) und Mitgliederliste (Suche/Seiten). Bearbeiten (Owner/Admins, nur POST `/groups/actions/startEditingSession/<id>`, Sitzung in `groups_edit_sessions`, 30 Min., beendet eine Home-Sitzung und umgekehrt; die `/myhabbo/*`-Bearbeitungs-Endpunkte arbeiten dann auf der Gruppe): Sticker aus dem eigenen Inventar (gehen beim Entfernen oder Löschen der Gruppe zurück), Notizen, Hintergrund aus den eigenen Hintergründen, Gruppen-Widgets (`user_id` 0). Nur der Owner: Einstellungen (Name, Beschreibung, Typ offen/exklusiv/geschlossen/groß, Alias einmalig `[a-zA-Z0-9]{1,30}`, Forum öffentlich/privat und wer Threads startet, eigener Raum → `rooms.group_id`), Badge-Code (Flash-Editor der web-gallery oder Textfeld), Löschen (räumt Mitglieder, Foren, Gästebuch, Items, Lieblingsgruppen, Raum-Link auf). Beitreten/Verlassen/Anfragen (exklusiv = ausstehend, geschlossen = nein), Mitgliederverwaltung (Rechte geben/nehmen nur Owner, entfernen/annehmen/ablehnen Admins, Admins entfernt nur der Owner), Lieblingsgruppe (`users.favourite_group`, nur echte Mitglieder). Nach jeder Änderung RCON `refreshgroupperms` (betroffener User), `refreshgroup` (Name/Badge/Raum) bzw. `groupdeleted`, der v14-Client zeigt das Badge der Lieblingsgruppe sofort (`GROUP_BADGES`). Foren `/groups/<g>/discussions[/page/<n>]` und `…/discussions/<thread>/id[/page/<n>]` (`cms_forum_threads`, `cms_forum_replies`, gelesene Beiträge in `cms_forums_read_replies`, ältere als 7 Tage gelten als gelesen, „NEW“-Markierung): lesen bei öffentlichem Forum alle (auch Gäste), bei privatem nur Mitglieder; Threads starten Eingeloggte nach `forum_premission` (alle/Mitglieder/Admins), antworten Eingeloggte mit Leserecht bei offenem Thread; Moderation (anheften, schließen, umbenennen, Thread löschen, Beiträge löschen) nur Owner/Admins der Gruppe und Staff ab Rang 6; Autoren bearbeiten (markiert „Last edited“) und verbergen eigene Beiträge, solange der Thread offen ist; der erste Beitrag wird nur verborgen. Titel max. 32, Text max. 5000 Zeichen, BBCode ohne Bilder (HTML escaped), Captcha wie bei der Registrierung (`registration.captcha`, ein Versuch pro Bild), gleicher Text wie der letzte eigene Beitrag wird abgelehnt, Wortfilter beim Lesen (Gäste und `wordfilter_enabled` = 1, gespeichert wird das Original), Aufrufe einmal pro Sitzung. Seiten: `discussions.per.page`, `discussions.replies.per.page` (Standard je 10). Alle ändernden Endpunkte nur per POST mit Login und Rechteprüfung pro Gruppe/Thread. Nicht portiert: Trax-Player-Widget, Hot Groups/Staff Picks, Gruppen-Widget auf User-Homes, Gruppen-Tags bearbeiten (macht das CMS), automatischer Beitritt von Staff in exklusive Gruppen, Beiträge melden, Linktool-Gruppensuche, Havana-Hinweise auf `/me` (ausstehende Mitglieder, neue Forenbeiträge).
  - [x] Gästebuch
    - v14 (zusammen mit den Habbo Homes): `/home/<name>` bzw. `/home/<id>/id` zeigt die Home-Seite (ohne Bearbeitung die Standard-Seite mit Profil, Räumen, Highscores (BattleBall/SnowStorm-Punkte), Notizen und Stickern; nichts wird gespeichert), 404 für unbekannte/gebannte User oder `profile_visible` = 0 (Staff ab Rang 6 sieht alles). Link „My Page“ auf `/me`. Bearbeiten nur der eigene Home per POST `/myhabbo/startSession/<id>` (legt beim ersten Mal `homes_details` und die Standard-Items an, Bearbeitungs-Sitzung in `homes_edit_sessions`, 30 Min.), Speichern `/myhabbo/save` bzw. Abbrechen nur POST; alle Bearbeitungs-Endpunkte (Sticker/Widgets/Notizen platzieren, entfernen, Skin, Hintergrund) prüfen Sitzung und Besitz jedes Items (`cms_stickers.user_id`), Positionen werden begrenzt, max. 200 Items (350 mit HC), Profil-Widget nicht entfernbar, HC-/Staff-Skins nur mit HC/Rang. Widgets: Profil (Motto, Badge, Lieblingsgruppe, Tags), Räume, Highscores, Gästebuch, Badges, Freunde (Suche/Seiten), Bewertung (1–5, einmal pro User, nicht der eigene Home, Zurücksetzen nur Besitzer, Tabelle `homes_ratings`). Notizen max. 500 Zeichen, BBCode (HTML escaped), Wortfilter für alle. Gästebuch (`cms_guestbook_entries`): jeder Eingeloggte schreibt (max. 200 Zeichen, BBCode, escaped; im Modus „privat“ nur Freunde und Besitzer), löschen nur Besitzer oder Autor, Wortfilter beim Lesen wie bei Minimail. Gruppen-Seiten siehe Foren. Nicht portiert: Trax-Player (Havana-MP3s, v14-Sounds stecken in den DCRs), „Als Freund hinzufügen“, Tags bearbeiten (macht das CMS), Werbebanner, Linktool-Gruppensuche, Ungelesen-Zähler fürs Gästebuch.
  - [x] Minimail
    - v14: Box „My Messages“ auf `/me` (minimail.js der web-gallery) mit Ordnern Inbox/Sent/Trash, „nur ungelesene“, 10 pro Seite, Unterhaltungen (`conversation_id` = erste Nachricht der Antwortkette) und Hinweis „N unread messages“ im Feed. Endpunkte `/minimail/*` (`loadMessages`, `loadMessage`, `recipients`, `preview`, `sendMessage`, `deleteMessage`, `undeleteMessage`, `emptyTrash`; ändernde Aktionen nur per POST, gebannte/ausgeloggte User bekommen eine leere Antwort). Senden nur an Freunde aus `messenger_friends` (beide Zeilen-Richtungen, max. 50 Empfänger, Betreff max. 100, Text max. 4096 Zeichen), Antwort geht an die andere Person, auch nur solange sie Freund ist („Re: “ nur einmal). Tabelle `cms_minimail`: jede Nachricht zweimal (Kopie für Absender und Empfänger, `target_id` = Besitzer), alle Zugriffe nur auf eigene Kopien; Löschen = Papierkorb, im Papierkorb nochmal = `is_deleted` (Zeile bleibt für Staff). Betreff escaped, Text BBCode ohne Bilder; Wortfilter beim Lesen, wenn `users.wordfilter_enabled` = 1 (gespeichert wird das Original; Web-Watchdog lädt `wordfilter` alle 30 s neu). Nicht portiert: Minimail im Flash-Client (`/habblet/cproxy`), „Report message“, Mute (keine Mute-Statistik in v14), E-Mail-Benachrichtigung, automatisches Löschen nach 30 Tagen.
  - [x] Sticker-Katalog
    - v14: Web Store im Home-Bearbeitungsmodus (`/myhabbo/store/*`): Kategorien (`cms_stickers_categories`, 56 aus Upstream) und Produkte (`cms_stickers_catalogue`, 1488 aus Upstream: Sticker, Hintergründe, Notiz-Pakete; Widgets nicht verkäuflich), Inventar mit Reitern Sticker/Hintergründe/Notizen/Widgets (`cms_stickers`). Kauf nur per POST mit Prüfung von Rang (Produkt und Kategorie), Typ und Preis; Credits werden atomar in derselben Transaktion abgebucht (`credits >= Preis`, nie negativ, kein Doppelkauf), danach Eintrag in `users_transactions` („Web store: …“) und RCON `refresh_credits` (Kontostand im Spiel aktualisiert sich sofort). Katalog lädt der Web-Watchdog alle 30 s neu. Bilder (`s_*`, `b_*`, `w_*`) kommen aus der web-gallery des Betreibers. Gruppen-Seiten nutzen Hintergründe aus dem Inventar des Bearbeiters. Nicht portiert: Pixel-Preise (v14 ohne Pixel).
  - Empfehlungen
  - [x] Registrierung
    - v14: `/register` (ein Formular, serverseitig geprüft): Name nach den Regeln des Spielservers (`APPROVENAME`: max. 16 Zeichen, `a-z 0-9 -+=?!@:.,$`, kein `MOD-`, Groß/Klein egal eindeutig), Passwort 6–32 Zeichen mit Buchstabe und Zahl/Sonderzeichen (Argon2), Geburtsdatum als `TT.MM.JJJJ` (wie der v14-Client, nötig für die Kontoeinstellungen im Spiel), E-Mail (eindeutig, max. 48), Junge/Mädchen, AGB-Häkchen, Bild-Captcha (`/captcha.jpg`, ohne externen Dienst, ein Versuch pro Bild, braucht Schriftarten im System). Danach eingeloggt → `/me`, Login ins Spiel per SSO oder Passwort klappt. Statt Flash-Editor feste v14-Figur (`registration.figure.male`/`.female`, 25 Ziffern, Aussehen danach im Spiel ändern; die Mädchen-Figur ist nicht mit einem echten v14-Client geprüft). Settings: `registration.disabled` (Formular aus, Hinweisseite), `registration.captcha`. Name-Check-Habblet `/habblet/ajax/namecheck`. Keine Schemaänderung (`users_statistics` legt der Server selbst an). Nicht portiert: Flash-Figur-Editor/`figuredata.xml`, Avatar-Bilder (`habbo-imaging`), Welcome-/Raumauswahl und BeginnerGiftManager (Havana-Neulingsräume und `noob_*`-Möbel), Aktivierungs-Mail, Account-Limit pro IP/Machine-ID (IP über Proxy fälschbar), Empfehlungs-Parameter `referral` (gehört zu Empfehlungen).
  - Staff-Seiten

## Hinweise

- `*.ini`, `log4j.properties`, `log4j.web.properties`, `.env`, Logs, `tmp/` (Web-Sessions) sind in `.gitignore` – werden zur Laufzeit erzeugt.
- Admin werden: in Tabelle `users` `rank = 7` setzen.
- Client (v14 DCRs/Loader): https://github.com/Quackster/Kepler-www/
