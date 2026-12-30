# python3 correr.py nombre modelo.gguf llama-server banca.jar salida/ [pensar]   Corre los encargos con las mismas órdenes que ServerModel.kt.
import http.server, json, os, re, shutil, subprocess, sys, tempfile, threading, time, urllib.request, urllib.error
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from banco import T
nombre, modelo, servidor, jar, salida = sys.argv[1:6]; pensar = 'pensar' in sys.argv[6:]; SEMILLA = next((int(a[8:]) for a in sys.argv[6:] if a.startswith('semilla=')), 1)
M = 'http://127.0.0.1:8080'
p = subprocess.Popen([os.path.abspath(servidor), '-m', modelo, '--host', '127.0.0.1', '--port', '8080', '-c', '8192' if pensar else '4096', '-np', '1', '-t', '4', '--jinja', '--cache-ram', '0', '-lv', '4'], stdout=open('motor.log', 'w'), stderr=subprocess.STDOUT)
for _ in range(300):
    try: urllib.request.urlopen(M + '/health'); break
    except Exception:
        if p.poll() is not None: print(open('motor.log').read()[-3000:]); sys.exit('no abre')
        time.sleep(1)
def pide(path, b): return json.load(urllib.request.urlopen(urllib.request.Request(M + path, json.dumps(b).encode(), {'Content-Type': 'application/json'}), timeout=900))
MARKS = re.compile(r'<\|[a-z_]+\|?>|<[a-z_]+\|>|<(start_of_turn|end_of_turn|bos|eos)>')
llamadas = []
def escribir(cuerpo):
    s, u = cuerpo.split('\u0001', 1)
    b = {'messages': [{'role': 'system', 'content': s}, {'role': 'user', 'content': MARKS.sub(' ', u)}], 'temperature': 0.2, 'top_k': 20, 'seed': SEMILLA, 'stream': False}
    b |= {'chat_template_kwargs': {'enable_thinking': True}, 'max_tokens': 4000} if pensar else {'reasoning_effort': 'none', 'chat_template_kwargs': {'enable_thinking': False}, 'max_tokens': 2500}
    r = pide('/v1/chat/completions', b); c = r['choices'][0]; t = r['timings']
    crudo = c['message'].get('content') or ''
    llamadas.append({'system': s[:40], 'lee': t['prompt_n'], 'lee_s': t['prompt_ms'] / 1000, 'escribe': t['predicted_n'], 'escribe_s': t['predicted_ms'] / 1000, 'fin': c['finish_reason'], 'penso': len(c['message'].get('reasoning_content') or ''), 'crudo': crudo})
    return re.sub(r'<think>.*?(</think>|$)', '', crudo, flags=re.S).strip()
class H(http.server.BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    def log_message(self, *a): pass
    def do_POST(self):
        cuerpo = self.rfile.read(int(self.headers['Content-Length'])).decode()
        try: r, k = (str(len(pide('/tokenize', {'content': cuerpo})['tokens'])) if self.path == '/contar' else escribir(cuerpo)), 200
        except urllib.error.HTTPError as e: r, k = e.read().decode(), 500
        except Exception as e: r, k = repr(e), 500
        r = r.encode(); self.send_response(k); self.send_header('Content-Length', str(len(r))); self.end_headers(); self.wfile.write(r)
threading.Thread(target=http.server.ThreadingHTTPServer(('127.0.0.1', 8090), H).serve_forever, daemon=True).start()
pico = {'total': 0, 'propia': 0}
def mirar():
    while p.poll() is None:
        try: m = dict((l.split(':')[0], int(l.split()[1])) for l in open(f'/proc/{p.pid}/status') if l.startswith(('VmRSS', 'RssAnon')))
        except Exception: break
        pico['total'], pico['propia'] = max(pico['total'], m['VmRSS']), max(pico['propia'], m['RssAnon']); time.sleep(1)
threading.Thread(target=mirar, daemon=True).start()
d = tempfile.mkdtemp()
for t in T:
    os.makedirs(f'{d}/{t["id"]}'); open(f'{d}/{t["id"]}/tarea', 'w').write('\u0001'.join([t['tipo'], t['texto'], t['arg']]))
t0 = time.time(); r = subprocess.run(['java', '-cp', jar, 'lib.localai.text.MainKt', 'http://127.0.0.1:8090', d]); total = time.time() - t0
filas = [{'id': t['id'], 'salida': open(f'{d}/{t["id"]}/salida').read(), 'segundos': float(open(f'{d}/{t["id"]}/segundos').read())} for t in T]
os.makedirs(salida, exist_ok=True)
json.dump({'nombre': nombre, 'pensar': pensar, 'total_s': total, 'memoria_kB': pico, 'bytes': os.path.getsize(modelo), 'filas': filas, 'llamadas': llamadas}, open(f'{salida}/{nombre}.json', 'w'), ensure_ascii=False, indent=1)
p.kill(); print(nombre, round(total), pico); sys.exit(r.returncode)
