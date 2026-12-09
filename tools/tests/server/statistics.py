#!/usr/bin/env python3
"""Player statistics + game history: finished games from games_played_history in the lobby INSTANCELIST after a restart
(OBSERVEINSTANCE shows the players), new games get new ids and are saved, online_time on logout, battleball_games_won
(draw: nobody, win: the scoring team)."""
import json, os, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from v14client import *

db = DB_PREFIX + 'statistics'

def instancelist(pk):
    hs = [x for h, x in pk if h == 232]
    if not hs:
        return [], [], []
    r = Reader(hs[-1])
    created = [(r.int(), r.string(), r.int(), r.string(), r.int()) for _ in range(r.int())]
    started = [(r.int(), r.string(), r.string(), r.int()) for _ in range(r.int())]
    finished = [(r.int(), r.string(), r.string(), r.int()) for _ in range(r.int())]
    return created, started, finished

def play(win):
    tag = 'win' if win else 'draw'
    create_db(db)
    a = create_user(db, 'alice', 'tA1', tickets=50)
    b = create_user(db, 'bob', 'tB1', tickets=50)
    team = json.dumps({"teamCount": 2, "players": [{"score": 42, "teamId": 0, "userId": a}, {"score": 7, "teamId": 1, "userId": b}]})
    sql(db, "INSERT INTO games_played_history (game_name, game_creator, game_type, map_id, winning_team, winning_team_score, extra_data, team_data) "
            "VALUES ('Old game', %d, 'BATTLEBALL', 5, 0, 42, '1,2,3', '%s')" % (a, team))
    sql(db, "INSERT INTO settings (setting, value) VALUES ('battleball.preparing.game.seconds','1'),('battleball.game.lifetime.seconds','%d')"
        % (9 if win else 6))
    with Server(db) as srv:
        ca = V14Client().connect(port=srv.port); ca.login_sso('tA1')
        cb = V14Client().connect(port=srv.port); cb.login_sso('tB1')
        ca.enter_public_room(66); cb.enter_public_room(66)
        ca.send(159); created, started, finished = instancelist(ca.recv_all())
        check('%s: history game listed as finished' % tag, len(finished) == 1 and finished[0][1:3] == ('Old game', 'alice'), finished)
        old_id = finished[0][0] if finished else -1
        ca.send(160, body(old_id)); gi = find(ca.recv_all(), 233)
        check('%s: OBSERVEINSTANCE shows alice and bob' % tag, gi is not None and b'alice' in gi and b'bob' in gi, gi)
        # alice creates (team 0), bob joins team 1
        ca.send(163, body(4, 'fieldType', False, 5, 'numTeams', False, 2, 'allowedPowerups', True, '1,2', 'name', True, 'New game'))
        created, _, _ = instancelist(ca.recv_all())
        gid = created[0][0] if created else old_id
        check('%s: new game gets a new id' % tag, created and gid != old_id, created)
        cb.send(165, body(gid, 1)); cb.recv_all()
        ca.send(170); time.sleep(0.5)
        if win:  # alice walks over tiles to score
            for c in (ca, cb):
                c.send(2, b'A' + vl64(-1)); c.recv_all(0.3, 0.5)
                for h in (60, 61, 62, 63, 64):
                    c.send(h)
            for c in (ca, cb):
                c.recv_all(0.3, 1)
            time.sleep(1.5)
            for x, y in [(20, 12), (18, 12), (16, 12), (18, 10), (20, 10), (16, 10)]:
                ca.send(171, body(2, x, y)); ca.recv_all(0.9, 0.9)
            time.sleep(5)
        else:  # nobody scores -> draw
            for c in (ca, cb):
                c.enter_public_room(-1)
            time.sleep(10)
        ca.recv_all(); cb.recv_all()
        rows = sql(db, "SELECT game_name, team_data FROM games_played_history ORDER BY id")
        check('%s: finished game saved with team data' % tag, 'New game' in rows and '"userId":%d' % b in rows, rows)
        ca.close(); time.sleep(1); cb.close(); time.sleep(2)
        stats = [l.split('\t') for l in sql(db, "SELECT user_id, online_time, battleball_games_won FROM users_statistics ORDER BY user_id").strip().splitlines()]
        check('%s: online_time saved on logout' % tag, len(stats) == 2 and all(int(r[1]) >= 10 for r in stats), stats)
        check('%s: battleball_games_won' % tag, [r[2] for r in stats] == (['1', '0'] if win else ['0', '0']), stats)
        check('%s: error.log empty' % tag, srv.error_log() == '', srv.error_log())

play(False)
play(True)
with Server(db) as srv:  # restart: both games are listed again
    create_user(db, 'alice', 'tA2')
    ca = V14Client().connect(port=srv.port); ca.login_sso('tA2'); ca.enter_public_room(66)
    ca.send(159); _, _, finished = instancelist(ca.recv_all())
    check('after restart: old and new game listed', [f[1] for f in finished] == ['Old game', 'New game'], finished)
    ca.close(); time.sleep(1)
    check('restart: error.log empty', srv.error_log() == '', srv.error_log())
done()
