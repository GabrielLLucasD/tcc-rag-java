"""Candidatos documentais com proveniência. Não simula revisão humana."""
import argparse, collections, hashlib, json, random, re, time, urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent
PAGES = json.loads((ROOT / 'fontes-extraidas.json').read_text(encoding='utf-8'))
DOCS = {'lazzaro':'45465-Lazzaro-final.pdf','silva':'46010-Silva-final.pdf',
        'valio':'45935-Valio-final.pdf','guia':'guia-alimentar-para-a-populacao-brasileira_2014-1.pdf','emag':'EMAG.pdf'}
TYPES = ['factual','enumeracao','numerica','comparacao','explicacao','aplicacao']

def api(path, body=None, timeout=900):
    req=urllib.request.Request('http://localhost:11434'+path,
        data=None if body is None else json.dumps(body,ensure_ascii=False).encode(),
        headers={'Content-Type':'application/json'})
    with urllib.request.urlopen(req,timeout=timeout) as r:return json.load(r)

def clean(text):
    return re.sub(r'(\w)-\s+(\w)',r'\1\2',text)

def page_pool(doc):
    ranges={'lazzaro':range(2,11),'silva':range(2,11),'valio':range(2,15),
            'guia':list(range(17,25))+list(range(26,52))+list(range(54,90))+list(range(93,102))+list(range(104,124))+list(range(126,131)),
            'emag':range(13,90)}
    return [dict(p,text=clean(p['text'])) for p in PAGES if p['file']==DOCS[doc] and p['pdf_page'] in ranges[doc] and len(p['text'])>700]

def slots():
    rng=random.Random(42); out=[]; counters=collections.Counter()
    allocation={'lazzaro':[4,3,1,4,3,2],'silva':[3,2,2,3,4,3],'valio':[3,3,1,3,3,3],
                'guia':[10,8,4,10,10,8],'emag':[10,8,4,10,10,8]}
    for doc,counts in allocation.items():
        corpus='astronomia' if doc in ('lazzaro','silva','valio') else ('alimentacao' if doc=='guia' else 'acessibilidade')
        pool=page_pool(doc);rng.shuffle(pool)
        tasks=[]
        for typ,count in zip(TYPES,counts):tasks.extend([typ]*count)
        rng.shuffle(tasks)
        for i,typ in enumerate(tasks):
            counters[corpus]+=1
            out.append({'question_id':{'astronomia':'AST','alimentacao':'ALI','acessibilidade':'ACE'}[corpus]+f'{counters[corpus]:03}',
                        'corpus_id':corpus,'document':doc,'split':'final','type':typ,'page':pool[i%len(pool)]})
    # Definir formulação e exigência de evidências por base/tipo antes da geração.
    for corpus in ('astronomia','alimentacao','acessibilidade'):
        for typ in TYPES:
            group=[s for s in out if s['corpus_id']==corpus and s['type']==typ]
            rng.shuffle(group)
            for i,s in enumerate(group):
                s['formulation']='parafraseada' if i<len(group)//2 else 'proxima'
                s['evidence_requirement']='multipla' if i<{'factual':0,'enumeracao':2,'numerica':0,'comparacao':5,'explicacao':4,'aplicacao':4}[typ] else 'unica'
    # Piloto em páginas/seções distintas quando possível, itens nunca copiados ao final.
    for corpus,doc in [('astronomia','lazzaro'),('alimentacao','guia'),('acessibilidade','emag')]:
        pool=page_pool(doc)
        for i,typ in enumerate(TYPES):
            out.insert(0,{'question_id':{'astronomia':'AST','alimentacao':'ALI','acessibilidade':'ACE'}[corpus]+f'-P{i+1:02}',
                         'corpus_id':corpus,'document':doc,'split':'pilot','type':typ,'page':pool[-1-i],
                         'formulation':'parafraseada' if i%2 else 'proxima','evidence_requirement':'unica'})
    return out

def passages(slot):
    p=slot['page'];text=p['text']
    # Passagens adjacentes não sobrepostas, preservando página e texto de origem.
    sentences=re.split(r'(?<=[.!?])\s+',text)
    chunks=[];current=''
    for sentence in sentences:
        if len(current)+len(sentence)>1300 and len(current)>450:
            chunks.append(current);current=''
        current+=((' ' if current else '')+sentence)
    if len(current)>300:chunks.append(current)
    # Ignorar o resumo e cabeçalhos quando possível, sem gerar evidência fictícia.
    index=(int(re.sub(r'\D','',slot['question_id']))+len(slot['type']))%max(1,len(chunks))
    selected=[chunks[index]] if chunks else [text[:1800]]
    if slot['evidence_requirement']=='multipla':
        if len(chunks)>1:selected.append(chunks[(index+1)%len(chunks)])
        else:
            pool=page_pool(slot['document']);other=pool[(pool.index(p)+1)%len(pool)] if p in pool else pool[0]
            return [{'id':slot['question_id']+'-E1','file':p['file'],'pdf_page':p['pdf_page'],'text':selected[0]},
                    {'id':slot['question_id']+'-E2','file':other['file'],'pdf_page':other['pdf_page'],'text':other['text'][:1400]}]
    return [{'id':slot['question_id']+f'-E{i+1}','file':p['file'],'pdf_page':p['pdf_page'],'text':t} for i,t in enumerate(selected)]

INSTRUCTIONS='''Elabore candidatos de perguntas em português para avaliar recuperação documental.
Use SOMENTE as passagens de cada item. Não misture fontes de itens diferentes.
Para cada id, produza uma pergunta, resposta de referência curta e lista de 1 a 3 pontos obrigatórios.
Respeite o tipo solicitado: factual identifica um fato/definição; enumeração pede uma lista delimitada de até 4 itens; numérica pede um valor substantivo e unidade; comparação distingue dois conceitos; explicação pede motivo/processo explícito; aplicação apresenta cenário mínimo e aplica uma regra explícita.
Não perguntar autor, título, página, bibliografia, data da publicação ou ISBN. Não pedir cálculos nem conhecimento externo. Não inventar recomendações médicas. Não repetir a pergunta com sinônimos.
Formulação parafraseada deve reformular o vocabulário preservando nomes/unidades indispensáveis.
Se evidence_requirement=multipla, a pergunta deve realmente precisar das DUAS passagens; se não for possível, retorne rejected=true e motivo, sem inventar suporte.
Se as passagens não sustentarem item do tipo solicitado, retorne rejected=true. Não atribua revisão humana.
Formato JSON: {"items":[{"id":"...","question":"...","answer":"...","points":["..."],"evidence_ids":["..."],"rejected":false}]}. Retorne um item por id, apenas JSON.'''

def main():
    ap=argparse.ArgumentParser();ap.add_argument('--model',default='qwen3:4b');ap.add_argument('--batch-size',type=int,default=4);ap.add_argument('--limit',type=int,default=0);args=ap.parse_args()
    output=ROOT/'perguntas-candidatas.jsonl'; errors=ROOT/'perguntas-rejeitadas.jsonl'; rawdir=ROOT/'question-generation';rawdir.mkdir(exist_ok=True)
    done={json.loads(l)['question_id'] for l in output.read_text(encoding='utf-8').splitlines()} if output.exists() else set()
    tasks=[s for s in slots() if s['question_id'] not in done]
    if args.limit:tasks=tasks[:args.limit]
    metadata=next(m for m in api('/api/tags')['models'] if m['name']==args.model)
    for offset in range(0,len(tasks),args.batch_size):
        batch=tasks[offset:offset+args.batch_size]
        payload=[]
        for s in batch:
            ev=passages(s);s['evidence']=ev
            payload.append({k:s[k] for k in ('question_id','type','formulation','evidence_requirement')}|{'passages':ev})
        request={'model':args.model,'think':False,'stream':False,'format':'json','keep_alive':'30m',
                 'messages':[{'role':'user','content':INSTRUCTIONS+'\nITENS:\n'+json.dumps(payload,ensure_ascii=False)}],
                 'options':{'temperature':0,'seed':42,'num_ctx':8192,'num_predict':3200}}
        start=time.monotonic();response=api('/api/chat',request)
        stamp=batch[0]['question_id'];(rawdir/(stamp+'.json')).write_text(json.dumps({'request':request,'response':response},ensure_ascii=False,indent=2),encoding='utf-8')
        try:
            if response.get('done_reason')!='stop':raise ValueError('saída truncada')
            items=json.loads(response['message']['content'])['items']
            byid={i.get('id',i.get('question_id')):i for i in items}
        except (ValueError,KeyError) as ex:
            print('ERRO',stamp,str(ex),flush=True);continue
        for s in batch:
            item=byid.get(s['question_id'],{})
            if item.get('rejected') or not all(item.get(k) for k in ('question','answer','points','evidence_ids')):
                with errors.open('a',encoding='utf-8') as f:f.write(json.dumps({'slot':s['question_id'],'item':item},ensure_ascii=False)+'\n')
                print('REJEITADA',s['question_id'],flush=True);continue
            allowed={e['id'] for e in s['evidence']}
            if not set(item['evidence_ids'])<=allowed or (s['evidence_requirement']=='multipla' and set(item['evidence_ids'])!=allowed):
                print('EVIDENCIA INVALIDA',s['question_id'],flush=True);continue
            record={k:v for k,v in s.items() if k!='page'}
            record.update({'question':item['question'],'reference_answer':item['answer'],'required_points':item['points'],
                           'evidence':[e for e in s['evidence'] if e['id'] in item['evidence_ids']],
                           'review_status':'machine_draft_source_linked_pending_semantic_review',
                           'question_generation':{'tool':'Ollama','model':args.model,'digest':metadata['digest'],
                           'prompt_sha256':hashlib.sha256(request['messages'][0]['content'].encode()).hexdigest()},
                           'independent_human_review':False})
            with output.open('a',encoding='utf-8') as f:f.write(json.dumps(record,ensure_ascii=False)+'\n')
            print('SALVA',s['question_id'],s['type'],flush=True)
        print('LOTE',offset//args.batch_size+1,'segundos',round(time.monotonic()-start,1),flush=True)

if __name__=='__main__':main()
