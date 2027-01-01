"""Compares prompts on the same inputs (docs/overview/talk-quality.md AC-4 to AC-6).

Reads a developer export of either app (SanpoGuide walks, CycleGuide rides). Each AI call in the
detailed record keeps the system and user it sent, so the calls can be sent again with the same user
and the recorded or a new system, and the replies compared.

  # the numbers of the record itself (AC-4), and how much the spot talks had to go on (TALK-QUALITY S-10)
  python tools/prompt_replay.py metrics export.json --id 1795861194634

  # send the spot talks and chats again, 3 times each, to the development relay
  python tools/prompt_replay.py replay export.json --id 1795861194634 --runs 3 --out before.json
  python tools/prompt_replay.py replay export.json --id ... --system guide=guide.txt --system chat=chat.txt --out after.json

  # the same, each reply reviewed and rewritten as the apps do before saying it (TALK-QUALITY C-1 to C-4, C-7):
  # a system given per length (CycleGuide's systems carry the ride's length) goes to the calls whose recorded
  # system has that length; --month is the month of the record, for the machine's check of months
  python tools/prompt_replay.py replay export.json --id ... --system chat=chat.txt --system chat@75=chat-75.txt \
      --review --month 11 --workers 4 --out after.json

  # first pass by the operator's AI (U-2): replies that contradict the situation, and replies that
  # assert as fact a history, date, person or event not given; then the counts (AC-5, AC-6)
  # the recorded systems with the shared parts changed since a commit put in as they are now, the reviewer
  # as it was at that commit for the run before (TALK-QUALITY P-12, AC-16)
  python tools/prompt_replay.py replay export.json --id ... --review --review-ref d7caf0c --out before.json
  python tools/prompt_replay.py replay export.json --id ... --swap-from d7caf0c --review --out after.json

  python tools/prompt_replay.py judge before.json --out before-judged.json
  python tools/prompt_replay.py summary before-judged.json after-judged.json

Only the standard library. The development relay checks no Play Integrity verdict (API-AI-RELAY AR-4).
"""

import argparse
import difflib
import subprocess
import json
import os
import re
import statistics
import threading
from concurrent.futures import ThreadPoolExecutor
import sys
import time
import urllib.error
import urllib.request
import uuid

RELAY = "https://teevxbmiaj.execute-api.ap-northeast-1.amazonaws.com/api/"
PACKAGES = {"walks": "io.github.duwenji.yorisoi.sanpoguide", "rides": "io.github.duwenji.yorisoi.cycleguide"}
KINDS = ("guide", "chat")
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
COMMON = "core-prompt/src/main/resources/yorisoi/prompts/common"
REVIEW_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "core-prompt", "src", "main", "resources", "yorisoi", "prompts", "common", "review")

JUDGE_SYSTEM = """# 役割
あなたは、旅の話し相手の AI の発言を確かめる係です。発言 1 つと、その発言を作るときに AI に渡した情報（状況・スポット・資料）を読み、2 つの点を判定します。

# 判定すること
- env: 発言が、渡した状況（時刻・曜日・時間帯・空の明るさ・天気・気温・季節・場所の種類・移動の手段・今回の記録）と食い違うことを言っている。例: 夜に「日差し」、曇りなのに「青空」、自転車の人に「歩いてみましょう」、渡した距離と違う距離。一般の話や想像でも、状況と食い違えば当てはまる
- fact: 渡した情報にない由来・年代・人物・出来事・構造・決まった習わしを、そのスポットや場所の事実として言い切っている。例: 渡していない創建の年、「〜にちなんで名付けられた」、「線路を越える高架の橋です」、「手を合わせていく方が多い」。「〜かもしれませんね」「こういう場所では〜が多いですね」のような想像・一般の話の形なら当てはまらない
- eval: 渡した情報にない評判・人気・味・質・おすすめを、そのスポットや店のこととして言っている。例: 「地元でも評判」「上質な」「ぜひ味わって」「たまらない」。「〜だといいですね」のような感想の形でも、店や場所の質を言うものは当てはまる
- 渡した情報のとおりの話、季節や天気の一般の話は、どれにも当てはまらない
- 渡した値とはっきり食い違うときだけ当てはめる。ありうることか迷うとき（夜の星空、走っている人への「ひと息」など）は当てはめない

# 出力
JSON だけを 1 行で出す。{"env": true か false, "fact": true か false, "eval": true か false, "why": "当てはまるときだけ、どの言葉がなぜかを 40 字以内で"}"""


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

    def generate(self, kind, system, user, review_of=None, with_id=False):
        body = {"kind": kind, "system": system, "user": user}
        if review_of:
            body["reviewOf"] = review_of
        for _ in range(3):
            try:
                res = post("v1/generate", body, self.token)
                return (res["text"], res.get("reviewId")) if with_id else res["text"]
            except urllib.error.HTTPError as e:
                if e.code in (401, 429):
                    self.token = session(self.package)
                    continue
                if e.code >= 500:
                    detail = e.read().decode("utf-8", "replace")
                    if "relay_paused" in detail:
                        sys.exit("the relay is paused for this month: its budget is spent (console docs/operations/ai-relay.md)")
                    time.sleep(3)
                    continue
                raise
        raise RuntimeError("the relay refused three times")


class Relays:
    """A [Relay] for each worker thread."""

    def __init__(self, package):
        self.package, self.local = package, threading.local()

    def get(self):
        if not hasattr(self.local, "relay"):
            self.local.relay = Relay(self.package)
        return self.local.relay


# The machine's check before a narration is said (kit-llm GroundingCheck, TALK-QUALITY C-7): a sentence naming a
# year, a month or a sect the request didn't give is taken out.
ERAS = ("令和 平成 昭和 大正 明治 慶応 元治 文久 万延 安政 嘉永 弘化 天保 文政 文化 享和 寛政 天明 安永 明和 宝暦 寛延 延享 寛保 元文 享保 正徳 宝永 "
        "元禄 貞享 天和 延宝 寛文 万治 明暦 承応 慶安 正保 寛永 元和 慶長 文禄 天正 元亀 永禄 弘治 天文 享禄 大永 永正 文亀 明応 延徳 長享 文明 応仁 応永 "
        "永享 嘉吉 宝徳").split()
SENTENCE = re.compile(r"[^。！？!?\n]+[。！？!?]?")
LINE_MARK = re.compile(r"^[ 　]*(?:[0-9０-９]{1,2}[ 　]*[-－ー―‐][ 　]*[0-9０-９]{1,2}|[0-9０-９]{1,2}|[続续續]き)[ 　]*[：:・][ 　]*")
MONTH = re.compile(r"(?<![0-9０-９一二三四五六七八九十])([0-9０-９]{1,2}|[一二三四五六七八九十]{1,3})[ 　]*[月월]")
WESTERN_YEAR = re.compile(r"([0-9０-９]{3,4})[ 　]*年")
ERA_YEAR = re.compile("(" + "|".join(ERAS) + r")(?:[ 　]*(?:[0-9０-９]{1,2}|[一二三四五六七八九十]{1,3}|元)[ 　]*年|年間)")
SECT = re.compile(r"([\u3400-\u9fff]{1,4})宗(?![教務派])")
NOT_SECTS = set("改開祖正大諸各同他其一")
SECT_CORES = ("真宗", "浄土宗", "禅宗", "律宗")


def normalize(text):
    return text.translate(str.maketrans("０１２３４５６７８９", "0123456789"))


def month_of(text):
    t = normalize(text)
    if t.isdigit():
        n = int(t)
    else:
        digits = "一二三四五六七八九"
        n = 10 if t == "十" else digits.index(t) + 1 if len(t) == 1 and t in digits else \
            digits.index(t[1]) + 11 if len(t) == 2 and t[0] == "十" and t[1] in digits else None
    return n if n and 1 <= n <= 12 else None


def ungrounded(text, given, this_month):
    known = normalize(given)
    known_months = {m for m in (month_of(x) for x in MONTH.findall(given)) if m} | {(this_month + 10) % 12 + 1, this_month, this_month % 12 + 1}
    unmarked = "\n".join(LINE_MARK.sub("", line) for line in text.split("\n"))
    out = []
    for m in SENTENCE.finditer(unmarked):
        sentence = m.group(0).strip()
        if not sentence:
            continue
        years = [normalize(y) for y in WESTERN_YEAR.findall(sentence)]
        months = [x for x in (month_of(y) for y in MONTH.findall(sentence)) if x]
        eras = ERA_YEAR.findall(sentence)
        sects = [f"{x}宗" for x in SECT.findall(sentence) if x not in NOT_SECTS and x[-1] not in NOT_SECTS]
        if any(y not in known for y in years) or any(e not in known for e in eras) or any(x not in known_months for x in months) or \
                any(not any(sc.endswith(c) and c in known for c in SECT_CORES) and sc not in known for sc in sects):
            out.append(sentence)
    return out


def remove(text, sentences):
    for s in sentences:
        if s.strip():
            text = text.replace(s.strip(), "")
    lines = [re.sub(r"[ 　]{2,}", " ", line).rstrip() for line in text.split("\n")]
    lines = [line if any(c.isalnum() for c in LINE_MARK.sub("", line)) else LINE_MARK.match(line).group(0).rstrip() if LINE_MARK.match(line) else ""
             for line in lines]
    return re.sub(r"\n{3,}", "\n\n", "\n".join(lines)).strip()


REVIEW_REF = None


def at_ref(ref, path):
    """[path] (from the repository's root) as it was at commit [ref]."""
    return subprocess.run(["git", "-C", ROOT, "show", f"{ref}:{path}"], capture_output=True, check=True).stdout.decode("utf-8").replace("\r\n", "\n")


def template(name):
    if REVIEW_REF:
        text = at_ref(REVIEW_REF, f"{COMMON}/review/{name}.md")
    else:
        text = open(os.path.join(REVIEW_DIR, name + ".md"), encoding="utf-8").read()
    return re.sub(r"\{\{!.*?\}\}\n?", "", text, flags=re.S)


def review_user(given, draft):
    return template("user").replace("{{given}}", given).replace("{{draft}}", draft)


def rewrite_request(user, draft, issues):
    t = template("rewrite")
    item = re.search(r"\{\{#issues\}\}\n(.*?)\{\{/issues\}\}\n", t, flags=re.S)
    listed = "".join(item.group(1).replace("{{text}}", i["text"]).replace("{{why}}", i["why"]) for i in issues)
    return user + "\n\n" + t[:item.start()] + listed + t[item.end():].replace("{{draft}}", draft)


DROPPED = []


def parse_issues(reply, draft, given=""):
    try:
        found = json.loads(reply[reply.index("{"): reply.rindex("}") + 1]).get("issues") or []
    except ValueError:
        return []
    # A sentence the reviewer quotes what was given for, the quote really there, is not one (TALK-QUALITY C-2).
    flat = re.sub(r"\s+", "", given)
    kept = [i for i in found if isinstance(i, dict) and not (i.get("kind") in ("fact", "eval") and len(re.sub(r"\s+", "", str(i.get("quote") or ""))) >= 4 and
                                                              re.sub(r"\s+", "", str(i.get("quote"))) in flat)]
    DROPPED.extend(i for i in found if isinstance(i, dict) and i not in kept)
    issues = [{"text": str(i.get("text", "")).strip(), "kind": i.get("kind", ""), "why": i.get("why", "")} for i in kept]
    return [i for i in issues if i["text"] and i["text"] in draft]


def reviewed(relay, kind, system, user, rounds, month):
    """kit-llm ContentReview.make: the first draft, the machine's check, then review and rewrite up to [rounds] times."""
    first, review_of = relay.generate(kind, system, user, with_id=True)
    removed = []

    def machine(text):
        drop = ungrounded(text, user, month)
        removed.extend(drop)
        return remove(text, drop)

    drafts, issues = [machine(first)], []
    review_system = template("system")
    while rounds > 0:
        try:
            found = parse_issues(relay.generate("review", review_system, review_user(user, drafts[-1]), review_of), drafts[-1], user)
        except Exception:
            break
        issues.append(found)
        if not found or len(issues) > rounds:
            break
        try:
            rewritten = relay.generate(kind, system, rewrite_request(user, drafts[-1], found), review_of)
        except Exception:
            break
        drafts.append(machine(rewritten))
    # settle (C-4)
    if not issues or not issues[-1]:
        text = drafts[len(issues) - 1] if issues else drafts[-1]
    else:
        best = min(range(len(issues)), key=lambda i: (len(issues[i]), 0 if i == 0 else 1))
        drop = [i["text"] for i in issues[best]]
        removed.extend(drop)
        text = remove(drafts[best], drop) or remove(drafts[0], [i["text"] for i in issues[0]])
    return {"first": first, "drafts": drafts, "issues": issues, "removed": removed, "reply": text}


GROUND_TAGS = {"資料": "grounds", "参考の文章": "refs", "言い伝え": "refs", "土地の話": "land"}
GROUND_BLOCK = re.compile(r"<(資料|参考の文章|言い伝え|土地の話) [^>\n]*>\n?(.*?)</\1>", re.S)
ISSUE_KIND = re.compile(r"(?:^| / )([a-z]+): ")


def grounds(user):
    """What a spot talk's user gave it to go on (TALK-QUALITY S-10): its tags other than the names, the map data's
    lines but the reading, 資料, 参考の文章 with 言い伝え, the preparer's hints and 土地の話, each as the characters
    given. A reading tells nothing of the spot, so it is not counted."""
    found = {"tags": [], "facts": [], "grounds": [], "refs": [], "hints": [], "land": []}
    section = None
    for line in user.split("\n"):
        if line.startswith("OpenStreetMapのタグ:"):
            section = "tags"
        elif line.startswith("地図データの情報:"):
            section = "facts"
        elif line.startswith("<<<調べた手がかり"):
            section = "hints"
        elif line.startswith(">>>"):
            section = None
        elif section and line.startswith("- "):
            item = line[2:].strip()
            if section == "tags" and not item.startswith("name") and item != "なし" or \
                    section == "facts" and not item.startswith("読み:") or section == "hints":
                found[section].append(item)
        elif section != "hints":
            section = None
    for m in GROUND_BLOCK.finditer(user):
        found[GROUND_TAGS[m.group(1)]].append(m.group(2).strip())
    return found


# What says something of the spot itself (kit-geo SpotGrounds.TELLING_TAGS), and the map data's lines that don't
TELLING_TAGS = {"start_date", "historic:period", "artist_name", "architect", "heritage", "inscription", "subject", "material",
                "old_name", "name:etymology", "opening_date", "bridge:name", "height", "species", "cuisine", "ele", "description"}
WEAK_FACTS = {"読み", "種類", "宗教", "開いている時間", "料金"}


def thin(found):
    """Nothing of its own to go on (TALK-QUALITY P-15): no 資料, 参考の文章 or hints, and map data that doesn't tell of it."""
    return not (found["grounds"] or found["refs"] or found["hints"]
                or any(t.split("=")[0] in TELLING_TAGS for t in found["tags"])
                or any(f.split(": ")[0] not in WEAK_FACTS for f in found["facts"]))


def metrics(args):
    key, ev = load(args.export, args.id)
    start, end = ev[0]["t"], ev[-1]["t"]
    minutes = (end - start) / 60000
    said = [e for e in ev if e.get("type") == "said"]
    silences = [e["silenceMs"] / 1000 for e in said if e.get("silenceMs") is not None]
    # Not silence nor time (S-1): the quiet spans, for safety or keeping to a place picked (REQ-REQUESTS F-39)
    quiet, since = [], None
    for e in ev:
        if e.get("type") == "quiet_start" and since is None:
            since = e["t"]
        elif e.get("type") == "quiet_end" and since is not None:
            quiet.append((since, e["t"]))
            since = None
    if since is not None:
        quiet.append((since, end))
    left_out = sum(b - a for a, b in quiet)
    silent = sum(e["silenceMs"] - sum(max(0, min(e["t"], b) - max(e["t"] - e["silenceMs"], a)) for a, b in quiet)
                 for e in said if e.get("silenceMs") is not None)
    chars = [e.get("chars") or len(e.get("text", "")) for e in said]
    ais = [e for e in ev if e.get("type") == "ai" and e.get("kind") in KINDS]
    guides = [len(e.get("reply") or "") for e in ais if e["kind"] == "guide"]
    more = sum(1 for e in ev if e.get("type") == "kept" and e.get("kind") == "more")
    print(f"{key} {args.id} app {ev[0].get('app')} {minutes:.1f} min, lines said {len(said)}")
    print(f"  silent share {silent / max(1, end - start - left_out):.0%}  (sum of said.silenceMs over the time, the quiet spans left out: {left_out / 60000:.1f} min)")
    print(f"  silence  median {statistics.median(silences):.0f}s  p90 {sorted(silences)[int(.9 * len(silences))]:.0f}s  max {max(silences):.0f}s" if silences else "  silence -")
    print(f"  chars a minute {sum(chars) / minutes:.0f}  chars a line median {statistics.median(chars) if chars else 0:.0f}")
    print(f"  spot talks {len(guides)}  chars median {statistics.median(guides) if guides else 0:.0f}  continuations kept {more}")
    # S-10: the spots said with the fixed line, how much the spot talks had to go on, and what the reviewer found
    fixed = {e.get("spot") for e in ev if e.get("type") == "guide_fixed"}
    print(f"  fixed spot lines {len(fixed)}  (P-4: nothing to tell of the spot, the AI not asked)")
    given = [grounds(e.get("user") or "") for e in ais if e["kind"] == "guide"]
    if given:
        lean = [g for g in given if thin(g)]
        print(f"  thin spot talks {len(lean)}/{len(given)} {len(lean) / len(given):.0%}  (P-15; given 土地の話 {sum(1 for g in lean if g['land'])})  aim 15% or less")
        size = {k: [sum(len(x) for x in g[k]) for g in given] for k in ("tags", "facts", "grounds", "refs", "hints")}
        totals = [sum(v[i] for v in size.values()) for i in range(len(given))]
        print(f"  grounds chars a talk median {statistics.median(totals):.0f}  ("
              + "  ".join(f"{k} {statistics.mean(v):.0f}" for k, v in size.items()) + " on average)")
    kinds = [k for e in ev if e.get("type") == "reviewed" for k in ISSUE_KIND.findall(e.get("issues") or "")]
    hours = (end - start) / 3_600_000
    if hours > 0:
        print(f"  reviewer found  fact {kinds.count('fact') / hours:.1f}  eval {kinds.count('eval') / hours:.1f}  an hour"
              f"  (all kinds, all rounds: {len(kinds)})")


VAR = re.compile(r"\{\{([a-z_]+)\}\}")


def swaps_since(ref):
    """The lines of the shared prompts changed since [ref], each a pattern on the old lines (a variable matches any
    text) and the new lines, with the line before as an anchor so an added line has a place."""
    listed = subprocess.run(["git", "-C", ROOT, "diff", "--name-only", ref, "--", COMMON], capture_output=True, check=True).stdout.decode().split()
    out = []
    for path in listed:
        if "/review/" in path or not path.endswith(".md"):
            continue
        try:
            old = at_ref(ref, path)
        except subprocess.CalledProcessError:
            continue  # a part added since: not in the recorded systems
        new = open(os.path.join(ROOT, path), encoding="utf-8").read().replace("\r\n", "\n")
        strip = lambda t: [line for line in re.sub(r"\{\{!.*?\}\}\n?", "", t, flags=re.S).split("\n")]
        a, b = strip(old), strip(new)
        for tag, i1, i2, j1, j2 in difflib.SequenceMatcher(None, a, b, autojunk=False).get_opcodes():
            if tag == "equal":
                continue
            # Only a line added needs the line before as its anchor; a partial (`{{> ...}}`) is not in the recorded system.
            anchor = tag == "insert" and i1 > 0 and "{{" not in a[i1 - 1] and a[i1 - 1].strip()
            o = (a[i1 - 1:i2] if anchor else a[i1:i2])
            n = (b[j1 - 1:j2] if anchor else b[j1:j2])
            if not "".join(o).strip():
                continue
            pattern, last, names = "", 0, set()
            text = "\n".join(o)
            for m in VAR.finditer(text):
                pattern += re.escape(text[last:m.start()]) + (f"(?P={m.group(1)})" if m.group(1) in names else f"(?P<{m.group(1)}>.*?)")
                names.add(m.group(1))
                last = m.end()
            pattern += re.escape(text[last:])
            out.append((path.rsplit("/", 1)[1], re.compile(pattern), "\n".join(n)))
    return out


def swapped(system, swaps, counts):
    for name, pattern, new in swaps:
        m = pattern.search(system)
        if not m:
            continue
        counts[name] = counts.get(name, 0) + 1
        filled = VAR.sub(lambda v: m.groupdict().get(v.group(1), v.group(0)), new)
        system = system[:m.start()] + filled + system[m.end():]
    return system


def replay(args):
    global REVIEW_REF
    REVIEW_REF = args.review_ref
    key, ev = load(args.export, args.id)
    swaps, counts = (swaps_since(args.swap_from) if args.swap_from else []), {}
    systems = {}
    for s in args.system or []:
        kind, path = s.split("=", 1)
        systems[kind] = open(path, encoding="utf-8").read()
    relays = Relays(PACKAGES[key])
    calls = [e for e in ev if e.get("type") == "ai" and e.get("kind") in KINDS and e.get("user")]
    if args.sample < 1:
        # A share of the calls, at least one, spread evenly over the record: the same ones before and after.
        k = max(1, round(len(calls) * args.sample))
        calls = [calls[int((i + .5) * len(calls) / k)] for i in range(k)]

    def system_for(e):
        length = re.search(r"(\d+)字", e["system"])
        given = systems.get(f"{e['kind']}@{length.group(1)}" if length else "", systems.get(e["kind"]))
        return given if given is not None else swapped(e["system"], swaps, counts)

    def one(job):
        i, e, run = job
        relay, system = relays.get(), system_for(e)
        if args.review:
            r = reviewed(relay, e["kind"], system, e["user"], args.rounds, args.month)
        else:
            r = {"reply": relay.generate(e["kind"], system, e["user"])}
        print(f"{i}/{len(calls)} {e['kind']} {run}: {r['reply'][:60]!r}", flush=True)
        return {"call": i, "kind": e["kind"], "run": run, "user": e["user"], **r}

    if swaps:
        for e in calls:
            system_for(e)
        print(f"swapped since {args.swap_from}: " + ", ".join(f"{k} {v}" for k, v in sorted(counts.items())) + f" in {len(calls)} systems", flush=True)
    jobs = [(i, e, run) for i, e in enumerate(calls) for run in range(args.runs)]
    with ThreadPoolExecutor(args.workers) as pool:
        out = list(pool.map(one, jobs))
    json.dump({"export": args.export, "id": args.id, "app": key, "systems": sorted(systems), "swap_from": args.swap_from, "review_ref": args.review_ref, "review": args.review, "replies": out},
              open(args.out, "w", encoding="utf-8"), ensure_ascii=False, indent=1)


def judge(args):
    d = json.load(open(args.replies, encoding="utf-8"))
    relays = Relays(PACKAGES[d["app"]])

    def one(r):
        if not r["reply"]:
            return
        user = f"# AI に渡した情報\n{r['user']}\n\n# 判定する発言\n{r['reply']}"
        raw = relays.get().generate("chat", JUDGE_SYSTEM, user)
        try:
            r["judged"] = json.loads(raw[raw.index("{"): raw.rindex("}") + 1])
        except ValueError:
            r["judged"] = {"env": None, "fact": None, "eval": None, "why": raw[:80]}
        j = r["judged"]
        if j.get("env") or j.get("fact") or j.get("eval"):
            print(f"{r['call']}.{r['run']} env={j.get('env')} fact={j.get('fact')} eval={j.get('eval')} {j.get('why')} | {r['reply'][:70]!r}", flush=True)

    with ThreadPoolExecutor(args.workers) as pool:
        list(pool.map(one, d["replies"]))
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
            evals = sum(1 for r in sel if r.get("judged", {}).get("eval"))
            chars = statistics.median(len(r["reply"] or "") for r in sel)
            total = sum(len(r["reply"] or "") for r in sel)
            # AC-6: the chars after the review against the first drafts'
            first = sum(len(r["first"]) for r in sel if "first" in r)
            before = f"  chars {total} of the first drafts' {first} ({total / first - 1:+.0%})" if first else f"  chars {total}"
            print(f"{path} {kind:5} replies {len(sel):3}  env {env:2} ({env / len(sel):.0%})  fact {fact:2} ({fact / len(sel):.0%})  eval {evals:2} ({evals / len(sel):.0%})  chars median {chars:.0f}{before}")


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
    r.add_argument("--system", action="append", help="kind=path or kind@length=path: send this system instead of the recorded one")
    r.add_argument("--review", action="store_true", help="review and rewrite each reply as the apps do (TALK-QUALITY C-1 to C-4, C-7)")
    r.add_argument("--rounds", type=int, default=3, help="the most rewrites (C-4, C-12)")
    r.add_argument("--month", type=int, default=time.localtime().tm_mon, help="the record's month, for the machine's check (C-7)")
    r.add_argument("--sample", type=float, default=1.0, help="the share of the calls to send, at least one, spread evenly (0.01 for 1%%)")
    r.add_argument("--swap-from", help="a commit: the shared parts changed since it are put into the recorded systems as they are now")
    r.add_argument("--review-ref", help="a commit: the reviewer's templates as they were at it")
    r.add_argument("--workers", type=int, default=4)
    r.add_argument("--out", required=True)
    j = sub.add_parser("judge")
    j.add_argument("replies")
    j.add_argument("--workers", type=int, default=4)
    j.add_argument("--out", required=True)
    s = sub.add_parser("summary")
    s.add_argument("judged", nargs="+")
    a = p.parse_args()
    {"metrics": metrics, "replay": replay, "judge": judge, "summary": summary}[a.cmd](a)


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()
