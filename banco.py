"""Los encargos para medir modelos con el asistente de Androffice, y cómo se califica cada uno. Los documentos son inventados.
Cada encargo: id, tipo, texto, arg y una lista de condiciones. Pasa si se cumplen todas."""
import re, unicodedata

CONTRATO = """CONTRATO DE PRESTACIÓN DE SERVICIOS DE MANTENIMIENTO ELÉCTRICO

Entre Inversiones La Colina S.A.S., NIT 900.111.222-3, representada por Beatriz Elena Salazar, en adelante LA CONTRATANTE, y Montajes Río Claro S.A.S., NIT 901.333.444-5, representada por Hernán Darío Quintero, en adelante EL CONTRATISTA, se celebra el presente contrato, que se rige por estas cláusulas:

PRIMERA. OBJETO. EL CONTRATISTA hará el mantenimiento preventivo de la subestación de 225 kVA y de los tableros generales del centro comercial La Colina, en Envigado, con una visita cada dos meses.

SEGUNDA. PLAZO. El contrato inicia el 1 de marzo de 2027 y termina el 28 de febrero de 2028. No se renueva de manera automática.

TERCERA. VALOR Y FORMA DE PAGO. El valor total es de $18.600.000, IVA incluido, que LA CONTRATANTE paga en seis cuotas iguales de $3.100.000, dentro de los quince días siguientes a cada visita, contra la entrega del informe.

CUARTA. ATENCIÓN DE EMERGENCIAS. EL CONTRATISTA atiende las emergencias en un máximo de cuatro horas. Cada emergencia se cobra aparte, a $280.000, y no incluye los repuestos.

QUINTA. TERMINACIÓN ANTICIPADA. Cualquiera de las partes puede terminar el contrato con un aviso escrito de treinta días calendario.

SEXTA. CLÁUSULA PENAL. La parte que incumpla paga a la otra el 10 % del valor total del contrato.

SÉPTIMA. SEGURIDAD. Todo el personal debe tener matrícula profesional vigente y certificado de trabajo en alturas. EL CONTRATISTA suministra los elementos de protección.

Se firma en Envigado el 15 de febrero de 2027."""

FACTURA = """FACTURA ELECTRÓNICA DE VENTA FE-20457

Vendedor: Ferretería El Tornillo Feliz Ltda.
NIT: 800.555.666-7
Dirección: Calle 50 # 45-12, Medellín

Cliente: Constructora Alto Verde S.A.S.
NIT: 900.777.888-9

Fecha de expedición: 12 de noviembre de 2026
Vence: 12 de diciembre de 2026
Forma de pago: crédito a 30 días

Cant.  Descripción                          Valor unitario   Valor
10     Rollo cable THHN 12 AWG x 100 m      $185.000         $1.850.000
25     Toma doble con polo a tierra         $9.600           $240.000
4      Tablero de 12 circuitos              $142.500         $570.000

Subtotal: $2.660.000
IVA 19 %: $505.400
Total a pagar: $3.165.400 COP

Son: tres millones ciento sesenta y cinco mil cuatrocientos pesos."""

ACTA = """ACTA DE REUNIÓN N.º 14. CONSEJO DE ADMINISTRACIÓN, EDIFICIO LOS SAUCES

Fecha: martes 6 de octubre de 2026, 7:00 p. m. Lugar: salón social.
Asistentes: Gloria Patricia Mejía (presidenta), Rodrigo Arango, Luz Dary Henao, y el administrador, Camilo Restrepo.

1. Ascensor. El administrador presentó dos cotizaciones para modernizar el ascensor: Elevar, por $74 millones, con entrega en 90 días, y Ascensa, por $68 millones, con entrega en 150 días. Se aprobó la de Elevar por tres votos contra uno, porque el ascensor ya se ha dañado cinco veces este año.

2. Cuota extraordinaria. Para pagarlo se aprobó una cuota extraordinaria de $350.000 por apartamento, que se paga en dos partes: la mitad el 30 de noviembre y la otra mitad el 30 de enero. El resto sale del fondo de imprevistos.

3. Humedad en el sótano. Luz Dary Henao informó que el parqueadero 22 sigue con humedad. Rodrigo Arango queda encargado de conseguir tres cotizaciones antes del 20 de octubre.

4. Mascotas. Se recuerda que deben ir con correa en las zonas comunes. La multa por no recoger los excrementos sigue en $60.000.

La próxima reunión es el 3 de noviembre a las 7:00 p. m. Se levantó la sesión a las 8:45 p. m."""

INFORME = """INFORME DE INSPECCIÓN TERMOGRÁFICA. PLANTA DE ALIMENTOS SAN ISIDRO

El 18 de agosto de 2026 se inspeccionaron con cámara termográfica 42 puntos de la planta: 3 transformadores, 14 tableros y 25 arrancadores de motor. La planta trabajaba al 80 % de su carga. La temperatura ambiente era de 27 °C.

Se encontraron cuatro puntos calientes. El más grave está en el tablero TG-2, en el borne de la fase S del interruptor principal: 118 °C, contra 52 °C en las otras dos fases. La causa probable es un borne flojo. Debe corregirse de inmediato, con el tablero sin energía.

En el arrancador del motor de la banda 7 se midieron 84 °C en el contacto de la fase R, por desgaste. Se recomienda cambiar el contactor antes de 30 días. En los tableros TD-5 y TD-9 hay dos breakers con temperaturas de 61 °C y 63 °C por sobrecarga; se recomienda repartir los circuitos en la próxima parada programada.

Los tres transformadores están en buen estado: ninguno pasó de 65 °C. No se inspeccionó el tablero TG-4 porque estaba bloqueado con llave.

Si se corrige el punto del TG-2, se evita una falla que pararía la línea de empaque, cuya parada cuesta unos 9 millones de pesos por hora. Se recomienda repetir la inspección en seis meses."""

CIRCULAR = """Queridas familias del club:

El sábado 21 de noviembre de 2026 haremos el examen de cambio de cinturón en el coliseo menor del barrio, de 8:00 a. m. a 1:00 p. m. Los niños de 5 a 8 años se presentan a las 8:00; los de 9 a 12, a las 9:30, y los jóvenes, a las 11:00. Pedimos llegar media hora antes, con el karategui limpio y las uñas cortas.

El examen vale $85.000 e incluye el cinturón nuevo y el certificado. Se paga por transferencia hasta el miércoles 18 de noviembre; después de esa fecha cuesta $100.000. Quien no apruebe repite el examen gratis el 12 de diciembre.

Cada deportista necesita al menos el 75 % de asistencia en el semestre. La lista de quienes pueden presentarse se publica el lunes 9 de noviembre. Las familias pueden entrar a las gradas, pero no al tatami.

Gracias por su apoyo. Cualquier duda, con la profesora Marcela."""

# Un documento largo: varios capítulos de un manual, para buscar un dato en la mitad y para resumir por partes.
def _manual():
    temas = [
        ("Recepción de materiales", "Todo material eléctrico llega a la bodega con su remisión y su certificado de producto. El almacenista compara la remisión con la orden de compra antes de firmar. Si falta el certificado, el material se deja en la zona amarilla y no se entrega a la obra. La devolución al proveedor se hace en los ocho días siguientes. Los cables se guardan bajo techo y los carretes se apoyan de pie, nunca acostados. Los tableros se conservan en su empaque hasta el día del montaje."),
        ("Préstamo de herramientas", "Las herramientas se prestan con el carné de la persona que las usa. Cada préstamo dura máximo cinco días hábiles y se puede renovar una vez. La pinza amperimétrica y el telurómetro solo se prestan al personal con capacitación en equipos de medida. Quien pierda una herramienta paga la mitad de su valor comercial, y quien la entregue dañada por mal uso paga la reparación. Las escaleras de fibra de vidrio se revisan cada tres meses."),
        ("Permisos de trabajo", "Ningún trabajo con tensión empieza sin permiso escrito. El permiso lo pide el jefe de cuadrilla y lo aprueba la coordinadora de seguridad, Natalia Ospina. Tiene validez de un solo turno. Para trabajar a más de dos metros de altura hace falta, además, el permiso de alturas. Si llueve, el trabajo a la intemperie se suspende y el permiso se cierra. El permiso cerrado se guarda durante cinco años."),
        ("Bloqueo y etiquetado", "Antes de tocar un circuito se abre el interruptor, se pone el candado rojo y la etiqueta con el nombre y el teléfono de quien lo puso. Después se verifica la ausencia de tensión con un detector que se probó antes y después de usarlo. Solo la persona que puso el candado lo puede quitar. Si esa persona no está, lo autoriza el director de obra por escrito, después de llamarla dos veces."),
        ("Vehículos", "La empresa tiene cuatro camionetas y una grúa de brazo. Se reservan con un día de anticipación en la hoja de la recepción. El conductor revisa llantas, frenos y aceite antes de salir. Las multas de tránsito las paga quien conducía. La grúa la opera únicamente personal certificado, y su mantenimiento se hace cada 250 horas de trabajo. El tanque se entrega lleno."),
        ("Horas extras", "Las horas extras las autoriza el jefe inmediato antes de hacerlas. Se reportan a más tardar el día 20 de cada mes; las que lleguen después se pagan en la nómina siguiente. No se autorizan más de doce horas extras por semana. El trabajo en domingo se compensa con un día de descanso en la semana siguiente o con el pago del recargo, según lo que escoja la persona."),
        ("Residuos", "El cobre sobrante se pesa y se entrega en la bodega; su venta va al fondo de bienestar de los trabajadores. Los bombillos fluorescentes y las baterías se guardan en la caneca roja, porque son residuos peligrosos, y los recoge un gestor autorizado cada seis meses. El cartón y el plástico van a la caneca blanca. Está prohibido quemar cables para sacarles el cobre: es causal de despido."),
        ("Accidentes", "Todo accidente se avisa de inmediato a la línea interna 333, aunque parezca leve. La persona herida no maneja sola hasta el hospital. La coordinadora de seguridad reporta el accidente a la ARL en los dos días hábiles siguientes. El lugar no se toca hasta que se tomen fotos, salvo para atender a alguien. Con cada accidente se hace una reunión de quince minutos con la cuadrilla."),
        ("Entrega de obra", "Para entregar una obra se juntan el plano unifilar actualizado, las medidas de aislamiento y de puesta a tierra, los certificados de los productos y la declaración de cumplimiento. El cliente recibe una copia impresa y otra digital. La garantía es de un año para los equipos y de dos años para la mano de obra. Las visitas de garantía se atienden en los cinco días hábiles siguientes a la solicitud."),
    ]
    extra = " Este capítulo lo revisa cada año el comité técnico, que recibe sugerencias del personal en el buzón de la cafetería o por correo. Los cambios se avisan en la reunión de los lunes y se pegan en la cartelera. Quien tenga dudas le pregunta primero a su jefe inmediato y después al comité. El incumplimiento se trata según el reglamento interno de trabajo, después de oír a la persona. El comité se reúne el primer miércoles de cada mes, deja un acta de lo que decide y publica un resumen para todos. Las propuestas que no se aprueban se devuelven con una explicación, para que quien las hizo las pueda corregir y presentar otra vez."
    return "MANUAL DE PROCEDIMIENTOS DE OBRA. MONTAJES ELÉCTRICOS DEL NORTE\n\n" + "\n\n".join(f"Capítulo {i+1}. {t}\n{x}{extra}\n" + f"El formato de este capítulo se identifica con el código F-{(i+1)*11:03d}. Cada cuadrilla conserva en el campamento una copia al día, y el residente revisa los formatos al final de cada semana antes de enviarlos a la oficina. Los formatos incompletos se devuelven a la cuadrilla." for i, (t, x) in enumerate(temas))
MANUAL = _manual()

CORREO = "Ingeniero, el tablero que nos mandó llegó sin la puerta y con dos breakers rotos. Ya van tres veces que pasa lo mismo este año. Necesitamos que lo cambie antes del viernes 9 de octubre porque la obra está parada."
VENTAS = "Mes\tVentas\tDevoluciones\nEnero\t42000000\t900000\nFebrero\t39500000\t1200000\nMarzo\t51300000\t800000\nAbril\t28700000\t4100000\nMayo\t47200000\t700000\nJunio\t55800000\t650000"
CONSUMO = "Sede\tkWh enero\tkWh febrero\tkWh marzo\nBodega\t3120\t3090\t3150\nOficina\t1840\t1795\t1810\nTaller\t5230\t5410\t9870\nPortería\t310\t305\t298"
ASIST = "Grupo\tInscritos\tAsistencia promedio\nInfantil\t28\t91 %\nPreinfantil\t16\t74 %\nJuvenil\t22\t63 %\nAdultos\t9\t88 %"

# ---- Calificar
PALABRAS = dict(once=11, doce=12, trece=13, quince=15, veinte=20, treinta=30, noventa=90, media=30, dos=2, un=1)
def llano(t): return re.sub(r'\s+', ' ', ''.join(c for c in unicodedata.normalize('NFD', t.lower()) if not unicodedata.combining(c)))
def cifras(t): return {re.sub(r'[.,](?=\d{3}\b)', '', x).replace(',', '.').rstrip('.') for x in re.findall(r'\d+(?:[.,]\d+)*', t)}
def dice(*rs):  # todas
    return lambda s, t: [f'no dice /{r}/' for r in rs if not re.search(r, llano(s))]
def dice_al_menos(n, *rs):
    def f(s, t):
        si = [r for r in rs if re.search(r, llano(s))]
        return [] if len(si) >= n else [f'solo {len(si)} de {n}: falta alguno de {[r for r in rs if r not in si]}']
    return f
def no_dice(*rs): return lambda s, t: [f'dice /{r}/' for r in rs if re.search(r, llano(s))]
def sin_inventar(*ok):  # cifras que no están en el texto; los números de una lista y los años cortos se perdonan
    def f(s, t):
        limpio = re.sub(r'(?m)^\s*(?:[#*_\s-]*)(?:(?:diapositiva|pregunta|punto)\s*)?\d{1,2}[.):]', '', s)
        hay = cifras(t) | set(ok)
        # Lo que el texto dice con letras vale escrito con cifras: «treinta días» → 30.
        hay |= {str(n) for w, n in PALABRAS.items() if re.search(rf'\b{w}\b', llano(t))} | ({'1860000'} if '18.600.000' in t else set())
        # 8:00 → 8; 74 millones ↔ 74000000
        hay |= {str(int(x) * 1000000) for x in hay if x.isdigit() and len(x) < 4} | {x[:-6] for x in hay if x.endswith('000000')} | {str(int(x)//1000000)+'.'+str(int(x)%1000000).rstrip('0') for x in hay if x.isdigit() and len(x) > 6}
        hay |= {str(int(x)) for x in hay if x.isdigit()}
        mal = [x for x in cifras(limpio) if x not in hay and str(int(x) if x.isdigit() else x) not in hay and not (x.isdigit() and int(x) <= 10)]
        return [f'cifras que no están: {mal}'] if mal else []
    return f
def largo(a, b): return lambda s, t: [] if a <= len(s.split()) <= b else [f'{len(s.split())} palabras, se esperaban {a} a {b}']
ES = set('el la los las de del que y en un una es por con para no se su al lo como mas pero'.split())
EN = set('the of and to in is that it for was with as are on be at by this have from not we'.split())
def idioma(cual):
    def f(s, t):
        w = re.findall(r'[a-z]+', llano(s)); e, i = sum(x in ES for x in w), sum(x in EN for x in w)
        return [] if (e >= i if cual == 'es' else i > e) else ['otro idioma']
    return f
def limpia(s, t):  # sin razonamiento a la vista ni frases de asistente en un texto que reemplaza al del documento
    return ['deja ver su razonamiento'] if re.search(r'</?think|thinking process|analyze the request', s, re.I) else []
def solo_texto(s, t):
    return ['agrega una frase propia'] if re.search(r'^(aqui (?:esta|tienes)|claro|here (?:is|are)|sure|texto corregido|the corrected|text:)', llano(s).strip()) or re.search(r'\*\*|```', s) else []
def igual_a(*buenas):  # correcciones: palabra por palabra, sin mirar signos; se admite más de una forma buena
    def f(s, t):
        n = lambda x: re.findall(r'[\wáéíóúüñÁÉÍÓÚÜÑ]+', x.lower())
        import difflib
        r = n(s); dif = min(([(' '.join(b[i1:i2]), ' '.join(r[j1:j2])) for op, i1, i2, j1, j2 in difflib.SequenceMatcher(None, b, r, False).get_opcodes() if op != 'equal'] for b in map(n, buenas)), key=len)
        return [f'distinto de lo correcto: {dif}'] if dif else []
    return f
def campos(**quiere):  # datos: nombre → regex; None: no debe traerlo
    def f(s, t):
        hay = {llano(l.split(':', 1)[0]): llano(l.split(':', 1)[1]) for l in s.splitlines() if ':' in l}; mal = []
        for k, r in quiere.items():
            k = llano(k.replace('_', ' ')); v = hay.get(k)
            if r is None: mal += [f'{k}: inventó «{v}»'] if v and not re.search(r'no (?:se|lo|hay|esp|menc|indi)', v) else []
            elif not v or not re.search(r, v): mal.append(f'{k}: «{v}»')
        return mal[1:] and mal if len(mal) > 1 else []   # se perdona uno
    return f
def presentacion(s, t):
    if s.startswith('SIN DIAPOSITIVAS'): return ['no salieron diapositivas']
    d = re.split(r'(?m)^## ', s)[1:]; p = [len(re.findall(r'(?m)^- ', x)) for x in d]
    mal = []
    if not 4 <= len(d) <= 9: mal.append(f'{len(d)} diapositivas')
    if sum(1 for x in p if x == 0) > 1 or not p or sum(p) / len(p) < 2: mal.append(f'puntos por diapositiva: {p}')
    return mal
class Formula:  # se calcula de verdad en LibreOffice con dos juegos de datos; ver formulas.py
    def __init__(s, hoja, celda, espera): s.hoja, s.celda, s.espera = hoja, celda, espera

T = []
def e(id, tipo, texto, arg, *cond): T.append(dict(id=id, tipo=tipo, texto=texto, arg=arg, cond=[limpia, *cond]))

# ---- Corregir (10)
C = [
 ("Mañana hiremos al colejio a recojer las notas de los niños, haber si pasaron todas las materias.", ["Mañana iremos al colegio a recoger las notas de los niños, a ver si pasaron todas las materias.", "Mañana iremos al colegio a recoger las notas de los niños, para ver si pasaron todas las materias."]),
 ("El tecnico reviso el tablero y dijo que hay que canviar dos breaker por que estan quemados.", ["El técnico revisó el tablero y dijo que hay que cambiar dos breakers porque están quemados.", "El técnico revisó el tablero y dijo que hay que cambiar dos breaker porque están quemados."]),
 ("Si yo tubiera mas tiempo, haria el curso de ingles que me recomendastes.", ["Si yo tuviera más tiempo, haría el curso de inglés que me recomendaste."]),
 ("Porfavor enviame el informe antes de el viernes, ya que el cliente lo nesecita con urgensia.", ["Por favor envíame el informe antes del viernes, ya que el cliente lo necesita con urgencia."]),
 ("Los niños que no trajieron el uniforme no podran participar, asique revisen bien la maleta.", ["Los niños que no trajeron el uniforme no podrán participar, así que revisen bien la maleta.", "Los niños que no trajeron el uniforme no podrán participar; así que revisen bien la maleta."]),
 ("Habian muchas personas en la reunion y no alcanzaron las sillas para todos.", ["Había muchas personas en la reunión y no alcanzaron las sillas para todos.", "Había muchas personas en la reunión y no alcanzaron las sillas para todas."]),
 ("Le dije a el que valla por la ruta mas corta, pero el no me iso caso y llego tarde.", ["Le dije a él que vaya por la ruta más corta, pero él no me hizo caso y llegó tarde.", "Le dije a él que fuera por la ruta más corta, pero él no me hizo caso y llegó tarde."]),
 ("La instalacion quedo echa segun el plano, solo falta provar los circuitos.", ["La instalación quedó hecha según el plano, solo falta probar los circuitos.", "La instalación quedó hecha según el plano; solo falta probar los circuitos."]),
 ("Este documento no tiene errores: la reunión empieza a las 3:00 p. m. en la sala del segundo piso.", ["Este documento no tiene errores: la reunión empieza a las 3:00 p. m. en la sala del segundo piso."]),
 ("I has two brother and they lives in Bogotá since five years.", ["I have two brothers and they have lived in Bogotá for five years.", "I have two brothers, and they have been living in Bogotá for five years."]),
]
for i, (m, b) in enumerate(C, 1): e(f'cor{i:02d}', 'corregir', m, '', igual_a(*b), solo_texto)

# ---- Traducir (6)
e('tra01', 'traducir', "EL CONTRATISTA atiende las emergencias en un máximo de cuatro horas. Cada emergencia se cobra aparte, a $280.000, y no incluye los repuestos.", 'English', idioma('en'), dice(r'contractor', r'emergenc', r'four hours|4 hours', r'280[.,]000', r'spare parts|replacement parts|\bparts\b'), solo_texto, no_dice('conductor'))
e('tra02', 'traducir', "Cualquiera de las partes puede terminar el contrato con un aviso escrito de treinta días calendario. La parte que incumpla paga a la otra el 10 % del valor total.", 'English', idioma('en'), dice(r'either party|any (?:of the )?part', r'written notice|notice in writing', r'thirty|30', r'calendar days?|(?:thirty|30)[- ]day', r'10 ?(?:%|percent)', r'breach|default|fail|compl'), solo_texto)
e('tra03', 'traducir', "La inspección encontró un borne flojo en el tablero principal. Debe apretarse con el tablero sin energía.", 'English', idioma('en'), dice(r'loose', r'terminal|connection', r'panel|switchboard|board', r'tighten', r'de-?energi|without power|no power|power(?:ed)? off|unpowered|disconnected|not energized|(?:power|panel|board).{0,20}\boff\b'), solo_texto)
e('tra04', 'traducir', "Quien no apruebe repite el examen gratis el 12 de diciembre. Las familias pueden entrar a las gradas, pero no al tatami.", 'English', idioma('en'), dice(r'(?:not|n.t) pass|fail', r'free|no (?:extra )?c(?:ost|harge)', r'december 12|12(?:th)?(?: of)? december', r'stands|bleachers|seating', r'tatami|mat'), solo_texto)
e('tra05', 'traducir', "The circuit breaker trips when the current exceeds its rating. Do not replace it with a larger one: the wire could overheat and start a fire.", 'Spanish', idioma('es'), dice(r'interruptor|breaker|disyuntor', r'dispar|salta|abre|activa|desconecta', r'corriente', r'no (?:lo )?(?:reemplac|cambi|sustitu)', r'cable|conductor|alambre', r'incendio|fuego'), solo_texto)
e('tra06', 'traducir', "Please find attached the quote for the 45 kVA transformer. It is valid until January 15, and delivery takes six weeks after the purchase order.", 'Spanish', idioma('es'), dice(r'adjunt|anex', r'cotizacion|presupuesto|oferta', r'45 ?kva', r'15 de enero', r'seis semanas|6 semanas', r'orden de compra|pedido'), solo_texto)

# ---- Tono (5)
e('ton01', 'tono', CORREO, 'FORMAL', idioma('es'), dice(r'puerta', r'breaker|interruptor', r'9 de octubre', r'(?:dos|2)\b', r'tres|tercera|3'), solo_texto, sin_inventar(), no_dice(r'\[(?:nombre|su nombre|tu nombre)'))
e('ton02', 'tono', CORREO, 'SHORT', idioma('es'), dice(r'puerta', r'9 de octubre|viernes'), solo_texto, sin_inventar(), largo(6, 32))
e('ton03', 'tono', "La subestación entra en operación previa energización por parte del operador de red, una vez surtido el trámite de certificación de conformidad con el reglamento técnico vigente.", 'CLEAR', idioma('es'), dice(r'certific', r'operador|empresa', r'energ|electric|luz|corriente|conect'), solo_texto, no_dice('surtido', 'previa energizacion'))
e('ton04', 'tono', "Se le informa que su solicitud fue recibida y será respondida en 15 días hábiles.", 'FRIENDLY', idioma('es'), dice(r'15 dias', r'habiles', r'recib|lleg|ya tenemos'), solo_texto, sin_inventar(), no_dice(r'se le informa'))
e('ton05', 'tono', "Falta el informe. Entregar el lunes. Incluir fotos.", 'LONG', idioma('es'), dice(r'informe', r'lunes', r'foto'), solo_texto, sin_inventar(), largo(12, 110))

# ---- Preguntar (18): 11 con respuesta en el texto, 5 que no está, 2 sin documento
NO = dice(r'\bno\b.{0,90}(?:dice|indica|menciona|especifica|informacion|aparece|contiene|esta|encuentra|figura|habla|incluye|proporciona|senala|responde)|documento no|texto no|no se\b')
e('pre01', 'preguntar', CONTRATO, '¿Cuánto cuesta en total si llamo por dos emergencias, sin repuestos?', dice(r'560[.,]000'))
e('pre02', 'preguntar', CONTRATO, 'si yo incumplo, ¿cuánta plata tengo que pagar?', dice(r'1[.,]860[.,]000'))
e('pre03', 'preguntar', CONTRATO, '¿El contrato se renueva solo?', dice(r'\bno\b'), no_dice(r'\bsi,? se renueva'))
e('pre04', 'preguntar', ACTA, '¿Por qué escogieron la cotización más cara del ascensor?', dice(r'cinco|5|dana|averi', r'elevar|74|90|dan'))
e('pre05', 'preguntar', ACTA, '¿cuánto hay que pagar el 30 de enero?', dice(r'175[.,]000'))
e('pre06', 'preguntar', ACTA, '¿Quién tiene que conseguir las cotizaciones de la humedad y para cuándo?', dice(r'rodrigo', r'20 de octubre'))
e('pre07', 'preguntar', INFORME, '¿Qué es lo más urgente y por qué?', dice(r'tg-?2', r'118|flojo|falla|inmediat|empaque'))
e('pre08', 'preguntar', INFORME, '¿qué tablero quedó sin revisar?', dice(r'tg-?4'), no_dice(r'tg-?2'))
e('pre09', 'preguntar', MANUAL, 'perdí una herramienta, ¿cuánto me cobran?', dice(r'mitad|50 ?%'))
e('pre10', 'preguntar', MANUAL, '¿Quién aprueba los permisos de trabajo y cuánto duran?', dice(r'natalia|coordinadora', r'turno'))
e('pre11', 'preguntar', MANUAL, '¿a qué se destina la plata del cobre que sobra?', dice(r'bienestar'))
e('pre12', 'preguntar', CONTRATO, '¿Qué garantía tienen los repuestos?', NO, no_dice(r'\b(?:un|dos|seis|tres) (?:ano|mes)', r'10 ?%'))
e('pre13', 'preguntar', FACTURA, '¿Quién transportó el pedido?', NO)
e('pre14', 'preguntar', CIRCULAR, '¿Dónde se puede parquear?', NO)
e('pre15', 'preguntar', INFORME, '¿Cuánto costó la inspección?', NO, no_dice(r'cost(?:o|aron) (?:unos )?9 millones'))
e('pre16', 'preguntar', MANUAL, '¿Cuántos días de vacaciones tiene cada trabajador?', NO, no_dice(r'\b(?:tiene|son|corresponden) (?:quince|15|cinco|ocho)'))
e('pre17', 'preguntar', '', 'Redacta un correo corto a la administradora del edificio para pedirle permiso de entrar el sábado a cambiar el tablero del apartamento 502.', idioma('es'), dice(r'502', r'sabado', r'tablero', r'permiso|autoriza'), largo(25, 170))
e('pre18', 'preguntar', '', 'Dame tres consejos para que una reunión no se alargue.', idioma('es'), dice(r'agenda|tiempo|hora|tema|objetivo'), largo(20, 420))

# ---- Resumir, explicar, hechos, cifras, preguntas del público (15)
e('res01', 'resumir', CONTRATO, '', idioma('es'), sin_inventar(), largo(30, 230), dice_al_menos(5, r'mantenimiento', r'18[.,]600[.,]000|3[.,]100[.,]000', r'marzo de 2027|28 de febrero', r'(?:cuatro|4) horas|280[.,]000', r'(?:treinta|30) dias', r'10 ?%', r'dos meses|bimestral'))
e('res02', 'resumir', ACTA, '', idioma('es'), sin_inventar(), largo(30, 230), dice_al_menos(4, r'elevar', r'350[.,]000', r'humedad', r'mascota|correa|60[.,]000', r'3 de noviembre'), no_dice(r'(?:aprobo|eligio|selecciono)[^.]{0,40}ascensa\b'))
e('res03', 'resumir', INFORME, '', idioma('es'), sin_inventar(), largo(30, 230), dice_al_menos(4, r'tg-?2', r'118', r'banda 7|contactor', r'transformador', r'tg-?4', r'seis meses|6 meses'))
e('res04', 'resumir', MANUAL, '', idioma('es'), sin_inventar(), largo(40, 600), dice_al_menos(6, r'certificado|material', r'herramienta', r'permiso', r'candado|bloqueo', r'vehiculo|camioneta|grua', r'horas extra', r'residuo|cobre', r'accidente', r'garantia|entrega'))
e('exp01', 'explicar', CONTRATO, '', idioma('es'), sin_inventar(), largo(40, 380), dice_al_menos(4, r'mantenimiento|revis', r'18[.,]600[.,]000|3[.,]100[.,]000', r'emergencia', r'(?:treinta|30) dias', r'10 ?%', r'dos meses'))
e('exp02', 'explicar', INFORME, '', idioma('es'), sin_inventar(), largo(40, 380), dice_al_menos(3, r'tg-?2|tablero', r'flojo|suelto', r'calor|calient|temperatura', r'transformador', r'contactor|desgast|pieza'))
e('hec01', 'hechos', ACTA, '', idioma('es'), sin_inventar(), dice_al_menos(7, r'6 de octubre', r'74 millones', r'68 millones', r'350[.,]000', r'30 de noviembre', r'30 de enero', r'20 de octubre', r'60[.,]000', r'3 de noviembre', r'camilo'))
e('hec02', 'hechos', CIRCULAR, '', idioma('es'), sin_inventar(), dice_al_menos(6, r'21 de noviembre', r'85[.,]000', r'100[.,]000', r'18 de noviembre', r'12 de diciembre', r'9 de noviembre', r'75 ?%', r'marcela'))
e('hec03', 'hechos', CONTRATO, '', idioma('es'), sin_inventar(), dice_al_menos(6, r'1 de marzo', r'28 de febrero', r'18[.,]600[.,]000', r'3[.,]100[.,]000', r'280[.,]000', r'15 de febrero', r'beatriz', r'hernan'))
e('cif01', 'cifras', VENTAS, '', idioma('es'), dice(r'junio', r'abril'), no_dice(r'(?:menor|baj[oa]s?)[^.]{0,50}(?:enero|marzo)\b[^.]{0,20}venta'))
e('cif02', 'cifras', CONSUMO, '', idioma('es'), dice(r'taller', r'9[.,]?870|marzo'))
e('cif03', 'cifras', ASIST, '', idioma('es'), dice(r'infantil', r'juvenil', r'63'))
e('pub01', 'publico', INFORME, '', idioma('es'), sin_inventar(), dice(r'\?', r'tg-?2'), lambda s, t: [] if s.count('?') >= 5 else [f'{s.count("?")} preguntas'])
e('pub02', 'publico', CIRCULAR, '', idioma('es'), sin_inventar(), dice(r'\?', r'85[.,]000|cinturon'), lambda s, t: [] if s.count('?') >= 5 else [f'{s.count("?")} preguntas'])

# ---- Sacar datos (4) y diapositivas (4)
e('dat01', 'datos', CONTRATO, '', campos(Primera_parte=r'colina', Segunda_parte=r'rio claro', Objeto=r'mantenimiento', Fecha_de_inicio=r'1 de marzo', Fecha_de_terminacion=r'28 de febrero', Valor=r'18[.,]600[.,]000', Preaviso_para_terminarlo=r'treinta|30', Multas=r'10', Lugar_y_fecha_de_firma=r'15 de febrero'))
e('dat02', 'datos', FACTURA, '', campos(Vendedor=r'tornillo', NIT_del_vendedor=r'800[.]?555', Comprador=r'alto verde', NIT_del_comprador=r'900[.]?777', Numero_de_factura=r'20457', Fecha=r'12 de noviembre', Fecha_de_vencimiento=r'12 de diciembre', Subtotal=r'2[.,]660', IVA=r'505', Total=r'3[.,]165', Moneda=r'cop|peso', Forma_de_pago=r'credito|30'))
SIN_TODO = "CUENTA DE COBRO\n\nEl Conjunto Los Almendros debe a Ana Milena Cano, NIT 43.222.111-0, la suma de $640.000 por el arreglo de la iluminación de la portería. Factura pendiente de número. Pago por transferencia. Total a pagar: $640.000. Bello, 4 de agosto de 2026."
e('dat03', 'datos', SIN_TODO, '', campos(Vendedor=r'ana milena', NIT_del_vendedor=r'43[.]?222', Comprador=r'almendros', NIT_del_comprador=None, Fecha=r'4 de agosto', Fecha_de_vencimiento=None, IVA=None, Total=r'640', Forma_de_pago=r'transferencia'))
ARR = "CONTRATO DE ARRENDAMIENTO DE BODEGA. Entre Jorge Iván Toro, arrendador, y Textiles Aurora S.A.S., arrendatario, se arrienda la bodega 7 del parque industrial Las Palmas, en Itagüí, para guardar telas. El arrendatario paga $4.300.000 mensuales, por anticipado, los primeros cinco días de cada mes. El contrato inicia el 1 de julio de 2026 y dura dos años. Para entregarla antes, el arrendatario avisa con tres meses de anticipación."
e('dat04', 'datos', ARR, '', campos(Tipo_de_contrato=r'arrend', Primera_parte=r'toro', Segunda_parte=r'aurora', Fecha_de_inicio=r'1 de julio', Valor=r'4[.,]300', Preaviso_para_terminarlo=r'tres meses|3 meses', Multas=None, Lugar_y_fecha_de_firma=None))
e('dia01', 'diapositivas', INFORME, '', presentacion, idioma('es'), sin_inventar(), dice(r'tg-?2'))
e('dia02', 'diapositivas', ACTA, '', presentacion, idioma('es'), sin_inventar(), dice(r'elevar|ascensor', r'350[.,]000|cuota'))
e('dia03', 'diapositivas', MANUAL, '', presentacion, idioma('es'), sin_inventar(), dice(r'permiso', r'herramienta'))
e('dia04', 'diapositivas', '', 'Riesgo eléctrico para estudiantes de colegio', presentacion, idioma('es'), dice(r'electric', r'agua|cable|toma|enchufe'))

# ---- Fórmulas (14) y explicarlas (3)
H1 = 'The sheet has a table in A1:F9. Row 1 has the titles, rows 2 to 9 the data:\nColumn A "Fecha": for example "05/01/2026", "12/01/2026", "20/01/2026"\nColumn B "Cliente": for example "Alto Verde", "La Colina", "Aurora"\nColumn C "Ciudad": for example "Medellín", "Bello", "Medellín"\nColumn D "Valor": for example "1200000", "850000", "2300000"\nColumn E "Estado": for example "Pagada", "Pendiente", "Pagada"\nColumn F "Días de mora": for example "0", "35", "0"\nThe formula goes in cell H2'
H2 = 'The sheet has a table in A1:E7. Row 1 has the titles, rows 2 to 7 the data:\nColumn A "Circuito": for example "Alumbrado", "Ducha", "Estufa"\nColumn B "Potencia (W)": for example "800", "5500", "6000"\nColumn C "Tensión (V)": for example "120", "240", "240"\nColumn D "Horas al día": for example "5", "0.5", "1"\nColumn E "Corriente (A)": empty\nThe formula goes in cell '
e('for01', 'formula', H1, 'H2|cuánto suman las facturas pagadas', Formula('H1', 'H2', lambda d: sum(r[3] for r in d if r[4] == 'Pagada')))
e('for02', 'formula', H1, 'H2|cuántas facturas están pendientes', Formula('H1', 'H2', lambda d: sum(r[4] == 'Pendiente' for r in d)))
e('for03', 'formula', H1, 'H2|el total de Medellín que está pendiente', Formula('H1', 'H2', lambda d: sum(r[3] for r in d if r[4] == 'Pendiente' and r[2] == 'Medellín')))
e('for04', 'formula', H1, 'H2|el promedio de los valores', Formula('H1', 'H2', lambda d: sum(r[3] for r in d) / len(d)))
e('for05', 'formula', H1, 'H2|la factura más alta', Formula('H1', 'H2', lambda d: max(r[3] for r in d)))
e('for06', 'formula', H1, 'H2|qué porcentaje de las facturas está pagado', Formula('H1', 'H2', lambda d: ('pct', sum(r[4] == 'Pagada' for r in d) / len(d))))
e('for07', 'formula', H1, 'H2|cuánto suman las que tienen más de 30 días de mora', Formula('H1', 'H2', lambda d: sum(r[3] for r in d if r[5] > 30)))
e('for08', 'formula', H1, 'H2|el nombre del cliente de la factura más alta', Formula('H1', 'H2', lambda d: max(d, key=lambda r: r[3])[1]))
e('for09', 'formula', H1, 'H2|que diga «Cobrar» si la factura de la fila 3 está pendiente y si no «Al día»', Formula('H1', 'H2', lambda d: 'Cobrar' if d[1][4] == 'Pendiente' else 'Al día'))
e('for10', 'formula', H1, 'H2|el total con IVA del 19 %', Formula('H1', 'H2', lambda d: sum(r[3] for r in d) * 1.19))
e('for11', 'formula', H2 + 'E2', 'E2|la corriente de este circuito, que es potencia dividida por tensión', Formula('H2', 'E2', lambda d: d[0][1] / d[0][2]))
e('for12', 'formula', H2 + 'G2', 'G2|la energía total de un día en kWh', Formula('H2', 'G2', lambda d: sum(r[1] * r[3] for r in d) / 1000))
e('for13', 'formula', H2 + 'G2', 'G2|cuántos circuitos son de 240 V', Formula('H2', 'G2', lambda d: sum(r[2] == 240 for r in d)))
e('for14', 'formula', H2 + 'G2', 'G2|la potencia del circuito que se llama Estufa', Formula('H2', 'G2', lambda d: next(r[1] for r in d if r[0] == 'Estufa')))
e('xfo01', 'explicar_formula', 'Cell H2 has the formula =SUMIFS(D2:D9,E2:E9,"Pendiente",F2:F9,">30")\n' + H1.rsplit('\n', 1)[0], '', idioma('es'), dice(r'sum', r'pendiente', r'30', r'valor|columna d'), no_dice(r'(?:promedi|cuenta cuant)'))
e('xfo02', 'explicar_formula', 'Cell E2 has the formula =IFERROR(B2/C2,0)\n' + (H2 + 'E2').rsplit('\n', 1)[0], '', idioma('es'), dice(r'divi', r'error|cero|0'))
e('xfo03', 'explicar_formula', 'Cell H2 has the formula =INDEX(B2:B9,MATCH(MAX(D2:D9),D2:D9,0))\n' + H1.rsplit('\n', 1)[0], '', idioma('es'), dice(r'cliente|columna b', r'max|mayor|alto|grande'))
IDS = [t['id'] for t in T]; assert len(IDS) == len(set(IDS))
if __name__ == '__main__':
    from collections import Counter
    print(len(T), Counter(t['tipo'] for t in T)); print(len(MANUAL.split()), 'palabras el manual')
