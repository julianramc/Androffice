// node electria.mjs estado | preguntar "..." | foto nombre
import { execFileSync } from 'node:child_process';
import { writeFileSync } from 'node:fs';
const [orden, dato] = process.argv.slice(2), APP = 'co.electria.app', IA = 'Capacitor.Plugins.ElectriaIA';
const adb = (...a) => execFileSync('adb', a, { encoding: 'utf8', maxBuffer: 1 << 26 }), espera = (ms) => new Promise((r) => setTimeout(r, ms));
adb('shell', 'am', 'start', '-W', '-n', `${APP}/.MainActivity`);
let ws, n = 0; const pend = new Map();
for (let i = 0; i < 90 && !ws; i++) {
  let pid = ''; try { pid = adb('shell', 'pidof', APP).trim(); } catch { /* */ }
  if (pid && adb('shell', 'cat', '/proc/net/unix').includes(`webview_devtools_remote_${pid}`)) {
    adb('forward', 'tcp:9222', `localabstract:webview_devtools_remote_${pid}`);
    const p = await fetch('http://127.0.0.1:9222/json', { signal: AbortSignal.timeout(5000) }).then((r) => r.json()).then((l) => l.find((x) => x.type === 'page')).catch(() => undefined);
    if (p) { ws = new WebSocket(p.webSocketDebuggerUrl); await new Promise((s, no) => { ws.onopen = s; ws.onerror = no; }); }
  }
  if (!ws) await espera(1000);
}
if (!ws) throw new Error('ElectrIA no abrió');
ws.onmessage = (m) => { const d = JSON.parse(m.data); pend.get(d.id)?.(d); pend.delete(d.id); };
const pedir = (method, params = {}) => new Promise((s) => { pend.set(++n, s); ws.send(JSON.stringify({ id: n, method, params })); });
const ev = async (expression) => { const { result: r } = await pedir('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true }); if (r.exceptionDetails) throw new Error(JSON.stringify(r.exceptionDetails).slice(0, 600)); return r.result.value; };
const hasta = async (que, f, s) => { for (const t = Date.now(); Date.now() - t < s * 1000; await espera(700)) if (await f()) return; throw new Error(`${que}: no pasó en ${s} s. ${(await ev('document.body.innerText')).slice(-600)}`); };
await hasta('inicio', () => ev('document.body?.innerText.includes("Ingeniero junior")'), 60);
if (orden === 'estado') console.log(JSON.stringify(await ev(`${IA}.estado()`)));
if (orden === 'preguntar') {
  if (!(await ev('!!document.querySelector(".ed-junior form textarea")'))) await ev(`[...document.querySelectorAll('button')].find((x) => x.innerText.includes('Ingeniero junior'))?.click()`);
  await hasta('la conversación', () => ev('!!document.querySelector(".ed-junior form textarea")'), 60);
  const c = await ev('document.querySelectorAll(".ed-junior-respuesta").length');
  await ev(`(() => { const t = document.querySelector('.ed-junior form textarea'); Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value').set.call(t, ${JSON.stringify(dato)}); t.dispatchEvent(new Event('input', { bubbles: true })); })()`);
  await espera(300); await ev(`document.querySelector('.ed-junior form').requestSubmit()`);
  const t0 = Date.now();
  await hasta('la respuesta', () => ev(`document.querySelectorAll(".ed-junior-respuesta").length > ${c} || !!document.querySelector('.ed-junior [role=alert]')`), 420);
  console.log(`(${((Date.now() - t0) / 1000).toFixed(0)} s) ` + (await ev('document.querySelector(".ed-junior [role=alert]")?.innerText ?? [...document.querySelectorAll(".ed-junior-respuesta")].at(-1)?.innerText')).slice(0, 300));
}
const { result } = await pedir('Page.captureScreenshot', { format: 'jpeg', quality: 45 });
writeFileSync(`${process.env.OUT}/electria-${process.env.N ?? orden}.jpg`, Buffer.from(result.data, 'base64'));
process.exit(0);
