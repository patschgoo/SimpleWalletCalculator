#!/usr/bin/env python3
"""Opens the built app on an emulator with two years of made-up entries and walks through its screens.

Fails when the app crashes or stops answering. Pictures and a list of the screens seen go to the folder given.
Usage: run.py <apk> <out folder> <wallet name, e.g. keep-de> [minutes] [random touches]
The app lock, sharing and anything outside the app are left alone; the wallet is put back after every branch.
"""
import gzip, hashlib, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

APK, OUT, WALLET = sys.argv[1:4]
MINUTES = float(sys.argv[4]) if len(sys.argv) > 4 else 10
TOUCHES = int(sys.argv[5]) if len(sys.argv) > 5 else 0
PKG = "app.simplewallet"
HERE = os.path.dirname(os.path.abspath(__file__))
os.makedirs(OUT, exist_ok=True)
END = time.time() + MINUTES * 60
# Taps that leave the app or only change how it looks for every screen after.
SKIP = re.compile(r"update|aktualis|github|share|teilen|google|delete all|alle daten|language|sprache|app lock|app-sperre|export|datei|file|backup|sicherung|camera|kamera|scan|einblenden|ausblenden|hide", re.I)
TABS = ["Budget"], ["Geld"], ["Optionen"], ["Money"], ["Settings"]


def adb(*a, out=False, check=False, data=None, timeout=90):
    r = subprocess.run(["adb", *a], input=data, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=timeout)
    if check and r.returncode:
        sys.exit(f"adb {' '.join(a)[:80]}: {r.stdout.decode(errors='replace')}")
    return r.stdout if out else r.stdout.decode(errors="replace")


def sh(cmd, **k):
    return adb("shell", cmd, **k)


def setup():
    adb("root"); time.sleep(3); adb("wait-for-device")
    adb("install", "-r", "-g", APK, check=True, timeout=300)
    for s in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        sh(f"settings put global {s} 0")
    sh("settings put global auto_time 0")
    sh("settings put secure immersive_mode_confirmations confirmed")
    sh("date 010212002026.00")
    with open(os.path.join(OUT, "wallet.json"), "wb") as f:
        f.write(gzip.open(os.path.join(HERE, WALLET + ".json.gz")).read())
    sh("logcat -c; logcat -b crash -c")


def fresh():
    """The app as new, with the made-up wallet."""
    sh(f"am force-stop {PKG}")
    adb("push", os.path.join(OUT, "wallet.json"), "/data/local/tmp/w.json")
    sh(f"d=/data/data/{PKG}/files; mkdir -p $d; rm -f $d/wallet.json.bak; cp /data/local/tmp/w.json $d/wallet.json; "
       f"u=$(stat -c %u /data/data/{PKG}); chown -R $u:$u $d; restorecon -R $d")
    sh(f"am start -W -n {PKG}/.MainActivity")
    time.sleep(1)


class Node:
    def __init__(self, e, label):
        self.label = label
        self.box = tuple(map(int, re.findall(r"-?\d+", e.get("bounds", "[0,0][0,0]"))))
        self.click = e.get("clickable") == "true"
        self.scroll = e.get("scrollable") == "true"
        self.edit = e.get("class", "").endswith("EditText")

    def key(self):
        return self.label or f"@{self.box[0] // 40},{self.box[1] // 40}"


def texts(e):
    t = [e.get("text") or e.get("content-desc") or ""]
    for c in e:
        if c.get("clickable") != "true":
            t += texts(c)
    return [x for x in t if x]


def screen():
    """What is shown: [nodes], or None when another app is in front."""
    for _ in range(4):
        raw = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml; rm -f /data/local/tmp/u.xml", out=True).decode(errors="replace")
        i = raw.find("<?xml")
        if i < 0:
            time.sleep(0.7); continue
        try:
            root = ET.fromstring(raw[i:raw.rfind(">") + 1])
        except ET.ParseError:
            time.sleep(0.5); continue
        if not any(e.get("package") == PKG for e in root.iter("node")):
            return None
        return [Node(e, " | ".join(texts(e))[:90]) for e in root.iter("node") if e.get("package") == PKG]
    return None


def sig(nodes):
    """Two screens are the same when they offer the same things to tap (numbers don't matter)."""
    return hashlib.md5("\n".join(sorted({re.sub(r"[\d.,]+", "#", n.label) for n in nodes if n.click})).encode()).hexdigest()[:10]


shots, problems = [], []


def names(text):
    """A crash with the real class names, from the mapping.txt beside the app, when there is one."""
    for f in ("mapping/release/mapping.txt", os.path.join(os.path.dirname(APK), "mapping.txt")):
        if os.path.exists(f):
            m = {}
            for line in open(f, encoding="utf-8"):
                if line[0] not in " #" and " -> " in line:
                    a, b = line.rstrip(":\n").split(" -> ")
                    m[b] = a
            return re.sub(r"(?<![\w.$])[\w$]+(?:\.[\w$]+)*", lambda x: m.get(x[0]) or (m[x[0].rsplit(".", 1)[0]] + "." + x[0].rsplit(".", 1)[1] if x[0].rsplit(".", 1)[0] in m and "." in x[0] else x[0]), text)
    return text


def shot(path):
    n = len(shots)
    f = f"{n:03d}.png"
    with open(os.path.join(OUT, f), "wb") as h:
        h.write(adb("exec-out", "screencap", "-p", out=True))
    shots.append((f, " > ".join(path) or "start"))


def broken(path):
    c = adb("logcat", "-b", "crash", "-d")
    if PKG in c:
        problems.append((" > ".join(path), c[-6000:]))
        adb("logcat", "-b", "crash", "-c")
        return True
    a = sh("dumpsys window | grep -i 'Application Not Responding: " + PKG + "'")
    if a.strip():
        problems.append((" > ".join(path), "NOT RESPONDING " + a))
        return True
    return False


def tap(n):
    x1, y1, x2, y2 = n.box
    sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
    time.sleep(0.6)


def replay(path):
    """Opens the app anew and taps [path] again; the screen there, or None when it can't be reached."""
    fresh()
    s = screen()
    for p in path:
        if s is None:
            return None
        if p == "(down)":
            sh("input swipe 540 1700 540 600 250"); time.sleep(0.5); s = screen(); continue
        n = next((x for x in s if x.click and x.key() == p), None)
        if n is None:
            return None
        tap(n); s = screen()
    return s


def walk():
    """Breadth first, the tabs taking turns: every new screen gets a picture, and everything on it is tapped once."""
    seen, tapped, queue, turns = set(), set(), [[], *TABS], {}
    while queue and time.time() < END:
        tab = lambda p: p[0] if p[:1] in TABS else ""
        path = min(queue, key=lambda p: (turns.get(tab(p), 0), len(p)))
        queue.remove(path)
        turns[tab(path)] = turns.get(tab(path), 0) + 1
        s = replay(path)
        if broken(path) or s is None:
            continue
        here = sig(s)
        if here not in seen:
            seen.add(here); shot(path)
        for n in [x for x in s if x.click]:
            if time.time() > END:
                return len(queue)
            k = n.key()
            # A tap on the same thing of the same screen family is made once; lists of entries count as one kind.
            kind = re.sub(r"[\d.,]+", "#", k)
            if SKIP.search(k) or (here, kind) in tapped or (len(path) > 1 and ("any", kind) in tapped):
                continue
            tapped.add((here, kind)); tapped.add(("any", kind))
            tap(n)
            p2 = path + [k]
            if broken(p2):
                replay(path); continue
            t = screen()
            if t is None:
                sh("input keyevent 4"); time.sleep(0.5)
                if (screen() is None):
                    replay(path)
                continue
            g = sig(t)
            if g == here:
                continue
            if g not in seen:
                seen.add(g); shot(p2)
                if len(p2) < 5:
                    queue.append(p2)
                if any(x.scroll for x in t):
                    sh("input swipe 540 1700 540 600 250"); time.sleep(0.5)
                    d = screen()
                    if d and sig(d) not in seen:
                        seen.add(sig(d)); shot(p2 + ["(down)"])
                        if len(p2) < 5:
                            queue.append(p2 + ["(down)"])
                    broken(p2 + ["(down)"])
            # Back to where we were, the cheap way first.
            for _ in range(2):
                sh("input keyevent 4"); time.sleep(0.4)
                b = screen()
                if b is not None and sig(b) == here:
                    break
                if b is None:
                    break
            else:
                b = None
            if b is None or sig(b) != here:
                replay(path)
    return len(queue)


# Things a walk does not reach by itself: [what to tap, by the start of its label].
SCRIPTS = [["Log spending"] + list("16000"), ["Ausgabe erfassen"] + list("16000")]


def scripts():
    for path in SCRIPTS:
        fresh()
        s = screen() or []
        for p in path:
            n = next((x for x in s if x.click and set(x.key().split(" | ")) == {p}), None)
            if n is None:
                print("script stops at", p, [x.key() for x in s if x.click][:30])
                break
            tap(n); s = screen() or []
        else:
            shot(path)
            sh("input swipe 540 1100 540 500 250"); time.sleep(0.5); shot(path + ["(down)"])
        broken(path)


def touches(n):
    """Random taps, swipes and typing, with the wallet put back in between."""
    for seed in range(1, n // 3000 + 1):
        fresh()
        try:
            o = adb("shell", "monkey", "-p", PKG, "-s", str(seed), "--throttle", "12", "--pct-syskeys", "0", "--pct-appswitch", "2",
                    "--pct-anyevent", "0", "--pct-touch", "62", "--pct-motion", "26", "--pct-rotation", "2", "-v", "3000", timeout=240)
        except subprocess.TimeoutExpired:
            o = ""
        if not broken([f"random touches {seed}"]) and ("// CRASH" in o or "// NOT RESPONDING" in o):
            # The start says what stopped and why (the end is only a long memory list), the trace what the app was doing.
            i = max(0, min(x for x in (o.find("// CRASH"), o.find("// NOT RESPONDING")) if x >= 0))
            trace = sh("f=$(ls -t /data/anr/* 2>/dev/null | head -1); [ -n \"$f\" ] && grep -A45 '^\"main\"' $f | head -60") if "// NOT RESPONDING" in o else ""
            problems.append((f"random touches {seed}", o[i:i + 2000] + "\n--- main thread\n" + trace))


setup()
scripts()
left = walk() or 0
touches(TOUCHES)
with open(os.path.join(OUT, "screens.txt"), "w") as f:
    f.write("\n".join(f"{a}  {b}" for a, b in shots))
with open(os.path.join(OUT, "problems.txt"), "w") as f:
    f.write("\n\n".join(f"=== {a}\n{b}" for a, b in problems) or "none")
print(f"{len(shots)} screens, {len(problems)} problems, {left} not reached in time")
for a, b in problems:
    print("===", a); print(names(b)[:5000])
sys.exit(1 if problems else 0)
