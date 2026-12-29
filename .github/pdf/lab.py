"""Makes the text of real PDFs editable with the engine, as the app does, and tells what comes out.
lab.py <dir with PDFs> <list.json> <out dir> <shard> <shards> [names...]"""
import base64, io, json, pathlib, re, subprocess, sys, threading, queue, time
import numpy as np
from PIL import Image
import pymupdf
pymupdf.TOOLS.mupdf_display_errors(False)
root, items, out = pathlib.Path(sys.argv[1]).resolve(), json.load(open(sys.argv[2])), pathlib.Path(sys.argv[3]).resolve()
shard, shards = int(sys.argv[4]), int(sys.argv[5])
only = sys.argv[6:]
items = [i for n, i in enumerate(items) if n % shards == shard and (not only or any(o in i[0] for o in only))]
JS = " ".join(l.strip() for l in open(pathlib.Path(__file__).with_name("lab.js")) if l.strip())
IMAGE = "ghcr.io/euro-office/editors-engine-host"

def look(path):  # PageLook.kt
    im = Image.open(path).convert("RGB"); h = round(480 * im.height / im.width)
    a = np.asarray(im.resize((480, h), Image.BOX)).astype(int)
    return a
def squares(a):
    s = 12; h, w, _ = a.shape
    rows, cols = -(-h // s), -(-w // s)
    r = np.zeros((rows, cols, 3), int)
    for y in range(rows):
        for x in range(cols): r[y, x] = a[y*s:(y+1)*s, x*s:(x+1)*s].reshape(-1, 3).mean(0)
    return r
def differs(before, after):
    a, b = squares(before), squares(after)
    if a.shape != b.shape: return -1, 0
    c = (np.abs(a - b).max(2) > 40).sum()
    return int(c), float(round(100 * c / (a.shape[0] * a.shape[1]), 2))

def gray(path_or_pix, size=None):
    im = Image.open(path_or_pix).convert("L") if isinstance(path_or_pix, (str, pathlib.Path)) else Image.frombytes("RGB", (path_or_pix.width, path_or_pix.height), path_or_pix.samples).convert("L")
    if size and im.size != size: im = im.resize(size, Image.BOX)
    return np.asarray(im).astype(float)
def likeness(a, b, words, sx, sy):
    """Of the words (points on the page) that are still where they were with the same shape: the mean of
    their correlation at the best of a few shifts, how many are lost (under 0.4), and some of these"""
    values, lost = [], []
    for x0, y0, x1, y1, w in words:
        l, t, r, d = int(x0 * sx), int(y0 * sy), int(x1 * sx) + 1, int(y1 * sy) + 1
        if r - l < 5 or d - t < 5 or l < 4 or t < 4 or r + 4 > a.shape[1] or d + 4 > a.shape[0]: continue
        p = a[t:d, l:r]; p = p - p.mean(); n = np.sqrt((p * p).sum())
        if n < 60: continue
        best = -1
        for dy in range(-3, 4):
            for dx in range(-3, 4):
                q = b[t + dy:d + dy, l + dx:r + dx]
                if q.shape != p.shape: continue
                q = q - q.mean(); m = np.sqrt((q * q).sum())
                if m > 1: best = max(best, float((p * q).sum() / (n * m)))
        values.append(best)
        if best < 0.4: lost.append(w)
    return {"n": len(values), "mean": round(float(np.mean(values)), 3) if values else None, "lost": len(lost), "some": lost[:6]}

class Engine:
    def __init__(self, pdf, tmp, password=""):
        tmp.mkdir(parents=True, exist_ok=True); tmp.chmod(0o777)
        self.p = subprocess.Popen(["docker", "run", "-i", "--rm", "-v", f"{pdf.parent}:/in:ro", "-v", f"{tmp}:/out", "-e", "EO_REPL=1", *(["-e", "EO_PASSWORD=" + password] if password else []), IMAGE,
            "timeout", "-s", "KILL", "120", "eo-render", "/package/bin", "/in/" + pdf.name, "/out", "1"], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=open(tmp / "err.txt", "w"), text=True, errors="replace")
        self.began = time.time(); self.last = "opening"
        self.timer = threading.Timer(125, self.p.kill); self.timer.daemon = True; self.timer.start()
        self.read()
    def read(self):
        while True:
            l = self.p.stdout.readline()
            if not l: raise EOFError(f"the engine ended: {self.p.wait(10)} after {time.time() - self.began:.0f} s, at {self.last[:60]}")
            if l.startswith("@@"): return l[2:].rstrip("\n")
    def __call__(self, line):
        self.last = line; self.p.stdin.write(line + "\n"); self.p.stdin.flush(); return self.read()
    def close(self):
        self.timer.cancel()
        try: self.p.stdin.close(); self.p.wait(20)
        except Exception: self.p.kill()

def try_pdf(item):
    rel, page, chars, producer, w, h, rot, word = item[:8]
    name = re.sub(r"[^A-Za-z0-9_.-]", "_", pathlib.Path(rel).stem)[:50]
    tmp = out / name; r = {"pdf": rel.split("/")[-1], "page": page, "producer": producer[:30], "chars": chars}
    e = None
    try:
        t = time.time(); e = Engine(root / rel, tmp, item[8] if len(item) > 8 else ""); r["open"] = round(time.time() - t, 1)
        e(JS)
        e(f"!render {page} /out/before.png")
        t = time.time()
        res = e(f"try {{ eoEngine.readPage({page}); eoEngine.editPage({page}); eoEngine.editPageProblem() || 'ok' }} catch (x) {{ (eoEngine.editPageProblem() || 'thrown') + ' ' + x }}")
        r["result"] = res[:160]; r["ms"] = round(1000 * (time.time() - t))
        if res == "ok":
            r.update(json.loads(e(f"JSON.stringify(lab.stats({page}))")))
            e(f"!render {page} /out/after.png")
            page_of = pymupdf.open(root / rel)
            if page_of.needs_pass: page_of.authenticate(item[8] if len(item) > 8 else "")
            source = page_of[page]; words = [w[:5] for w in source.get_text("words")][:900]
            before = gray(tmp / "before.png"); sx, sy = before.shape[1] / source.rect.width, before.shape[0] / source.rect.height
            r["like"] = likeness(before, gray(tmp / "after.png"), words, sx, sy)
            r["changed"], r["percent"] = differs(look(tmp / "before.png"), look(tmp / "after.png"))
            if (r["percent"] > 1.5 or r["changed"] < 0) and e("typeof eoEngine.editPageOverPicture") == "function":
                r["before_picture"] = [r["changed"], r["percent"], r["like"]]
                e("eoEngine.leavePage()"); e(f"eoEngine.preparePagePicture({page})")
                r["over"] = e(f"try {{ eoEngine.editPageOverPicture({page}); eoEngine.editPageProblem() || 'ok' }} catch (x) {{ 'thrown ' + x + ' ' + x.stack }}")[:300]
                e(f"!render {page} /out/after.png")
                r["like"] = likeness(before, gray(tmp / "after.png"), words, sx, sy)
                r["changed"], r["percent"] = differs(look(tmp / "before.png"), look(tmp / "after.png"))
            r["left"] = bool(r["percent"] > 1.5 or r["changed"] < 0)
            r["tap"] = json.loads(e(f"JSON.stringify(lab.tap({page}))"))
            e(f"!render {page} /out/typed.png")
            saved = e("!save /out/saved.pdf"); r["saved"] = saved
            if saved != "0":
                r["save_error"] = e("try { eoEngine.savePdf(); 'sdkjs is fine' } catch (x) { x + ' ' + String(x && x.stack).slice(0, 400) }")[:500].replace("\n", " ")
                r["err"] = (tmp / "err.txt").read_text(errors="replace")[-3000:]
            try:
                d = pymupdf.open(tmp / "saved.pdf"); r["saved_locked"] = bool(d.needs_pass)
                if d.needs_pass: d.authenticate(item[8] if len(item) > 8 else "")
                text = d[page].get_text()
                r["saved_typed"] = "QZX" in text; r["saved_chars"] = len(text.strip())
                d[page].get_pixmap(dpi=96).save(tmp / "saved.png")
                # As MuPDF draws both, without the words of the box typed into
                mm = 72 / 25.4; box = (r["tap"].get("box") or [0, 0, 0, 0]); x, y, w, h = [v * mm for v in box]
                rest = [i for i in words if r["tap"].get("typed") is None or not (i[0] < x + w + 3 and i[2] > x - 3 and i[1] < y + h + 30 and i[3] > y - 3)]
                k = 110 / 72; one = source.get_pixmap(dpi=110); size = (one.width, one.height)
                r["like_saved"] = likeness(gray(one), gray(d[page].get_pixmap(dpi=110), size), rest, k, k)
                if (r["like_saved"]["mean"] or 1) < 0.7:
                    r["how"] = []
                    for f in d[page].get_fonts(full=True)[:3]:
                        o = d.xref_object(f[0], compressed=True); r["how"].append(o[:400])
                        m = re.search(r"/DescendantFonts\[(\d+)", o) or re.search(r"/DescendantFonts (\d+)", o)
                        if m:
                            o = d.xref_object(int(m.group(1)), compressed=True); r["how"].append(o[:500])
                            m = re.match(r"\[(\d+) 0 R", o)
                            if m: r["how"].append(d.xref_object(int(m.group(1)), compressed=True)[:500])
                    text = b"".join(d.xref_stream(x) for x in d[page].get_contents()); at = max(0, text.find(b"BT"))
                    r["how"].append(text[at:at + 1200].decode("latin1")); r["how"].append(str(d[page].mediabox) + str(d[page].cropbox))
                there = {i[4] for i in d[page].get_text("words")}
                r["words_kept"] = round(sum(i[4] in there for i in rest) / max(1, len(rest)), 3)
                im = Image.open(tmp / "saved.png")
                if Image.open(tmp / "typed.png").size != im.size: im.resize(Image.open(tmp / "typed.png").size).save(tmp / "saved.png")
                r["saved_changed"], r["saved_percent"] = differs(look(tmp / "typed.png"), look(tmp / "saved.png"))
            except Exception as x: r["saved_error"] = str(x)[:80]
    except Exception as x:
        r["crash"] = repr(x)[:200]; r["err"] = (tmp / "err.txt").read_text(errors="replace")[-3500:] if (tmp / "err.txt").exists() else ""
    finally:
        if e: e.close()
    return r, tmp

import os
def folder(item): return out / re.sub(r"[^A-Za-z0-9_.-]", "_", pathlib.Path(item[0]).stem)[:50]
# Each in a process of its own: MuPDF never ends with some, and isn't made for threads
if os.environ.get("LAB_ONE"):
    print("@R " + json.dumps(try_pdf(items[int(os.environ["LAB_ONE"])])[0]), flush=True); sys.exit()
def one(n):
    try:
        ran = subprocess.run([sys.executable, *sys.argv], env={**os.environ, "LAB_ONE": str(n)}, capture_output=True, text=True, timeout=170)
        lines = [l for l in ran.stdout.splitlines() if l.startswith("@R ")]
        r = json.loads(lines[-1][3:]) if lines else {"pdf": items[n][0].split("/")[-1], "crash": "lab", "err": ran.stderr[-600:]}
    except subprocess.TimeoutExpired: r = {"pdf": items[n][0].split("/")[-1], "crash": "lab: too long"}
    return r, folder(items[n])
todo = queue.Queue(); [todo.put(i) for i in range(len(items))]; results = []
def worker():
    while True:
        try: i = todo.get_nowait()
        except queue.Empty: return
        r, tmp = one(i); results.append((r, tmp)); print("@R " + json.dumps(r), flush=True)
ts = [threading.Thread(target=worker) for _ in range(4)]; [t.start() for t in ts]; [t.join() for t in ts]
count = {}
for r, _ in results:
    k = "crash" if "crash" in r else r["result"].split()[0] if r["result"] != "ok" else "left:changed" if r["left"] else "ok"
    count[k] = count.get(k, 0) + 1
print("@SUM " + json.dumps(count))
# Pictures: of the ones that are left, and some more
def strip(tmp):
    ims = [Image.open(tmp / f).convert("RGB") for f in ("before.png", "after.png", "typed.png", "saved.png") if (tmp / f).exists()]
    for i in ims: i.thumbnail((560, 760))
    s = Image.new("RGB", (sum(i.width + 6 for i in ims), max(i.height for i in ims)), "red"); x = 0
    for i in ims: s.paste(i, (x, 0)); x += i.width + 6
    return s
def bad(r): return "over" in r or r.get("result") == "ok" and ((r.get("like") or {}).get("lost", 0) > 3 or (r.get("like_saved") or {}).get("lost", 0) > 3 or "saved_error" in r)
shown = [x for x in results if x[0].get("left")][:14] + [x for x in results if bad(x[0]) and not x[0].get("left")][:16] + [x for x in results if x[0].get("result") == "ok" and not x[0].get("left")][:6]
if only: shown = results
for r, tmp in shown:
    if not (tmp / "after.png").exists(): continue
    b = io.BytesIO(); strip(tmp).save(b, "JPEG", quality=45); data = base64.b64encode(b.getvalue()).decode()
    print("@@IMG " + r["pdf"]); [print("@@ " + data[i:i + 4000]) for i in range(0, len(data), 4000)]; print("@@END")

# Files that came out different, to look into them
if only:
    for r, tmp in results:
        f = tmp / "saved.pdf"
        if f.exists() and f.stat().st_size < 2500000 and (((r.get("like_saved") or {}).get("mean") or 1) < 0.75 or (r.get("saved_percent") or 0) > 3):
            data = base64.b64encode(f.read_bytes()).decode()
            print("@@FILE " + r["pdf"]); [print("@@ " + data[i:i + 4000]) for i in range(0, len(data), 4000)]; print("@@END")
