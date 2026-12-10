#!/usr/bin/env bash
#
# Kepler one-click installer: sets up a complete hotel (game server, website, MariaDB, v14 client files) with Docker.
#
#   curl -fsSL https://raw.githubusercontent.com/VIONYT/Kepler/master/install.sh | sudo bash
#   curl -fsSL https://raw.githubusercontent.com/VIONYT/Kepler/master/install.sh | sudo bash -s -- --yes --host hotel.example.com
#   sudo ./install.sh            (inside a clone)
#
# Running it again on an installed hotel keeps the data and passwords and updates the hotel (code, migrations, images).
# Everything is inside main(), which runs on the last line, so a partly downloaded script does nothing.

set -euo pipefail

# Fork migrations for databases created by an older version; keep in sync with "Upgrading" in README.md.
# All of them are idempotent.
MIGRATIONS="5 7 8 9 10 11"

DIR=""
REPO="VIONYT/Kepler"
BRANCH="master"
HOST=""
WEB_PORT=""
GAME_PORT=12321
MUS_PORT=12322
HOTEL_NAME=""
ADMIN_USER=""
ADMIN_PASSWORD=""
ADMIN_EMAIL=""
CLIENT=1
CLIENT_REPO="https://github.com/Quackster/Kepler-www"
YES=0

# At top level this is empty when the script is piped into bash (inside a function it would read "main")
SCRIPT_FILE=${BASH_SOURCE[0]:-}
ARGS=()
STEP=0
OWNER=root
EXISTING_DB=0
ADMIN_CREATED=0
REG_RESTORE=""
REG_TMP=""

usage() {
    cat <<'EOF'
Kepler one-click installer (Linux, Docker)

Usage:
  curl -fsSL https://raw.githubusercontent.com/VIONYT/Kepler/master/install.sh | sudo bash [-s -- OPTIONS]
  sudo ./install.sh [OPTIONS]          (inside a clone: installs into that clone)

Options:
  --yes                 Do not ask anything; use the options, defaults and generated passwords. This also
                        installs Docker (get.docker.com) if it is missing and downloads the client files
  --dir DIR             Install directory (default: /opt/kepler, or the clone the script is in)
  --repo REPO           Code to install: GitHub owner/name or a git URL (default: VIONYT/Kepler)
  --branch BRANCH       Branch of --repo (default: master)
  --host HOST           Public host name or IP players use for the website and the game
                        (default: this machine's IPv4 address on the default route; on a cloud server
                        or behind NAT that is a private address, so give the public IP or domain)
  --web-port PORT       Website port (default: 8080)
  --hotel-name NAME     Name of the hotel (default: Habbo)
  --admin-user NAME     Administrator account (default: admin)
  --admin-password PW   Its password, 6-32 characters with a letter and a number or special character,
                        not the name (default: generated). Only used when the account is created.
                        Note: command line options are visible to other users of this machine
  --admin-email EMAIL   Its email address (default: admin@example.com)
  --no-client           Do not download the client files (put them into tools/www yourself)
  --client-repo URL     Git repository with the client files (default: https://github.com/Quackster/Kepler-www)
  --help                Show this help

Host, port and hotel name are only used for a new installation; afterwards change them in .env.
EOF
}

setup_colors() {
    if [ -t 1 ] && [ -z "${NO_COLOR:-}" ]; then
        BOLD=$'\e[1m' RED=$'\e[31m' GREEN=$'\e[32m' YELLOW=$'\e[33m' BLUE=$'\e[34m' RESET=$'\e[0m'
    else
        BOLD="" RED="" GREEN="" YELLOW="" BLUE="" RESET=""
    fi
}

step() { STEP=$((STEP + 1)); printf '\n%s==> %d. %s%s\n' "$BOLD$BLUE" "$STEP" "$*" "$RESET"; }
info() { printf '    %s\n' "$*"; }
ok() { printf '    %sOK%s %s\n' "$GREEN" "$RESET" "$*"; }
warn() { printf '    %sWarning:%s %s\n' "$YELLOW" "$RESET" "$*" >&2; }
die() { printf '\n%sError:%s %s\n' "$BOLD$RED" "$RESET" "$*" >&2; exit 1; }

# ask VAR "question" DEFAULT [secret]: keeps a value set by an option, otherwise asks (or takes the default with --yes)
ask() {
    local answer
    if [ -n "${!1}" ]; then return 0; fi
    if [ "$YES" = 1 ]; then printf -v "$1" '%s' "$3"; return 0; fi
    if [ "${4:-}" = secret ]; then
        read -r -s -p "    $2: " answer </dev/tty || die "Could not read from the terminal; use --yes"
        printf '\n' >/dev/tty
    else
        read -r -p "    $2 [$3]: " answer </dev/tty || die "Could not read from the terminal; use --yes"
    fi
    printf -v "$1" '%s' "${answer:-$3}"
}

confirm() {
    local answer
    if [ "$YES" = 1 ]; then return 0; fi
    read -r -p "    $1 [Y/n] " answer </dev/tty || die "Could not read from the terminal; use --yes"
    case "$answer" in [nN]*) return 1 ;; esac
}

parse_args() {
    while [ $# -gt 0 ]; do
        case "$1" in
            --*=*) set -- "${1%%=*}" "${1#*=}" "${@:2}"; continue ;;
            -y | --yes) YES=1 ;;
            --no-client) CLIENT=0 ;;
            -h | --help) usage; exit 0 ;;
            --dir | --repo | --branch | --host | --web-port | --hotel-name | --admin-user | --admin-password | --admin-email | --client-repo)
                [ $# -ge 2 ] || die "$1 needs a value (see --help)"
                case "$1" in
                    --dir) DIR=$2 ;;
                    --repo) REPO=$2 ;;
                    --branch) BRANCH=$2 ;;
                    --host) HOST=$2 ;;
                    --web-port) WEB_PORT=$2 ;;
                    --hotel-name) HOTEL_NAME=$2 ;;
                    --admin-user) ADMIN_USER=$2 ;;
                    --admin-password) ADMIN_PASSWORD=$2 ;;
                    --admin-email) ADMIN_EMAIL=$2 ;;
                    --client-repo) CLIENT_REPO=$2 ;;
                esac
                shift ;;
            *) die "Unknown option: $1 (see --help)" ;;
        esac
        shift
    done
}

# Value of KEY in an env file (last match, surrounding quotes removed)
env_get() {
    local value
    value=$(sed -n "s/^$1=//p" "$2" 2>/dev/null | tail -n 1)
    value=${value%$'\r'}
    case "$value" in \'*\' | \"*\") value=${value:1:${#value}-2} ;; esac
    printf '%s' "$value"
}

# Set KEY=VALUE in an env file, appended if the key is missing
env_set() {
    if grep -q "^$1=" "$3"; then
        (umask 077 && K="$1" V="$2" awk 'index($0, ENVIRON["K"] "=") == 1 { print ENVIRON["K"] "=" ENVIRON["V"]; next } { print }' "$3" >"$3.tmp")
        cat "$3.tmp" >"$3" && rm -f "$3.tmp"
    else
        printf '%s=%s\n' "$1" "$2" >>"$3"
    fi
}

# Run a command as the owner of the install directory (a clone of a normal user stays usable for that user)
as_owner() {
    if [ "$OWNER" = root ]; then
        "$@"
    else
        runuser -u "$OWNER" -- env HOME="$(getent passwd "$OWNER" | cut -d: -f6)" "$@"
    fi
}

random_hex() { openssl rand -hex "$1"; }

generate_password() {
    local password
    while :; do
        password=$(openssl rand -base64 32 | tr -dc 'A-Za-z0-9' | cut -c1-16)
        if [[ $password =~ [A-Za-z] && $password =~ [0-9] && ${#password} -eq 16 ]]; then
            printf '%s' "$password"
            return
        fi
    done
}

detect_host() {
    local ip=""
    if command -v ip >/dev/null 2>&1; then
        # route lookup only, nothing is sent
        ip=$(ip -4 route get 192.0.2.1 2>/dev/null | sed -n 's/.* src \([0-9.]*\).*/\1/p' | head -n 1) || true
    fi
    if [ -z "$ip" ] && command -v hostname >/dev/null 2>&1; then
        ip=$(hostname -I 2>/dev/null | tr ' ' '\n' | grep -E '^[0-9.]+$' | grep -v '^127\.' | head -n 1) || true
    fi
    printf '%s' "${ip:-127.0.0.1}"
}

# Text for the replacement of a sed s#...#...# command
sed_escape() { printf '%s' "$1" | sed 's/[&#\\]/\\&/g'; }

# SQL string literal; a backslash is an escape character in MariaDB's default sql_mode
sql_quote() {
    local v=${1//\\/\\\\}
    printf "'%s'" "${v//\'/\'\'}"
}

# Loopback, private (RFC 1918) or CGNAT address: players outside this network cannot reach it
private_host() {
    [[ $1 == localhost || $1 =~ ^(127|10)\. || $1 =~ ^192\.168\. || $1 =~ ^172\.(1[6-9]|2[0-9]|3[01])\. ||
        $1 =~ ^100\.(6[4-9]|[7-9][0-9]|1[01][0-9]|12[0-7])\. ]]
}

# SQL from stdin as the hotel's database user (credentials stay inside the container)
db() {
    docker compose exec -T mariadb sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" exec mariadb -u"$MYSQL_USER" -N -B "$MYSQL_DATABASE"'
}

db_query() { printf '%s\n' "$1" | db || die "Database command failed: $1"; }

port_in_use() {
    command -v ss >/dev/null 2>&1 || return 1
    [ -n "$(ss -Hltn "sport = :$1" 2>/dev/null)" ]
}

kepler_running() {
    command -v docker >/dev/null 2>&1 && docker ps --format '{{.Names}}' 2>/dev/null | grep -qx 'kepler\|kepler-web'
}

# df column ($2: 1 = device, 4 = free MB) of the file system a path is (or will be) on
df_field() {
    local path=$1
    while [ ! -e "$path" ]; do path=$(dirname "$path"); done
    df -Pm "$path" | awk -v f="$2" 'NR == 2 { print $f }'
}

pkg_install() {
    if command -v apt-get >/dev/null 2>&1; then
        DEBIAN_FRONTEND=noninteractive apt-get update -qq && DEBIAN_FRONTEND=noninteractive apt-get install -y -qq "$@"
    elif command -v dnf >/dev/null 2>&1; then
        dnf install -y -q "$@"
    elif command -v yum >/dev/null 2>&1; then
        yum install -y -q "$@"
    elif command -v zypper >/dev/null 2>&1; then
        zypper --non-interactive install "$@"
    elif command -v pacman >/dev/null 2>&1; then
        pacman -Sy --noconfirm --needed "$@"
    else
        return 1
    fi
}

check_system() {
    step "Checking the system"
    [ "$(uname -s)" = Linux ] || die "This installer runs on Linux only. On Windows use WSL2 or the Docker steps in the README."
    local os="unknown Linux"
    # shellcheck disable=SC1091
    if [ -r /etc/os-release ]; then os=$(. /etc/os-release && printf '%s' "${PRETTY_NAME:-$ID}"); fi
    info "System: $os ($(uname -m))"
    case "$(uname -m)" in
        x86_64 | aarch64) ;;
        *) warn "Untested architecture $(uname -m); the Docker images may not be available for it." ;;
    esac

    local mem_mb
    mem_mb=$(awk '/^MemTotal:/ { print int($2 / 1024) }' /proc/meminfo)
    info "Memory: ${mem_mb} MB"
    if [ "$mem_mb" -lt 1500 ]; then
        warn "Less than 1.5 GB of memory: building the image may fail. Add swap or use a bigger machine."
    fi

    if [ "$YES" = 0 ] && ! (: </dev/tty) 2>/dev/null; then
        die "No terminal to ask questions on. Run again with --yes (and the options you need)."
    fi
    ok "Linux, $(nproc 2>/dev/null || echo '?') CPU(s)"
}

collect_settings() {
    step "Settings"
    if [ -f "$DIR/.env" ]; then
        info "Existing configuration found: $DIR/.env (kept as it is; edit it to change host, ports or name)."
        if [ -n "$HOST$WEB_PORT$HOTEL_NAME" ]; then
            warn "--host, --web-port and --hotel-name are ignored because .env exists."
        fi
        WEB_PORT=$(env_get BIND_PORT "$DIR/.env")
        WEB_PORT=${WEB_PORT:-8080}
        GAME_PORT=$(env_get SERVER_PORT "$DIR/.env")
        MUS_PORT=$(env_get MUS_PORT "$DIR/.env")
        if [ "$(env_get SITE_FILES_DIR "$DIR/.env")" != ./client ]; then CLIENT=0; fi
    else
        local detected
        detected=$(detect_host)
        if [ -z "$HOST" ] && [ "$YES" = 0 ] && private_host "$detected"; then
            info "$detected is a private address. For players outside this network, enter the public IP or domain."
        fi
        ask HOST "Public host name or IP of the hotel" "$detected"
        ask WEB_PORT "Website port" 8080
        ask HOTEL_NAME "Hotel name" Habbo
    fi

    local admin_given=$ADMIN_USER
    ask ADMIN_USER "Administrator name" admin
    ADMIN_USER_GIVEN=0
    if [ -n "$admin_given" ] || [ "$ADMIN_USER" != admin ]; then ADMIN_USER_GIVEN=1; fi
    if [ -f "$DIR/.env" ]; then
        # update: the administrator usually exists and keeps its password; a missing one gets a generated password
        ADMIN_EMAIL=${ADMIN_EMAIL:-admin@example.com}
    else
        ask ADMIN_PASSWORD "Administrator password (empty = generate one)" "" secret
        ask ADMIN_EMAIL "Administrator email" admin@example.com
    fi

    if [ "$CLIENT" = 1 ] && [ ! -d "$DIR/client" ] && [ "$YES" = 0 ]; then
        info "The client files (~1.3 GB) are original Habbo client assets from the third-party repository"
        info "$CLIENT_REPO (not part of Kepler)."
        confirm "Download them?" || CLIENT=0
    fi

    # Checks
    if [ -n "$HOST" ] && ! [[ $HOST =~ ^[A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?$ ]]; then
        die "Invalid host '$HOST': use a host name or an IPv4 address (no http://, no port)."
    fi
    if ! [[ $WEB_PORT =~ ^[0-9]+$ ]] || [ "$WEB_PORT" -lt 1 ] || [ "$WEB_PORT" -gt 65535 ]; then
        die "Invalid website port '$WEB_PORT'."
    fi
    case "$WEB_PORT" in 12309 | "$GAME_PORT" | "$MUS_PORT") die "Port $WEB_PORT is used by the game server; choose another --web-port." ;; esac
    if [[ $HOTEL_NAME == *"'"* || $HOTEL_NAME == *\\* || $HOTEL_NAME == *$'\n'* || ${#HOTEL_NAME} -gt 50 ]]; then
        die "Invalid hotel name: at most 50 characters, no single quote or backslash."
    fi
    local name_re='^[A-Za-z0-9=?!@:.,$+-]{1,16}$'
    if ! [[ $ADMIN_USER =~ $name_re ]] || [[ ${ADMIN_USER^^} == MOD-* ]]; then
        die "Invalid administrator name '$ADMIN_USER': 1-16 characters, letters, numbers and -+=?!@:.,\$ (not MOD-...)."
    fi
    if [ -n "$ADMIN_PASSWORD" ]; then
        if [ ${#ADMIN_PASSWORD} -lt 6 ] || [ ${#ADMIN_PASSWORD} -gt 32 ] || ! [[ $ADMIN_PASSWORD =~ [[:alpha:]] ]] ||
            ! [[ $ADMIN_PASSWORD =~ [^[:alpha:]] ]] || [ "${ADMIN_PASSWORD,,}" = "${ADMIN_USER,,}" ]; then
            die "Invalid administrator password: 6-32 characters, at least one letter and one number or special character, not the name."
        fi
    fi
    if ! [[ $ADMIN_EMAIL =~ ^[^@[:space:]]+@[^@[:space:]]+\.[A-Za-z]{2,}$ ]] || [ ${#ADMIN_EMAIL} -gt 48 ]; then
        die "Invalid administrator email '$ADMIN_EMAIL'."
    fi
    # the website only accepts real top-level domains
    case "${ADMIN_EMAIL,,}" in
        *.test | *.local | *.lan | *.localhost | *.invalid | *.example | *.internal | *.home | *.corp | *.localdomain)
            die "Invalid administrator email '$ADMIN_EMAIL': the website needs a real top-level domain (not .${ADMIN_EMAIL##*.})." ;;
    esac
    if [ -n "$HOST" ] && private_host "$HOST"; then
        warn "$HOST is a private address: only players in this network can reach the hotel. For a public hotel, give the public IP or domain with --host."
    fi

    info "Directory:      $DIR"
    [ -f "$DIR/.env" ] || info "Website:        http://$HOST:$WEB_PORT  (hotel name: $HOTEL_NAME)"
    info "Administrator:  $ADMIN_USER"
    if [ "$CLIENT" = 0 ]; then
        info "Client files:   not downloaded"
    elif [ -d "$DIR/client" ]; then
        info "Client files:   already in $DIR/client"
    else
        info "Client files:   download from $CLIENT_REPO"
    fi
    confirm "Continue?" || die "Cancelled."
}

check_resources() {
    local need_dir=300 need_docker=3000 docker_root=/var/lib/docker
    if [ "$CLIENT" = 1 ] && [ ! -d "$DIR/client" ]; then need_dir=$((need_dir + 2000)); fi
    if command -v docker >/dev/null 2>&1; then
        docker_root=$(docker info -f '{{.DockerRootDir}}' 2>/dev/null || echo /var/lib/docker)
    fi
    local dir_free docker_free
    dir_free=$(df_field "$DIR" 4)
    docker_free=$(df_field "$docker_root" 4)
    if [ "$(df_field "$DIR" 1)" = "$(df_field "$docker_root" 1)" ]; then
        need_dir=$((need_dir + need_docker))
        need_docker=0
    fi
    info "Free disk space: ${dir_free} MB for $DIR, ${docker_free} MB for Docker ($docker_root)"
    [ "$dir_free" -ge "$need_dir" ] || die "Not enough disk space for $DIR: ${need_dir} MB needed, ${dir_free} MB free."
    [ "$docker_free" -ge "$need_docker" ] || die "Not enough disk space for Docker images: ${need_docker} MB needed, ${docker_free} MB free."

    local port
    for port in "$WEB_PORT" "$GAME_PORT" "$MUS_PORT"; do
        if port_in_use "$port" && ! kepler_running; then
            die "Port $port is already in use. Find the program with: ss -ltnp 'sport = :$port'
       $(if [ "$port" = "$WEB_PORT" ]; then echo "Stop it or choose another website port with --web-port."; else echo "Stop it; the installer cannot move the game ports $GAME_PORT and $MUS_PORT."; fi)"
        fi
    done
    ok "Disk space and ports"
}

install_tools() {
    step "Installing the required tools"
    local missing=() tool
    for tool in git curl openssl; do
        command -v "$tool" >/dev/null 2>&1 || missing+=("$tool")
    done
    if [ ${#missing[@]} -eq 0 ]; then
        ok "git, curl and openssl are installed"
        return
    fi
    info "Installing: ${missing[*]}"
    pkg_install "${missing[@]}" ca-certificates || die "Could not install ${missing[*]}; install them with your package manager and run again."
    ok "Installed ${missing[*]}"
}

install_docker() {
    step "Docker"
    if ! command -v docker >/dev/null 2>&1; then
        info "Docker is not installed. It can be installed with Docker's official script (https://get.docker.com)."
        confirm "Install Docker Engine now?" || die "Docker is required. Install it (https://docs.docker.com/engine/install/) and run again."
        local script
        script=$(mktemp)
        curl -fsSL https://get.docker.com -o "$script" || { rm -f "$script"; die "Could not download https://get.docker.com"; }
        sh "$script" || { rm -f "$script"; die "The Docker installation failed (supported: Debian, Ubuntu, Fedora, CentOS/RHEL, ...). See https://docs.docker.com/engine/install/"; }
        rm -f "$script"
    fi

    if ! docker info >/dev/null 2>&1; then
        info "Starting the Docker service"
        if command -v systemctl >/dev/null 2>&1; then
            systemctl enable --now docker >/dev/null 2>&1 || true
        elif command -v service >/dev/null 2>&1; then
            service docker start >/dev/null 2>&1 || true
        fi
        local _
        for _ in $(seq 1 30); do
            docker info >/dev/null 2>&1 && break
            sleep 1
        done
        docker info >/dev/null 2>&1 || die "The Docker daemon is not running. Start it (systemctl start docker) and run again."
    fi

    if ! docker compose version >/dev/null 2>&1; then
        info "Installing the Docker Compose plugin"
        pkg_install docker-compose-plugin >/dev/null 2>&1 || pkg_install docker-compose-v2 >/dev/null 2>&1 || true
        docker compose version >/dev/null 2>&1 ||
            die "'docker compose' is missing. Install the Docker Compose plugin (https://docs.docker.com/compose/install/linux/) and run again."
    fi
    ok "$(docker --version), $(docker compose version --short 2>/dev/null || echo compose)"
}

repo_url() {
    case "$REPO" in
        *://* | /* | git@*) printf '%s' "$REPO" ;;
        *) printf 'https://github.com/%s.git' "$REPO" ;;
    esac
}

# An existing checkout is updated before anything else; if that changed the code, the updated installer takes over,
# so its migrations and fixes apply in this run
update_code() {
    if [ ! -f "$DIR/compose.yml" ] || [ ! -d "$DIR/.git" ] || ! command -v git >/dev/null 2>&1; then return 0; fi
    OWNER=$(stat -c %U "$DIR")
    if [ "$OWNER" = UNKNOWN ]; then OWNER=root; fi
    step "Updating the code in $DIR"
    if ! as_owner git -C "$DIR" rev-parse --abbrev-ref --symbolic-full-name '@{u}' >/dev/null 2>&1; then
        info "No upstream branch to update from; using the code as it is."
        return 0
    fi
    local before
    before=$(as_owner git -C "$DIR" rev-parse HEAD)
    if ! as_owner git -C "$DIR" pull --ff-only -q; then
        warn "Could not update the code (see the git message above); using the code as it is."
        return 0
    fi
    if [ "$(as_owner git -C "$DIR" rev-parse HEAD)" = "$before" ]; then
        ok "Already up to date"
        return 0
    fi
    ok "Code updated to $(as_owner git -C "$DIR" log -1 --format='%h %s')"
    if [ -z "${KEPLER_INSTALLER_REEXEC:-}" ] && [ -f "$DIR/install.sh" ]; then
        info "Restarting with the updated installer"
        export KEPLER_INSTALLER_REEXEC=1
        exec bash "$DIR/install.sh" "${ARGS[@]}" --dir "$DIR"
    fi
}

# MariaDB only takes the passwords from .env when it creates the volume, so a new .env would not match an old volume
check_database_volume() {
    if [ -f "$DIR/.env" ] || ! docker volume inspect kepler-mariadb >/dev/null 2>&1; then return 0; fi
    local other
    other=$(docker inspect -f '{{index .Config.Labels "com.docker.compose.project.working_dir"}}' kepler-mariadb 2>/dev/null) || other=""
    if [ -n "$other" ] && [ "$other" != "$DIR" ]; then
        die "Kepler is already installed in $other (container kepler-mariadb). The container and volume names are fixed,
       so there can be only one hotel per machine. Update that one with: sudo bash $other/install.sh"
    fi
    die "The database volume kepler-mariadb already exists, but $DIR/.env does not, and a new .env would not match it.
       Restore the old .env, or delete the database (ALL hotel data) with 'docker volume rm kepler-mariadb' and run again."
}

get_code() {
    step "Kepler code"
    if [ -f "$DIR/compose.yml" ] && [ -d "$DIR/.git" ]; then
        OWNER=$(stat -c %U "$DIR")
        if [ "$OWNER" = UNKNOWN ]; then OWNER=root; fi
        ok "Existing checkout: $DIR (owner: $OWNER), $(as_owner git -C "$DIR" log -1 --format='%h %s')"
    elif [ -e "$DIR" ] && [ -n "$(ls -A "$DIR" 2>/dev/null)" ]; then
        die "$DIR exists and is not a Kepler checkout. Choose another directory with --dir."
    else
        info "Cloning $(repo_url) (branch $BRANCH) into $DIR"
        mkdir -p "$(dirname "$DIR")"
        git clone -q --branch "$BRANCH" -- "$(repo_url)" "$DIR" || die "Could not clone $(repo_url) (branch $BRANCH)."
        ok "Cloned $(git -C "$DIR" log -1 --format='%h %s')"
    fi
    if ! grep -q SITE_FILES_DIR "$DIR/compose.yml"; then
        die "The code in $DIR is too old for this installer (compose.yml has no SITE_FILES_DIR). Use a newer branch."
    fi
}

write_env() {
    step "Configuration (.env)"
    cd "$DIR"
    if [ -f .env ]; then
        ok "Keeping the existing .env (passwords unchanged)"
        if grep -q '^MYSQL_PASSWORD=verysecret$\|^MARIADB_ROOT_PASSWORD=veryverysecret$' .env; then
            warn ".env still uses the example database passwords; see 'Deploying publicly' in the README."
        fi
        return
    fi
    local site="http://$HOST:$WEB_PORT" env_new=.env.new
    rm -f "$env_new"
    (umask 077 && cp .env.example "$env_new")
    env_set MYSQL_PASSWORD "$(random_hex 24)" "$env_new"
    env_set MARIADB_ROOT_PASSWORD "$(random_hex 24)" "$env_new"
    env_set BIND_PORT "$WEB_PORT" "$env_new"
    env_set SITE_PATH "$site" "$env_new"
    env_set STATIC_CONTENT_PATH "$site" "$env_new"
    env_set SITE_NAME "'$HOTEL_NAME'" "$env_new"
    env_set LOADER_GAME_IP "$HOST" "$env_new"
    env_set LOADER_MUS_IP "$HOST" "$env_new"
    env_set LOADER_DCR "$site/dcr/14.1_b8/habbo.dcr" "$env_new"
    env_set LOADER_EXTERNAL_VARIABLES "$site/gamedata/external_variables.txt" "$env_new"
    env_set LOADER_EXTERNAL_TEXTS "$site/gamedata/external_texts.txt" "$env_new"
    env_set SITE_FILES_DIR "$([ "$CLIENT" = 1 ] && echo ./client || echo ./tools/www)" "$env_new"
    chmod 600 "$env_new"
    chown "$OWNER" "$env_new"
    mv "$env_new" .env
    ok "Created $DIR/.env with new random database passwords (readable only by $OWNER)"
}

get_client() {
    step "Client files"
    cd "$DIR"
    local site_dir static
    site_dir=$(env_get SITE_FILES_DIR .env)
    if [ "$site_dir" != ./client ]; then
        info "Site directory: ${site_dir:-./tools/www} (from .env). Put the client files and web-gallery there yourself;"
        info "see 'Client files and web-gallery' in the README."
        return
    fi

    if [ -d client ]; then
        ok "Client files already in $DIR/client (not changed; delete the folder and run again to download them anew)"
    elif [ "$CLIENT" = 0 ]; then
        warn "--no-client: $DIR/client is empty. Copy the client files (dcr/, gamedata/, web-gallery/, c_images/, public/) into it."
        as_owner mkdir -p client
    else
        info "Downloading the client files from $CLIENT_REPO (~1.3 GB, this takes a while)."
        info "Notice: these are original Habbo client assets from a third-party repository, not part of Kepler."
        rm -rf client.tmp
        as_owner git clone -q --depth 1 --single-branch -- "$CLIENT_REPO" client.tmp ||
            { rm -rf client.tmp; die "Could not download the client files from $CLIENT_REPO. Run again to retry, or use --no-client."; }
        rm -rf client.tmp/.git # 0.5 GB of history the hotel does not need; the website would also serve it
        local file
        for file in dcr/14.1_b8/habbo.dcr gamedata/external_variables.txt gamedata/external_texts.txt web-gallery; do
            [ -e "client.tmp/$file" ] || { rm -rf client.tmp; die "$CLIENT_REPO has no $file; is it the right repository?"; }
        done
        # The client files point at http://localhost/ (port 80); use the website instead
        static=$(sed_escape "$(env_get STATIC_CONTENT_PATH .env)")
        as_owner sed -i -e "s#http://localhost/#$static/#g" \
            -e "s#^link\.format\.userpage=.*#link.format.userpage=$(sed_escape "$(env_get SITE_PATH .env)")/home/%ID%/id/#" \
            client.tmp/gamedata/external_variables.txt
        as_owner sed -i "s#http://localhost/#$static/#g" client.tmp/gamedata/external_texts.txt
        mv client.tmp client
        ok "Client files in $DIR/client"
    fi
    # the website's own images, scripts and styles (tools/www) belong into the site directory as well
    as_owner cp -R tools/www/. client/
}

wait_healthy() {
    local timeout=$1 deadline status container all
    local -A restarts=()
    shift
    deadline=$((SECONDS + timeout))
    # RestartCount counts the container's whole life; only restarts during this wait count
    for container in "$@"; do
        restarts[$container]=$(docker inspect -f '{{.RestartCount}}' "$container" 2>/dev/null || echo 0)
    done
    while :; do
        all=1
        for container in "$@"; do
            status=$(docker inspect -f '{{.RestartCount}} {{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "$container" 2>/dev/null || echo "0 missing")
            if [ $((${status%% *} - ${restarts[$container]})) -ge 3 ]; then show_failure "$container" "keeps restarting"; fi
            status=${status#* }
            case "$status" in
                healthy) ;;
                unhealthy | exited | dead | missing) show_failure "$container" "is $status" ;;
                *) all=0 ;;
            esac
        done
        if [ "$all" = 1 ]; then return 0; fi
        if [ "$SECONDS" -ge "$deadline" ]; then show_failure "$*" "did not become healthy within ${timeout}s"; fi
        sleep 5
    done
}

show_failure() {
    local services=${1//kepler-mariadb/mariadb}
    printf '\n' >&2
    # shellcheck disable=SC2086 # one or more service names
    docker compose logs --tail 30 $services >&2 2>/dev/null || true
    die "Container $1 $2. The last log lines are above; full logs: cd $DIR && docker compose logs $services"
}

start_hotel() {
    step "Building and starting the hotel"
    cd "$DIR"
    if docker volume inspect kepler-mariadb >/dev/null 2>&1; then EXISTING_DB=1; fi

    if [ "$EXISTING_DB" = 1 ]; then
        info "Existing database found: building the new image first, then backup, migrations and restart."
        docker compose build || die "Building the image failed (see above). The running hotel was not changed."
        docker compose up -d mariadb
        wait_healthy 180 kepler-mariadb
        local backup
        backup="backups/kepler-$(date +%Y%m%d-%H%M%S).sql"
        (umask 077 && mkdir -p backups) && chown "$OWNER" backups
        info "Backing up the database to $DIR/$backup"
        (umask 077 && docker compose exec -T mariadb sh -c \
            'MYSQL_PWD="$MYSQL_PASSWORD" exec mariadb-dump --single-transaction --no-tablespaces -u"$MYSQL_USER" "$MYSQL_DATABASE"' >"$backup") ||
            die "The database backup failed; nothing was changed."
        chown "$OWNER" "$backup"
        docker compose stop kepler kepler-web >/dev/null 2>&1 || true
        local version
        for version in $MIGRATIONS; do
            info "Applying tools/migrations/update.1.$version.sql"
            db <"tools/migrations/update.1.$version.sql" >/dev/null ||
                die "Migration update.1.$version.sql failed (see above); the game server and website are stopped.
       Fix the cause (see 'Upgrading' in the README), then run the installer again. Backup: $DIR/$backup"
        done
        docker compose up -d || die "Starting the hotel failed (see above)."
    else
        info "This takes several minutes the first time (Java build, database import)."
        docker compose up -d --build || die "Building or starting the hotel failed (see above). Logs: cd $DIR && docker compose logs"
    fi
    info "Waiting for the database, game server and website"
    wait_healthy 600 kepler-mariadb kepler kepler-web
    ok "All three services are running"
}

restore_registration() {
    if [ -n "$REG_RESTORE" ]; then
        printf '%s\n' "$REG_RESTORE" | db || warn "Could not restore the registration settings; check registration.captcha in the housekeeping."
        REG_RESTORE=""
    fi
    if [ -n "$REG_TMP" ]; then rm -rf "$REG_TMP"; REG_TMP=""; fi
}

create_admin() {
    step "Administrator account"
    cd "$DIR"
    local quoted_user count
    quoted_user=$(sql_quote "$ADMIN_USER")
    count=$(db_query "SELECT COUNT(*) FROM users WHERE username = $quoted_user;")
    if [ "$count" != 0 ]; then
        if [ "$EXISTING_DB" = 0 ]; then
            die "Someone registered $ADMIN_USER on the new hotel before the installer could; it got no rights.
       Delete that account (or choose another --admin-user) and run again."
        fi
        if [ -n "$ADMIN_PASSWORD" ]; then warn "The given administrator password was not used: $ADMIN_USER keeps its password."; fi
        if [ "$ADMIN_USER_GIVEN" = 1 ]; then
            db_query "UPDATE users SET \`rank\` = 7 WHERE username = $quoted_user;"
            ok "$ADMIN_USER already exists; made sure it has rank 7 (password unchanged)"
        else
            ok "$ADMIN_USER already exists (password unchanged)"
        fi
        return
    fi

    if [ -z "$ADMIN_PASSWORD" ]; then ADMIN_PASSWORD=$(generate_password); fi

    # Register through the website (same checks and password hashing as a player). The captcha cannot be solved by a
    # script, so it is switched off for this one registration and restored right after.
    local captcha disabled
    captcha=$(db_query "SELECT value FROM settings WHERE setting = 'registration.captcha';")
    disabled=$(db_query "SELECT value FROM settings WHERE setting = 'registration.disabled';")
    REG_RESTORE="UPDATE settings SET value = $(sql_quote "${captcha:-true}") WHERE setting = 'registration.captcha';
UPDATE settings SET value = $(sql_quote "${disabled:-false}") WHERE setting = 'registration.disabled';"
    trap restore_registration EXIT
    db_query "UPDATE settings SET value = 'false' WHERE setting IN ('registration.captcha', 'registration.disabled');"
    info "Until the administrator is registered (about a minute), the captcha (registration and forums) is off$(
        if [ "${disabled:-false}" = true ]; then printf ' and the disabled registration is open'; fi)."

    local url="http://127.0.0.1:$WEB_PORT" page="" _
    info "Waiting for the website to reload its settings (up to a minute)"
    for _ in $(seq 1 30); do
        page=$(curl -fsS --max-time 10 "$url/register" 2>/dev/null) || page=""
        if [[ $page == *bean.avatarName* && $page != *bean.captchaResponse* ]]; then break; fi
        page=""
        sleep 3
    done
    [ -n "$page" ] || die "The registration form at $url/register did not become available without captcha."

    local response errors
    REG_TMP=$(mktemp -d)
    printf '%s' "$ADMIN_PASSWORD" >"$REG_TMP/password"
    response=$(curl -sS --max-time 30 -o "$REG_TMP/page" -w '%{http_code} %{redirect_url}' \
        --data-urlencode "bean.avatarName=$ADMIN_USER" \
        --data-urlencode "password@$REG_TMP/password" \
        --data-urlencode "retypedPassword@$REG_TMP/password" \
        --data-urlencode "bean.email=$ADMIN_EMAIL" \
        --data-urlencode "bean.retypedEmail=$ADMIN_EMAIL" \
        --data-urlencode "bean.gender=M" \
        --data-urlencode "bean.day=1" --data-urlencode "bean.month=1" --data-urlencode "bean.year=1990" \
        --data-urlencode "bean.termsOfServiceSelection=true" \
        "$url/register") || response=error
    # only a redirect to /me means that this request created the account (a form with errors comes back as 200)
    if [[ $response != "302 "*/me ]]; then
        errors=$(sed -n 's/.*rounded-red">\([^<]*\)<.*/\1/p' "$REG_TMP/page" 2>/dev/null | sort -u | tr '\n' ' ')
        die "Registering $ADMIN_USER failed (HTTP ${response%% *}). ${errors:-Check: cd $DIR && docker compose logs kepler-web}
       Run the installer again with other values (for example --admin-user or --admin-email)."
    fi
    db_query "UPDATE users SET \`rank\` = 7 WHERE username = $quoted_user;"
    restore_registration
    trap - EXIT
    ADMIN_CREATED=1
    ok "Created $ADMIN_USER with rank 7 (administrator)"
}

firewall_hint() {
    step "Firewall"
    info "Players must reach these TCP ports on $(env_get LOADER_GAME_IP "$DIR/.env"):"
    info "  $WEB_PORT (website), $GAME_PORT (game), $MUS_PORT (MUS/camera). Never open the RCON port (12309)."
    info "The installer does not change the firewall. Docker publishes the ports itself (also past ufw);"
    info "a cloud firewall or security group must allow them."
    warn "The website is plain http://: passwords (also for the housekeeping) travel unencrypted. For a public hotel,
       put an HTTPS reverse proxy in front of it (README: 'Deploying publicly')."
    if private_host "$(env_get LOADER_GAME_IP "$DIR/.env")"; then
        warn "$(env_get LOADER_GAME_IP "$DIR/.env") is a private address: players outside this network cannot connect."
    fi
}

summary() {
    cd "$DIR"
    local site credentials=install-credentials.txt
    site=$(env_get SITE_PATH .env)
    local text
    text=$(
        cat <<EOF
Kepler hotel in $DIR

Website:        $site
Hotel client:   $site/client   (needs a browser with Shockwave)
Housekeeping:   $site/allseeingeye/hk
Administrator:  $ADMIN_USER
Password:       $(if [ "$ADMIN_CREATED" = 1 ]; then printf '%s' "$ADMIN_PASSWORD"; else printf 'unchanged'; fi)
Configuration:  $DIR/.env (database passwords, ports, URLs)

Commands (run in $DIR):
  Logs:       docker compose logs -f kepler kepler-web
  Stop:       docker compose stop
  Start:      docker compose up -d
  Update:     sudo bash $DIR/install.sh   (git pull, backup, migrations, rebuild; data and passwords stay)
  Uninstall:  docker compose down -v --rmi local && rm -rf $DIR   (deletes ALL hotel data)
EOF
    )
    if [ "$ADMIN_CREATED" = 1 ]; then
        (umask 077 && printf '%s\n\n' "$text" >>"$credentials") # appended: an earlier administrator's password stays
        chmod 600 "$credentials"
        chown "$OWNER" "$credentials"
    fi
    step "Done"
    printf '\n%s\n\n' "$text"
    if [ "$ADMIN_CREATED" = 1 ]; then
        printf '%sThe password is shown only now and stored in %s (chmod 600). Change it or delete the file.%s\n' \
            "$BOLD$YELLOW" "$DIR/$credentials" "$RESET"
    elif [ -f "$credentials" ]; then
        info "Administrator passwords from earlier runs are in $DIR/$credentials."
    fi
}

main() {
    umask 022
    setup_colors
    ARGS=("$@")
    parse_args "$@"

    if [ "$(id -u)" -ne 0 ]; then
        if [ -n "$SCRIPT_FILE" ] && [ -f "$SCRIPT_FILE" ] && command -v sudo >/dev/null 2>&1; then
            info "Root rights are needed (Docker, packages); restarting with sudo"
            exec sudo bash "$SCRIPT_FILE" "$@"
        fi
        die "Run the installer as root, e.g.: curl -fsSL https://raw.githubusercontent.com/VIONYT/Kepler/master/install.sh | sudo bash -s -- [your options]"
    fi

    if [ -z "$DIR" ]; then
        local script_dir=""
        if [ -n "$SCRIPT_FILE" ] && [ -f "$SCRIPT_FILE" ]; then script_dir=$(cd "$(dirname "$SCRIPT_FILE")" && pwd); fi
        if [ -n "$script_dir" ] && [ -f "$script_dir/compose.yml" ] && [ -d "$script_dir/Kepler-Web" ]; then
            DIR=$script_dir
        else
            DIR=/opt/kepler
        fi
    fi
    DIR=$(readlink -m "$DIR")

    printf '%sKepler one-click installer%s\n' "$BOLD" "$RESET"
    update_code
    check_system
    collect_settings
    check_resources
    install_tools
    install_docker
    check_database_volume
    get_code
    write_env
    get_client
    start_hotel
    create_admin
    firewall_hint
    summary
}

main "$@"
