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

class Engine:
    def __init__(self, pdf, tmp):
        tmp.mkdir(parents=True, exist_ok=True); tmp.chmod(0o777)
        self.p = subprocess.Popen(["docker", "run", "-i", "--rm", "-v", f"{pdf.parent}:/in:ro", "-v", f"{tmp}:/out", "-e", "EO_REPL=1", IMAGE,
            "eo-render", "/package/bin", "/in/" + pdf.name, "/out", "1"], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=open(tmp / "err.txt", "w"), text=True, errors="replace")
        self.timer = threading.Timer(120, self.p.kill); self.timer.start()
        self.read()
    def read(self):
        while True:
            l = self.p.stdout.readline()
            if not l: raise EOFError("the engine ended")
            if l.startswith("@@"): return l[2:].rstrip("\n")
    def __call__(self, line):
        self.p.stdin.write(line + "\n"); self.p.stdin.flush(); return self.read()
    def close(self):
        self.timer.cancel()
        try: self.p.stdin.close(); self.p.wait(20)
        except Exception: self.p.kill()

def try_pdf(item):
    rel, page, chars, producer, w, h, rot, word = item
    name = re.sub(r"[^A-Za-z0-9_.-]", "_", pathlib.Path(rel).stem)[:50]
    tmp = out / name; r = {"pdf": rel.split("/")[-1], "page": page, "producer": producer[:30], "chars": chars}
    e = None
    try:
        t = time.time(); e = Engine(root / rel, tmp); r["open"] = round(time.time() - t, 1)
        e(JS)
        e(f"!render {page} /out/before.png")
        t = time.time()
        res = e(f"try {{ eoEngine.readPage({page}); eoEngine.editPage({page}); eoEngine.editPageProblem() || 'ok' }} catch (x) {{ (eoEngine.editPageProblem() || 'thrown') + ' ' + x }}")
        r["result"] = res[:160]; r["ms"] = round(1000 * (time.time() - t))
        if res == "ok":
            r.update(json.loads(e(f"JSON.stringify(lab.stats({page}))")))
            e(f"!render {page} /out/after.png")
            r["changed"], r["percent"] = differs(look(tmp / "before.png"), look(tmp / "after.png"))
            r["left"] = bool(r["percent"] > 1.5 or r["changed"] < 0)
            r["tap"] = json.loads(e(f"JSON.stringify(lab.tap({page}))"))
            e(f"!render {page} /out/typed.png")
            saved = e("!save /out/saved.pdf"); r["saved"] = saved
            if saved != "0":
                r["save_error"] = e("try { eoEngine.savePdf(); 'sdkjs is fine' } catch (x) { x + ' ' + String(x && x.stack).slice(0, 400) }")[:500].replace("\n", " ")
                r["err"] = (tmp / "err.txt").read_text(errors="replace")[-400:]
            try:
                d = pymupdf.open(tmp / "saved.pdf"); text = d[page].get_text()
                r["saved_typed"] = "QZX" in text; r["saved_chars"] = len(text.strip())
                d[page].get_pixmap(dpi=96).save(tmp / "saved.png")
                im = Image.open(tmp / "saved.png")
                if Image.open(tmp / "typed.png").size != im.size: im.resize(Image.open(tmp / "typed.png").size).save(tmp / "saved.png")
                r["saved_changed"], r["saved_percent"] = differs(look(tmp / "typed.png"), look(tmp / "saved.png"))
            except Exception as x: r["saved_error"] = str(x)[:80]
    except Exception as x:
        r["crash"] = repr(x)[:120]; r["err"] = (tmp / "err.txt").read_text(errors="replace")[-300:] if (tmp / "err.txt").exists() else ""
    finally:
        if e: e.close()
    return r, tmp

todo = queue.Queue(); [todo.put(i) for i in items]; results = []
def worker():
    while True:
        try: i = todo.get_nowait()
        except queue.Empty: return
        r, tmp = try_pdf(i); results.append((r, tmp)); print("@R " + json.dumps(r), flush=True)
ts = [threading.Thread(target=worker) for _ in range(3)]; [t.start() for t in ts]; [t.join() for t in ts]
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
shown = [x for x in results if x[0].get("left")][:14] + [x for x in results if x[0].get("result") == "ok" and not x[0].get("left")][:6]
if only: shown = results
for r, tmp in shown:
    if not (tmp / "after.png").exists(): continue
    b = io.BytesIO(); strip(tmp).save(b, "JPEG", quality=45); data = base64.b64encode(b.getvalue()).decode()
    print("@@IMG " + r["pdf"]); [print("@@ " + data[i:i + 4000]) for i in range(0, len(data), 4000)]; print("@@END")
