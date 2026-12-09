#!/usr/bin/env python3
"""Migrations: tools/kepler.sql of the last upstream state before the feature ports (commit e572db7) plus every
tools/migrations/update.*.sql added since then, applied twice (idempotent), must give the same tables, columns, keys
and rows as a fresh import of tools/kepler.sql. Skipped (exit 77) without git history."""
import os, re, subprocess, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from v14client import *

BASE = 'e572db7'
git = lambda *a: subprocess.run(['git', '-C', REPO] + list(a), capture_output=True)
base_sql = git('show', BASE + ':tools/kepler.sql')
if base_sql.returncode:
    print('SKIP: commit %s not available (no git checkout or shallow clone)' % BASE)
    sys.exit(77)
old = set(git('ls-tree', '--name-only', BASE, 'tools/migrations/').stdout.decode().split())
new = sorted((f for f in os.listdir(os.path.join(REPO, 'tools/migrations')) if 'tools/migrations/' + f not in old),
             key=lambda f: [int(x) for x in re.findall(r'\d+', f)])
print('migrations since %s: %s' % (BASE, ', '.join(new)))
check('there are migrations to test', bool(new))

mig, fresh = DB_PREFIX + 'migrations_old', DB_PREFIX + 'migrations_fresh'
create_db(mig, schema=os.devnull)
import_sql(mig, base_sql.stdout)
for _ in range(2):
    for f in new:
        try:
            import_sql(mig, open(os.path.join(REPO, 'tools/migrations', f), 'rb').read())
        except subprocess.CalledProcessError as e:
            check('%s applies cleanly' % f, False, e)
create_db(fresh)

def dump(db):
    out = {}
    for t in sql(db, 'SHOW TABLES').split():
        ddl = sql(db, 'SHOW CREATE TABLE `%s`' % t).split('\t', 1)[1]
        out[t] = (re.sub(r' AUTO_INCREMENT=\d+', '', ddl), sorted(sql(db, 'SELECT * FROM `%s`' % t).splitlines()))
    return out

a, b = dump(mig), dump(fresh)
check('same tables', sorted(a) == sorted(b), (sorted(set(a) - set(b)), sorted(set(b) - set(a))))
for t in sorted(set(a) & set(b)):
    if a[t][0] != b[t][0]:
        check('table %s: same definition' % t, False, '\nmigrated: %s\nfresh:    %s' % (a[t][0], b[t][0]))
    if a[t][1] != b[t][1]:
        check('table %s: same rows' % t, False, (sorted(set(a[t][1]) ^ set(b[t][1]))[:5]))
check('all %d tables have the same definition and rows' % len(b), not FAILS)
done()
