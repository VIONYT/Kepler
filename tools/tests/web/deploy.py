#!/usr/bin/env python3
"""Deployment settings: session cookie Secure only with an https site.path; compose.yml / dev.compose.yml do not pass
the MariaDB root password to kepler/kepler-web; dev kepler-web rebuilds on the shared build files. The compose checks
need the docker CLI with the compose plugin (no daemon) and are skipped without it."""
import json, os, shutil, subprocess, sys, tempfile
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from webclient import *

DB = DB_PREFIX + 'web_deploy'
create_db(DB)
for site, secure in (('https://hotel.test', True), ('http://hotel.test', False)):
    with WebServer(DB, extra_env={'SITE_PATH': site}) as ws:
        sc = WebClient(ws.port).get('/').headers.get('Set-Cookie', '')
        check('cookie Secure=%s with %s' % (secure, site), ('secure' in sc.lower()) == secure
              and 'HTTPSESSID' in sc and 'samesite=lax' in sc.lower(), sc)
        check('no web errors (%s)' % site, ws.error_log().strip() == '', ws.error_log()[-500:])

if not shutil.which('docker') or subprocess.run(['docker', 'compose', 'version'], capture_output=True).returncode:
    print('SKIP compose checks: docker compose CLI not available')
    done()
cdir = tempfile.mkdtemp(dir=run_root())  # compose needs a .env next to the files
for f in ('compose.yml', 'dev.compose.yml', 'Dockerfile'):
    shutil.copy(os.path.join(REPO, f), cdir)
open(os.path.join(cdir, '.env'), 'w').write(open(os.path.join(REPO, '.env.example')).read()
                                            .replace('MARIADB_ROOT_PASSWORD=veryverysecret', 'MARIADB_ROOT_PASSWORD=rootpw'))
for f in ('compose.yml', 'dev.compose.yml'):
    cfg = json.loads(subprocess.run(['docker', 'compose', '-f', f, 'config', '--format', 'json'], cwd=cdir,
                                    capture_output=True, text=True, check=True).stdout)['services']
    for svc in ('kepler', 'kepler-web'):
        check('%s %s: no root password' % (f, svc), cfg[svc]['environment'].get('MARIADB_ROOT_PASSWORD') == '',
              cfg[svc]['environment'].get('MARIADB_ROOT_PASSWORD'))
    check('%s mariadb keeps root password' % f, cfg['mariadb']['environment'].get('MARIADB_ROOT_PASSWORD') == 'rootpw')
    if f == 'dev.compose.yml':
        web = {os.path.relpath(w['path'], cdir) for w in cfg['kepler-web']['develop']['watch'] if w['action'] == 'rebuild'}
        need = {'Kepler-Server/build.gradle', 'settings.gradle', 'gradle', 'gradlew'}
        check('dev kepler-web rebuilds on shared build files', need <= web, need - web)
done()
