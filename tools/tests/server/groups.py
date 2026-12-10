#!/usr/bin/env python3
"""Groups (v14 display only): favourite group badge on room entry (GROUP_BADGES 309, GROUP_MEMBERSHIP_UPDATE 310 with
owner/admin/member ranks, pending hidden), GET_GROUP_BADGES 230, GET_GROUP_INFO 231 -> GROUP_INFO 311, RCON
refreshgroupperms / refreshgroup / groupdeleted, stale favourite after deletion."""
import os, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'harness'))
from v14client import *

def ranks(pk):
    out = []
    for h, x in pk:
        if h == 310:
            r = Reader(x); out.append([r.int(), r.int(), r.int()][1:])
    return out

def badges(x):
    if x is None:
        return None
    r = Reader(x); n = r.int()
    return {r.int(): r.string() for _ in range(n)}

def all_badges(pk):
    return [badges(x) for h, x in pk if h == 309]

db = DB_PREFIX + 'groups'
create_db(db)
a = create_user(db, 'alice', 'tA')
b = create_user(db, 'bob', 'tB')
c = create_user(db, 'carol', 'tC')
room = create_flat(db, a, 'Alices room')
sql(db, f"INSERT INTO groups_details (id, name, description, owner_id, room_id, badge) VALUES (1, 'Alice Group', 'desc', {a}, {room}, 'b0503Xs09114s05013s05015'), (2, 'Bob Group', 'd2', 999, 0, 'b0101Xs01')")
sql(db, f"INSERT INTO groups_memberships (user_id, group_id, member_rank, is_pending) VALUES ({c}, 1, '2', 0), ({b}, 2, '1', 1)")
sql(db, f"UPDATE users SET favourite_group = 1 WHERE id IN ({a}, {c}); UPDATE users SET favourite_group = 2 WHERE id = {b}")
sql(db, "REPLACE INTO settings (setting, value) VALUES ('max.connections.per.ip', '10')")

with Server(db) as srv:
    A = V14Client().connect(port=srv.port); A.login_sso('tA')
    B = V14Client().connect(port=srv.port); B.login_sso('tB')
    C = V14Client().connect(port=srv.port); C.login_sso('tC')
    pa = A.enter_flat(room)
    check('alice enters: GROUP_BADGES with her group', badges(find(pa, 309)) == {1: 'b0503Xs09114s05013s05015'}, all_badges(pa))
    pb = B.enter_flat(room)
    check('bob sees alice as owner (client rank 1), himself hidden (pending)', ranks(pb) == [[1, 1], [-1, -1]], ranks(pb))
    A.recv_all(1.0)
    pc = C.enter_flat(room)
    check('carol sees alice owner + herself admin, bob pending -> none', sorted(ranks(pc)) == [[1, 1], [1, 2]], ranks(pc))
    pa2 = A.recv_all(1.0)
    check('alice sees carol as admin', [1, 2] in ranks(pa2), ranks(pa2))
    B.recv_all(1.0)
    B.send(230); pk = B.recv_all(1.0)
    check('GET_GROUP_BADGES from a non-member returns group 1 badge', badges(find(pk, 309)) == {1: 'b0503Xs09114s05013s05015'}, all_badges(pk))
    B.send(231, body(1)); bd = find(B.recv_all(1.0), 311)
    info = None
    if bd is not None:
        r = Reader(bd); info = (r.int(), r.string(), r.string(), r.int(), r.string())
    check('GROUP_INFO of group 1', info == (1, 'Alice Group', 'desc', room, 'Alices room'), info)
    B.send(231, body(2)); check('GROUP_INFO of a group not in the room: nothing', find(B.recv_all(1.0), 311) is None)
    # bob accepted into group 2
    sql(db, f"UPDATE groups_memberships SET is_pending = 0 WHERE user_id = {b}")
    rcon(srv.rcon_port, 'refreshgroupperms', userId=b)
    pk = A.recv_all(1.5)
    check('refreshgroupperms: bob shows group 2 as member', {2: 'b0101Xs01'} in all_badges(pk) and [2, 3] in ranks(pk), (all_badges(pk), ranks(pk)))
    # carol demoted
    sql(db, f"UPDATE groups_memberships SET member_rank = '1' WHERE user_id = {c}")
    rcon(srv.rcon_port, 'refreshgroupperms', userId=c)
    pk = A.recv_all(1.5)
    check('refreshgroupperms: carol demoted to member', [1, 3] in ranks(pk), ranks(pk))
    # badge changed
    sql(db, "UPDATE groups_details SET badge = 'b0202Xs02' WHERE id = 1")
    rcon(srv.rcon_port, 'refreshgroup', groupId=1)
    pk = B.recv_all(1.5)
    check('refreshgroup: new badge', {1: 'b0202Xs02'} in all_badges(pk), all_badges(pk))
    # deleted
    sql(db, "DELETE FROM groups_details WHERE id = 1; DELETE FROM groups_memberships WHERE group_id = 1")
    rcon(srv.rcon_port, 'groupdeleted', groupId=1)
    pk = B.recv_all(1.5)
    check('groupdeleted: alice and carol hidden', ranks(pk).count([-1, -1]) == 2, ranks(pk))
    A.recv_all(1.0); A.send(230); pk = A.recv_all(1.0)
    check('GET_GROUP_BADGES after delete: only group 2', badges(find(pk, 309)) == {2: 'b0101Xs01'}, all_badges(pk))
    D = V14Client().connect(port=srv.port); create_user(db, 'alice', 'tA2'); D.login_sso('tA2')
    pd = D.enter_flat(room)
    check('relogin with stale favourite enters the room', find(pd, 69) is not None, summary(pd))
    for x in (A, B, C, D):
        x.close()
    check('error.log empty', srv.error_log() == '', srv.error_log())
done()
