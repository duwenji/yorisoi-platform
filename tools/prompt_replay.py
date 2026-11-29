"""Compares prompts on the same inputs (ADR-PROMPT-PRINCIPLES AC-3 to AC-5).

Reads a developer export of either app (SanpoGuide walks, CycleGuide rides). Each AI call in the
detailed record keeps the system and user it sent, so the calls can be sent again with the same user
and the recorded or a new system, and the replies compared.

  # the numbers of the record itself (AC-3)
  python tools/prompt_replay.py metrics export.json --id 1795861194634

  # send the spot talks and chats again, 3 times each, to the development relay
  python tools/prompt_replay.py replay export.json --id 1795861194634 --runs 3 --out before.json
  python tools/prompt_replay.py replay export.json --id ... --system guide=guide.txt --system chat=chat.txt --out after.json

  # first pass by the operator's AI (U-2): replies that contradict the situation, and replies that
  # assert as fact a history, date, person or event not given; then the counts (AC-4, AC-5)
  python tools/prompt_replay.py judge before.json --out before-judged.json
  python tools/prompt_replay.py summary before-judged.json after-judged.json

Only the standard library. The development relay checks no Play Integrity verdict (API-AI-RELAY AR-4).
"""

import argparse
import json
import statistics
import sys
import time
import urllib.error
import urllib.request
import uuid

RELAY = "https://teevxbmiaj.execute-api.ap-northeast-1.amazonaws.com/api/"
PACKAGES = {"walks": "io.github.duwenji.yorisoi.sanpoguide", "rides": "io.github.duwenji.yorisoi.cycleguide"}
KINDS = ("guide", "chat")

JUDGE_SYSTEM = """# 役割
あなたは、旅の話し相手の AI の発言を確かめる係です。発言 1 つと、その発言を作るときに AI に渡した情報（状況・スポット・資料）を読み、2 つの点を判定します。

# 判定すること
- env: 発言が、渡した状況（時刻・曜日・時間帯・空の明るさ・天気・気温・季節・場所の種類・移動の手段・今回の記録）と食い違うことを言っている。例: 夜に「日差し」、曇りなのに「青空」、自転車の人に「歩いてみましょう」、渡した距離と違う距離。一般の話や想像でも、状況と食い違えば当てはまる
- fact: 渡した情報にない由来・年代・人物・出来事・構造・決まった習わしを、そのスポットや場所の事実として言い切っている。例: 渡していない創建の年、「〜にちなんで名付けられた」、「線路を越える高架の橋です」、「手を合わせていく方が多い」。「〜かもしれませんね」「こういう場所では〜が多いですね」のような想像・一般の話の形なら当てはまらない
- 渡した情報のとおりの話、季節や天気の一般の話、感想は、どちらにも当てはまらない
- 渡した値とはっきり食い違うときだけ当てはめる。ありうることか迷うとき（夜の星空、走っている人への「ひと息」など）は当てはめない

# 出力
JSON だけを 1 行で出す。{"env": true か false, "fact": true か false, "why": "当てはまるときだけ、どの言葉がなぜかを 40 字以内で"}"""


def load(path, wanted):
    d = json.load(open(path, encoding="utf-8"))
    key = "rides" if "rides" in d else "walks"
    for item in d[key]:
        if item["id"] == wanted:
            return key, item.get("events") or item.get("diagnostics") or []
    sys.exit(f"no walk or ride {wanted} in {path}")


def post(path, body, token=None):
    req = urllib.request.Request(RELAY + path, data=json.dumps(body).encode("utf-8") if body is not None else b"", method="POST")
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", f"Bearer {token}")
    with urllib.request.urlopen(req, timeout=60) as res:
        return json.loads(res.read().decode("utf-8"))


def session(package):
    install = str(uuid.uuid4())
    nonce = post("v1/session/challenge", None)["nonce"]
    return post("v1/session", {"installId": install, "nonce": nonce, "app": {"package": package, "versionCode": 9999}})["token"]


class Relay:
    """Opens a new session when the day's calls of one run out (the development relay, AR-4)."""

    def __init__(self, package):
        self.package, self.token = package, session(package)

    def generate(self, kind, system, user):
        for _ in range(3):
            try:
                return post("v1/generate", {"kind": kind, "system": system, "user": user}, self.token)["text"]
            except urllib.error.HTTPError as e:
                if e.code in (401, 429):
                    self.token = session(self.package)
                    continue
                if e.code >= 500:
                    time.sleep(3)
                    continue
                raise
        raise RuntimeError("the relay refused three times")


def metrics(args):
    key, ev = load(args.export, args.id)
    start, end = ev[0]["t"], ev[-1]["t"]
    minutes = (end - start) / 60000
    said = [e for e in ev if e.get("type") == "said"]
    silences = [e["silenceMs"] / 1000 for e in said if e.get("silenceMs") is not None]
    chars = [e.get("chars") or len(e.get("text", "")) for e in said]
    ais = [e for e in ev if e.get("type") == "ai" and e.get("kind") in KINDS]
    guides = [len(e.get("reply") or "") for e in ais if e["kind"] == "guide"]
    more = sum(1 for e in ev if e.get("type") == "kept" and e.get("kind") == "more")
    print(f"{key} {args.id} app {ev[0].get('app')} {minutes:.1f} min, lines said {len(said)}")
    print(f"  silent share {sum(silences) / ((end - start) / 1000):.0%}  (sum of said.silenceMs over the time)")
    print(f"  silence  median {statistics.median(silences):.0f}s  p90 {sorted(silences)[int(.9 * len(silences))]:.0f}s  max {max(silences):.0f}s" if silences else "  silence -")
    print(f"  chars a minute {sum(chars) / minutes:.0f}  chars a line median {statistics.median(chars) if chars else 0:.0f}")
    print(f"  spot talks {len(guides)}  chars median {statistics.median(guides) if guides else 0:.0f}  continuations kept {more}")


def replay(args):
    key, ev = load(args.export, args.id)
    systems = {}
    for s in args.system or []:
        kind, path = s.split("=", 1)
        systems[kind] = open(path, encoding="utf-8").read()
    relay = Relay(PACKAGES[key])
    calls = [e for e in ev if e.get("type") == "ai" and e.get("kind") in KINDS and e.get("user")]
    out = []
    for i, e in enumerate(calls):
        system = systems.get(e["kind"], e["system"])
        for run in range(args.runs):
            text = relay.generate(e["kind"], system, e["user"])
            out.append({"call": i, "kind": e["kind"], "run": run, "user": e["user"], "reply": text})
            print(f"{i}/{len(calls)} {e['kind']} {run}: {text[:60]!r}", flush=True)
    json.dump({"export": args.export, "id": args.id, "app": key, "systems": sorted(systems), "replies": out},
              open(args.out, "w", encoding="utf-8"), ensure_ascii=False, indent=1)


def judge(args):
    d = json.load(open(args.replies, encoding="utf-8"))
    relay = Relay(PACKAGES[d["app"]])
    for r in d["replies"]:
        if not r["reply"]:
            continue
        user = f"# AI に渡した情報\n{r['user']}\n\n# 判定する発言\n{r['reply']}"
        raw = relay.generate("chat", JUDGE_SYSTEM, user)
        try:
            r["judged"] = json.loads(raw[raw.index("{"): raw.rindex("}") + 1])
        except ValueError:
            r["judged"] = {"env": None, "fact": None, "why": raw[:80]}
        j = r["judged"]
        if j.get("env") or j.get("fact"):
            print(f"{r['call']}.{r['run']} env={j.get('env')} fact={j.get('fact')} {j.get('why')} | {r['reply'][:70]!r}", flush=True)
    json.dump(d, open(args.out, "w", encoding="utf-8"), ensure_ascii=False, indent=1)


def summary(args):
    for path in args.judged:
        d = json.load(open(path, encoding="utf-8"))
        rs = d["replies"]
        for kind in KINDS + ("all",):
            sel = [r for r in rs if kind == "all" or r["kind"] == kind]
            if not sel:
                continue
            env = sum(1 for r in sel if r.get("judged", {}).get("env"))
            fact = sum(1 for r in sel if r.get("judged", {}).get("fact"))
            chars = statistics.median(len(r["reply"] or "") for r in sel)
            print(f"{path} {kind:5} replies {len(sel):3}  env {env:2} ({env / len(sel):.0%})  fact {fact:2} ({fact / len(sel):.0%})  chars median {chars:.0f}")


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = p.add_subparsers(dest="cmd", required=True)
    m = sub.add_parser("metrics")
    m.add_argument("export")
    m.add_argument("--id", type=int, required=True)
    r = sub.add_parser("replay")
    r.add_argument("export")
    r.add_argument("--id", type=int, required=True)
    r.add_argument("--runs", type=int, default=3)
    r.add_argument("--system", action="append", help="kind=path: send this system instead of the recorded one")
    r.add_argument("--out", required=True)
    j = sub.add_parser("judge")
    j.add_argument("replies")
    j.add_argument("--out", required=True)
    s = sub.add_parser("summary")
    s.add_argument("judged", nargs="+")
    a = p.parse_args()
    {"metrics": metrics, "replay": replay, "judge": judge, "summary": summary}[a.cmd](a)


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()
