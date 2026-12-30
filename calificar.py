# python3 calificar.py carpeta/   → tabla por modelo y todo lo que falló
import glob, json, sys, collections, statistics
from banco import T, Formula
import formulas
D = [json.load(open(f)) for f in sorted(glob.glob(sys.argv[1] + '/*.json'))]; P = {t['id']: t for t in T}
ped = [(m['nombre'], f['id'], next(c for c in P[f['id']]['cond'] if isinstance(c, Formula)), f['salida']) for m in D for f in m['filas'] if P[f['id']]['tipo'] == 'formula']
sirven = [x for x in ped if x[3].startswith('=')]
val = formulas.calcular([(x[2].hoja, x[2].celda, x[3]) for x in sirven]) if sirven else []
F = {(x[0], x[1]): formulas.bien(x[2].espera, x[2].hoja, v) for x, v in zip(sirven, val)}
R = {}
for m in D:
    for f in m['filas']:
        t = P[f['id']]; mal = []
        if f['salida'].startswith('FALLO'): mal = [f['salida'][:200]]
        elif t['tipo'] == 'formula': mal = [x for x in [F.get((m['nombre'], f['id']), 'no dio una fórmula')] if x]
        else:
            for c in t['cond']: mal += c(f['salida'], t['texto'] + ' ' + t['arg'])
        R[m['nombre'], f['id']] = mal
if __name__ == '__main__':
    tipos = list(dict.fromkeys(t['tipo'] for t in T))
    print('modelo | bien | ' + ' | '.join(tipos) + ' | s mediana | s total | GB | lee/s | escribe/s')
    for m in sorted(D, key=lambda m: -sum(not R[m['nombre'], t['id']] for t in T)):
        n = m['nombre']; L = m['llamadas']; s = lambda k: sum(x[k] for x in L)
        print(n, sum(not R[n, t['id']] for t in T), *[f"{sum(not R[n, t['id']] for t in T if t['tipo'] == k)}/{sum(t['tipo'] == k for t in T)}" for k in tipos], round(statistics.median(f['segundos'] for f in m['filas']), 1), round(m['total_s']), round(m['memoria_kB']['total'] / 1e6 * 1.024, 1), round(s('lee') / s('lee_s')), round(s('escribe') / s('escribe_s'), 1), sep=' | ')
    if '-v' in sys.argv:
        for t in T:
            for m in D:
                if R[m['nombre'], t['id']]:
                    sal = next(f['salida'] for f in m['filas'] if f['id'] == t['id'])
                    print(f"\n✗ {t['id']} {m['nombre']}: {R[m['nombre'], t['id']]}\n   « {sal[:500]!r}")
