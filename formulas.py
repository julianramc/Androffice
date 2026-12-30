# Calcula de verdad las fórmulas en LibreOffice, con dos juegos de datos.
import subprocess, tempfile, os, re
H1 = [[["05/01/2026","Alto Verde","Medellín",1200000,"Pagada",0],["12/01/2026","La Colina","Bello",850000,"Pendiente",35],["20/01/2026","Aurora","Medellín",2300000,"Pagada",0],["02/02/2026","Sauces","Envigado",410000,"Pendiente",12],["10/02/2026","San Isidro","Medellín",1750000,"Pendiente",48],["15/02/2026","Almendros","Bello",990000,"Pagada",0],["01/03/2026","Norte","Medellín",620000,"Pendiente",30],["09/03/2026","Las Palmas","Itagüí",3100000,"Pagada",0]],
      [["05/01/2026","Alto Verde","Bello",700000,"Pagada",0],["12/01/2026","La Colina","Medellín",5200000,"Pagada",0],["20/01/2026","Aurora","Medellín",310000,"Pendiente",61],["02/02/2026","Sauces","Envigado",880000,"Pagada",0],["10/02/2026","San Isidro","Medellín",460000,"Pagada",0],["15/02/2026","Almendros","Bello",1330000,"Pendiente",31],["01/03/2026","Norte","Itagüí",150000,"Pagada",0],["09/03/2026","Las Palmas","Medellín",2040000,"Pendiente",29]]]
H2 = [[["Alumbrado",800,120,5,None],["Ducha",5500,240,0.5,None],["Estufa",6000,240,1,None],["Tomas",1440,120,4,None],["Lavadora",1500,120,1.5,None],["Aire",1400,240,8,None]],
      [["Alumbrado",600,120,6,None],["Ducha",3500,120,0.4,None],["Horno",2600,240,1,None],["Tomas",1200,120,3,None],["Estufa",7200,240,1.2,None],["Aire",1800,240,7,None]]]
TIT = {'H1': ["Fecha","Cliente","Ciudad","Valor","Estado","Días de mora"], 'H2': ["Circuito","Potencia (W)","Tensión (V)","Horas al día","Corriente (A)"]}
DAT = {'H1': H1, 'H2': H2}
def calcular(pedidos):
    """[(hoja, celda, fórmula)] → [[valor con los datos 0, valor con los datos 1]]"""
    import openpyxl
    d = tempfile.mkdtemp(); wb = openpyxl.Workbook(); wb.remove(wb.active)
    for i, (h, c, f) in enumerate(pedidos):
        for j in 0, 1:
            ws = wb.create_sheet(f'p{i}_{j}')
            ws.append(TIT[h]); [ws.append(r) for r in DAT[h][j]]
            # Este LibreOffice no trae BUSCARX; la app sí. Se calcula con lo equivalente.
            f = re.sub(r'\bXLOOKUP\(([^(),]+(?:\([^()]*\))?),([^(),]+),([^(),]+)(?:,[^()]*)?\)', r'INDEX(\3,MATCH(\1,\2,0))', f)
            f2 = re.sub(r'\b(XLOOKUP|TEXTJOIN|CONCAT|MAXIFS|MINIFS|IFS|FILTER|SORT|LET)\(', r'_xlfn.\1(', f)
            try: ws[c] = f2
            except Exception: ws[c] = '=NA()'
    wb.save(f'{d}/a.xlsx')
    subprocess.run(['soffice', '--headless', f'-env:UserInstallation=file://{d}/perfil', '--convert-to', 'xlsx:Calc MS Excel 2007 XML', '--outdir', f'{d}/b', f'{d}/a.xlsx'], check=True, capture_output=True, timeout=170)
    wb = openpyxl.load_workbook(f'{d}/b/a.xlsx', data_only=True)
    return [[wb[f'p{i}_{j}'][c].value for j in (0, 1)] for i, (h, c, f) in enumerate(pedidos)]
def bien(espera, hoja, valores):
    for j, v in enumerate(valores):
        q = espera([r for r in DAT[hoja][j]]); pct = isinstance(q, tuple)
        if pct: q = q[1]
        try:
            if isinstance(q, str): ok = isinstance(v, str) and v.strip().lower() == q.lower()
            else: ok = isinstance(v, (int, float)) and (abs(v - q) <= 0.006 * max(1e-9, abs(q)) or pct and abs(v - 100 * q) <= 0.6)
        except Exception: ok = False
        if not ok: return f'con los datos {j + 1} da {v!r} y debía dar {q!r}'
    return ''
