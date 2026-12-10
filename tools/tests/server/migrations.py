#!/usr/bin/env python3
"""Migrations: tools/kepler.sql of the last upstream state before the feature ports (commit e572db7) plus every
tools/migrations/update.*.sql added since then and update.1.5.sql (upstream pet food, never in upstream's kepler.sql),
applied twice (idempotent), must give the same tables, columns, keys and rows as a fresh import of tools/kepler.sql.
update.1.9 (unique keys) must fail on existing duplicates without deleting anything; update.1.10 starts
users.last_login at last_online; update.1.11 removes the doubled rows of the old dump (recycler_rewards,
games_player_spawns, rank_fuserights), adds keys and fails without changes on rows that share a key but differ.
tools/kepler.sql must have every change folded into its table definitions (no appended ALTER TABLE, UPDATE,
INSERT IGNORE or "-- ==== update." sections after the dump). Skipped (exit 77) without git history, except the
kepler.sql check."""
import os, re, subprocess, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from v14client import *

# a fresh hotel imports only tools/kepler.sql: schema changes go into its CREATE TABLEs, not appended ALTERs
schema = open(os.path.join(REPO, 'tools/kepler.sql')).read()
stray = [l for l in schema.splitlines() if 'ALTER TABLE' in l.upper()
         and not re.fullmatch(r'/\*!40000 ALTER TABLE `\w+` (DIS|EN)ABLE KEYS \*/;', l)]
check('kepler.sql has no ALTER TABLE besides DISABLE/ENABLE KEYS', not stray, stray[:5])
check('kepler.sql has no appended "-- ==== update." sections', '-- ==== update.' not in schema)
check('kepler.sql has no UPDATE or INSERT IGNORE statements',
      not re.search(r'^\s*(UPDATE\s|INSERT\s+IGNORE)', schema, re.M | re.I))
check('kepler.sql ends with the dump footer (nothing appended)',
      schema.rstrip().endswith('/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;'))

BASE = 'e572db7'
git = lambda *a: subprocess.run(['git', '-C', REPO] + list(a), capture_output=True)
base_sql = git('show', BASE + ':tools/kepler.sql')
if base_sql.returncode:
    if FAILS:
        done()
    print('SKIP: commit %s not available (no git checkout or shallow clone)' % BASE)
    sys.exit(77)
old = set(git('ls-tree', '--name-only', BASE, 'tools/migrations/').stdout.decode().split())
new = sorted((f for f in os.listdir(os.path.join(REPO, 'tools/migrations')) if 'tools/migrations/' + f not in old),
             key=lambda f: [int(x) for x in re.findall(r'\d+', f)])
check('there are migrations to test', bool(new))
new.insert(0, 'update.1.5.sql')  # upstream 2024, folded into kepler.sql here (upstream never did)
print('migrations since %s (plus update.1.5.sql): %s' % (BASE, ', '.join(new)))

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

# update.1.11: the old dump has every recycler reward, BattleBall spawn and fuseright twice, one copy stays
counts = lambda db: [sql(db, 'SELECT COUNT(*) FROM `%s`' % t).strip()
                     for t in ('recycler_rewards', 'games_player_spawns', 'rank_fuserights')]
check('1.11 leaves 3 recycler rewards, 120 spawns, 24 fuserights', counts(mig) == ['3', '120', '24'], counts(mig))
check('1.11 adds the keys', 'PRIMARY KEY (`id`)' in sql(mig, 'SHOW CREATE TABLE recycler_rewards')
      and 'UNIQUE KEY `type_map_id_team_id_x_y`' in sql(mig, 'SHOW CREATE TABLE games_player_spawns')
      and 'PRIMARY KEY (`fuseright`)' in sql(mig, 'SHOW CREATE TABLE rank_fuserights'))
mig111 = open(os.path.join(REPO, 'tools/migrations/update.1.11.sql'), 'rb').read()
before = dump(mig)
import_sql(mig, mig111)
check('1.11 again changes nothing', dump(mig) == before)

# update.1.9 on a hotel that already has duplicates: fails, deletes nothing
dup = DB_PREFIX + 'migrations_dup'
create_db(dup, schema=os.devnull)
import_sql(dup, base_sql.stdout)
for f in new[:new.index('update.1.9.sql')]:
    import_sql(dup, open(os.path.join(REPO, 'tools/migrations', f), 'rb').read())
sql(dup, "INSERT INTO users (username, password, birthday, email) VALUES ('Twin', 'x', '', ''), ('twin', 'x', '', '')")
before = dump(dup)
mig19 = open(os.path.join(REPO, 'tools/migrations/update.1.9.sql'), 'rb').read()
try:
    import_sql(dup, mig19)
    check('1.9 fails on duplicate usernames (case-insensitive)', False)
except subprocess.CalledProcessError:
    check('1.9 fails on duplicate usernames (case-insensitive)', True)
check('1.9 with duplicate usernames changed nothing', dump(dup) == before)
precheck = re.search(rb'--   (SELECT username.*;)', mig19).group(1).decode()
check('pre-check query in 1.9 finds the duplicate', 'Twin' in sql(dup, precheck) or 'twin' in sql(dup, precheck), sql(dup, precheck))
sql(dup, "UPDATE users SET username = 'twin2' WHERE username = 'twin' AND BINARY username = 'twin'")
sql(dup, "INSERT INTO vouchers_history (voucher_code, user_id) VALUES ('V', 1), ('V', 1)")
try:
    import_sql(dup, mig19)
    check('1.9 fails on duplicate vouchers_history rows', False)
except subprocess.CalledProcessError:
    check('1.9 fails on duplicate vouchers_history rows', True)
check('duplicate vouchers_history rows kept', sql(dup, "SELECT COUNT(*) FROM vouchers_history").strip() == '2')
sql(dup, "DELETE FROM vouchers_history LIMIT 1")
import_sql(dup, mig19)
check('1.9 applies after cleaning up', 'voucher_code_user_id' in sql(dup, 'SHOW CREATE TABLE vouchers_history')
      and 'UNIQUE KEY `username`' in sql(dup, 'SHOW CREATE TABLE users'))

# update.1.10 starts users.last_login at last_online, so existing login streaks continue
sql(dup, "UPDATE users SET last_online = 1234567 WHERE username = 'twin2'")
import_sql(dup, open(os.path.join(REPO, 'tools/migrations/update.1.10.sql'), 'rb').read())
check('1.10 initialises last_login from last_online',
      sql(dup, "SELECT last_login FROM users WHERE username = 'twin2'").strip() == '1234567')

# update.1.11 on the old (doubled) data with a reward that differs from the one with the same id: fails, changes nothing
check('old data has every row twice', counts(dup) == ['6', '240', '48'], counts(dup))
def conflict_111(name, *setup):
    """update.1.11 must fail on this conflict and leave the DB exactly as it was"""
    for q in setup:
        sql(dup, q)
    before = dump(dup)
    try:
        import_sql(dup, mig111)
        check('1.11 fails on ' + name, False)
    except subprocess.CalledProcessError:
        check('1.11 fails on ' + name, True)
    check('1.11 with %s changed nothing' % name, dump(dup) == before)

conflict_111('a conflicting recycler reward', "INSERT INTO recycler_rewards VALUES (1, 'rclr_chair', 25, 3600, 1800)")
precheck = re.search(rb'--   (SELECT \* FROM recycler_rewards.*;)', mig111).group(1).decode()
check('pre-check query in 1.11 finds the conflict', '\t25\t' in sql(dup, precheck), sql(dup, precheck))
sql(dup, "DELETE FROM recycler_rewards WHERE item_cost = 25")
conflict_111('a spawn tile with another rotation', "INSERT INTO games_player_spawns VALUES ('battleball', 5, 0, 22, 14, 2)")
sql(dup, "DELETE FROM games_player_spawns WHERE map_id = 5 AND team_id = 0 AND x = 22 AND y = 14 AND rotation = 2")
conflict_111('a fuseright differing only in case', "INSERT INTO rank_fuserights VALUES (1, 'DEFAULT')")
sql(dup, "DELETE FROM rank_fuserights WHERE BINARY fuseright = 'DEFAULT'")
conflict_111('copies differing in an own column', "ALTER TABLE recycler_rewards ADD note varchar(20)",
             "UPDATE recycler_rewards SET note = 'keep-me' WHERE id = 1 LIMIT 1")
sql(dup, "ALTER TABLE recycler_rewards DROP COLUMN note")
# a hotel with its own AUTO_INCREMENT column (copies removed by hand) must not trip over a second one
sql(dup, "ALTER TABLE games_player_spawns ADD own_id int NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST")
sql(dup, "DELETE b FROM games_player_spawns a JOIN games_player_spawns b ON a.own_id < b.own_id AND a.type = b.type"
         " AND a.map_id = b.map_id AND a.team_id = b.team_id AND a.x = b.x AND a.y = b.y")
import_sql(dup, mig111)
check('1.11 applies after cleaning up', counts(dup) == ['3', '120', '24'], counts(dup))
done()
