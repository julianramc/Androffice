import json,subprocess,time,urllib.request,sys,os
model=sys.argv[1]
p=subprocess.Popen([os.path.abspath(sys.argv[2]),'-m',model,'--port','8080','-c','4096','-np','1','--jinja','--cache-ram','0'],stdout=open('log','w'),stderr=subprocess.STDOUT)
for _ in range(300):
    try: urllib.request.urlopen('http://127.0.0.1:8080/health'); break
    except Exception: time.sleep(1)
doc=("CONTRATO DE ARRENDAMIENTO. Entre Marta Lucía Ríos, arrendadora, y Andrés Felipe Gómez, arrendatario, se acuerda el arriendo del local 204 del edificio Los Cerros, en Medellín. "
"El canon mensual es de $1.850.000, pagadero los primeros cinco días de cada mes. El contrato inicia el 1 de febrero de 2027 y dura doce meses. El depósito es de un mes de canon y se devuelve en los treinta días siguientes a la entrega. "
"El arrendatario asume los servicios públicos y la administración, de $210.000 mensuales. Para terminar antes del plazo, cualquiera de las partes debe avisar por escrito con noventa días de anticipación; si no lo hace, paga una multa de dos cánones. "
"Se prohíbe subarrendar sin autorización escrita. Las reparaciones locativas son del arrendatario y las estructurales de la arrendadora. ")
cells='| City | Sales | Status |\n| A2 Bello | B2 120 | C2 Pagado |\n| A3 Medellin | B3 300 | C3 Pendiente |\n| A4 Envigado | B4 80 | C4 Pagado |\nThe formula goes into D1.'
S='You write formulas for Excel. You use English names of functions, commas between arguments, and only the cells you are given. You answer with one formula, which begins with =, and nothing else.'
F='The total of column B, from row 2 to 9: =SUM(B2:B9)\nHow many rows of column C say "Paid": =COUNTIF(C2:C9,"Paid")\nThe total of column D where column A is "North": =SUMIF(A2:A9,"North",D2:D9)\n\n'
C='You are a proofreader. You correct spelling, grammar and punctuation, and change nothing else. You never translate.'
def corr(t): return (C,f'Text:\n{t}\n\nWrite the text above without its mistakes, in Spanish. Write only the corrected text.')
Q='You answer questions about a document in Spanish, using only the given text. If the answer isn\'t in the text, say that the document doesn\'t tell it.'
tasks={
'corregir1':corr('Ayer fuimos ala playa y mi ermana se comio dos elados, pero nose acordaba donde abia dejado las yaves.'),
'corregir2':corr('Se les informa a los padres de familia que el examen de cinturones sera el dia sabado 14 de febrero, deven traer uniforme limpio y llegar 30 minutos antes haber si alcanzamos a terminar temprano.'),
'resumir':('You summarize documents. Write in Spanish. Use only facts from the text. Be brief.','Summarize the main points of this text in Spanish:\n\n'+doc),
'preguntar':(Q,f'Text:\n{doc}\n\nQuestion: ¿Cuánto pago en pesos si termino el contrato sin avisar a tiempo?\nAnswer in Spanish.'),
'no_esta':(Q,f'Text:\n{doc}\n\nQuestion: ¿Se permiten mascotas?\nAnswer in Spanish.'),
'traducir':('You are a professional translator into English. You always write in English.','Text:\nPara terminar antes del plazo, cualquiera de las partes debe avisar por escrito con noventa días de anticipación; si no lo hace, paga una multa de dos cánones.\n\nTranslate the text above into English. Write only the English translation.'),
'formula1':(S,F+cells+'\n\nWrite the formula for this: el total de ventas de las que dicen Pagado'),
'formula2':(S,F+cells+'\n\nWrite the formula for this: el promedio de ventas'),
'datos':('You find facts in documents. You copy them as the text has them. You never make anything up.',f'Text:\n{doc}\n\nFill in this list with what the text above says. If it doesn\'t say it, write "-".\nPrimera parte:\nSegunda parte:\nFecha de inicio:\nValor:\nPreaviso para terminarlo:\nMultas:\nLugar y fecha de firma:'),
'diapositivas':('You make presentations. Write in Spanish. Use only facts from the text.','Make the slides of a presentation in Spanish about the text below: four to eight slides, each with a title and three to five short points. Write them like this:\n# Title of the presentation\n## Title of the slide\n- point\n- point\n\nText:\n'+doc),
}
rss=lambda:[l.strip() for l in open(f'/proc/{p.pid}/status') if l.startswith(('VmRSS','RssAnon','RssFile'))]
tot=0
print('=====',model)
for n,(s,u) in tasks.items():
    b={'messages':[{'role':'system','content':s},{'role':'user','content':u}],'temperature':0.2,'top_k':20,'seed':1,'max_tokens':900,'reasoning_effort':'none','chat_template_kwargs':{'enable_thinking':False}}
    t=time.time(); r=json.load(urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:8080/v1/chat/completions',json.dumps(b).encode(),{'Content-Type':'application/json'}))); d=time.time()-t; tot+=d
    print(f'--- {n} {d:.1f}s lee {r["timings"]["prompt_n"]} fichas {r["timings"]["prompt_per_second"]:.0f}/s escribe {r["timings"]["predicted_per_second"]:.1f}/s\n'+r['choices'][0]['message']['content'],flush=True)
print('TOTAL',round(tot),*rss()); p.kill()
