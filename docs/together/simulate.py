"""Plays the sync rules of FORMAT.md with two pretend apps, two devices each, offline times and lost answers. python3 simulate.py [runs]"""
import json, os, random, sys
import jsonschema
here = os.path.dirname(os.path.abspath(__file__))
V = jsonschema.Draft202012Validator(json.load(open(here + "/schema.json")))
T = "2027-01-01T12:00:00Z"

class Cloud:
    """An app's hidden copy, kept as facts that only grow: that is what a three-way merge of independent records comes to."""
    def __init__(s): s.facts = {}; s.n = 0
class Device:
    def __init__(s, app, cloud, shared): s.app, s.cloud, s.shared = app, cloud, shared; s.facts = {}; s.n = 0; s.dirty = False; s.other = None
    def put(s, k, v): s.facts[k] = v; s.dirty = True
    def own_sync(s):
        for k, v in s.cloud.facts.items():
            if k not in s.facts or v[0] > s.facts[k][0]: s.facts[k] = v
        if any(s.cloud.facts.get(k) != v for k, v in s.facts.items()): s.cloud.facts = dict(s.facts); s.cloud.n += 1
        s.n = s.cloud.n; s.dirty = False
    def of(s, kind): return {k[1]: v[1] for k, v in s.facts.items() if k[0] == kind and v[1] is not None}
    def file(s):
        f = {"format": "social-link-lifora", "version": 1, "app": s.app, "pair": "p", "state": "on", "basis": s.n, "written": T,
             "requests": sorted(s.of("ask").values(), key=lambda r: (r["at"], r["id"])), "answers": sorted(s.of("answer").values(), key=lambda a: a["id"])}
        if s.app == "social-link": f["people"] = [{"id": "c", "name": "Arun"}]
        else: f["tasks"] = [{"id": i, "title": i, "people": ["c"], "date": "2027-01-%02d" % (1 + len(t["done"])), "done": False, "tick": True} for i, t in sorted(s.of("task").items())]
        return f
    def sync(s, clock, lost):
        s.own_sync()
        name = "lifora" if s.app == "social-link" else "social-link"
        s.other = json.loads(s.shared[name]) if name in s.shared else None
        if s.other:
            V.validate(s.other)
            if s.app == "lifora": s.carry_out(clock)
            else:
                for a in s.other["answers"]:
                    if a["id"] in s.of("ask"): s.put(("ask", a["id"]), (clock, None))
            if s.dirty: s.own_sync()
        f = s.file(); V.validate(f); now = json.loads(s.shared[s.app]) if s.app in s.shared else None
        same = lambda x: {k: v for k, v in x.items() if k not in ("basis", "written")}
        if not lost and (now is None or same(now) != same(f)): s.shared[s.app] = json.dumps(f); return True
        return False
    def carry_out(s, clock):
        seen = s.of("seen"); there = {r["id"] for r in s.other["requests"]}
        for r in s.other["requests"]:
            if r["id"] in seen: ok = seen[r["id"]]
            else:
                t = s.of("task").get(r["of"]); ok = bool(t) and r["date"] == "2027-01-%02d" % (1 + len(t["done"]))
                if ok: s.put(("task", r["of"]), (clock, {"done": t["done"] + [r["id"]]}))
                s.put(("seen", r["id"]), (clock, ok))
            if r["id"] not in s.of("answer"): s.put(("answer", r["id"]), (clock, {"id": r["id"], "ok": ok, **({} if ok else {"why": "moved"})}))
        for a in s.of("answer"):
            if a not in there: s.put(("answer", a), (clock, None))

def run(seed):
    R = random.Random(seed); shared = {}; sl, li = Cloud(), Cloud()
    S = [Device("social-link", sl, shared) for _ in range(2)]; L = [Device("lifora", li, shared) for _ in range(2)]
    L[0].put(("task", "t1"), (0, {"done": []})); L[0].put(("task", "t2"), (0, {"done": []}))
    clock = 0; asked = {}
    for _ in range(60):
        clock += 1; d = R.choice(S + L)
        if d.app == "social-link" and d.other and d.other["tasks"] and R.random() < .35:
            t = R.choice(d.other["tasks"]); rid = f"r{clock:03}"
            waiting = any(a["of"] == t["id"] for a in d.of("ask").values())
            if not waiting: asked[rid] = t["id"]; d.put(("ask", rid), (clock, {"id": rid, "at": "2027-01-01T12:%02d:%02dZ" % divmod(clock, 60), "do": "tick", "of": t["id"], "date": t["date"]}))
        elif R.random() < .8: d.sync(clock, R.random() < .2)
    wrote = 0
    for round in range(12):
        wrote = 0
        for d in S + L: clock += 1; wrote += d.sync(clock, False)
    assert wrote == 0, "never gets quiet"
    assert not S[0].of("ask") and not L[0].of("answer"), "a request is stuck"
    seen = L[0].of("seen"); assert set(seen) == set(asked), "a request was lost"
    done = [x for t in L[0].of("task").values() for x in t["done"]]
    assert sorted(done) == sorted(r for r, ok in seen.items() if ok) and len(done) == len(set(done)), "carried out twice, or never"
    return len(asked), len(done)
for n in ("from-social-link", "from-lifora"): V.validate(json.load(open(f"{here}/examples/{n}.json")))
runs = int(sys.argv[1]) if len(sys.argv) > 1 else 300
r = [run(i) for i in range(runs)]
print(f"{runs} runs passed: {sum(a for a, _ in r)} ticks sent, {sum(b for _, b in r)} carried out once each, the rest answered 'moved'")
