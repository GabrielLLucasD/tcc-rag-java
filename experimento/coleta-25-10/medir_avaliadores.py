import argparse, time, json
import coletar as c
instructions=(c.PROJECT/'rag-backend/src/main/resources/evaluation-system-prompt.txt').read_text(encoding='utf-8')
cases=[('calibracao',{'question':'O que a fonte afirma?', 'context':'A sonda percorreu 10 quilômetros. A missão durou dois dias.',
    'answer':'A sonda percorreu 10 quilômetros. A missão durou três dias. A sonda era azul.'}),
    ('referencia_documental',None)]
q=next(q for q in c.read(c.ROOT/'perguntas-piloto-revisadas.jsonl') if q['question_id']=='ALI-P04')
r=next(r for r in c.read(c.ROOT/'recuperacao-pilot.jsonl') if r['question_id']==q['question_id'] and r['condition']=='VECTOR')
cases[1]=(cases[1][0],{'question':q['question'],'context':r['context'],'answer':q['reference_answer']})
parser=argparse.ArgumentParser();parser.add_argument('--model',default='');parser.add_argument('--calibration-only',action='store_true');args=parser.parse_args()
for model in ([args.model] if args.model else ('llama3.2:3b','gemma3:4b')):
    warm=c.http('/api/chat',{'model':model,'stream':False,'messages':[{'role':'user','content':'Responda apenas OK.'}],
        'options':{'num_ctx':6144,'num_predict':8,'temperature':0},'keep_alive':'30m'})
    for label,data in cases:
        if args.calibration_only and label!='calibracao':continue
        # Reproduzir exatamente a montagem do FaithfulnessProtocol.messages Java.
        message=instructions+'\n\nDADOS PARA AVALIAR (JSON):\n'+json.dumps(data,ensure_ascii=False)+'\n\nAvalie todas as afirmações do campo answer com base apenas no campo context. Retorne o JSON de julgamento.'
        request={'model':model,'stream':False,'format':c.CLAIM_SCHEMA,'messages':[{'role':'user','content':message}],
            'options':{'num_ctx':6144,'num_predict':1536,'temperature':0,'seed':42},'keep_alive':'30m'}
        start=time.monotonic();response=c.http('/api/chat',request)
        row={'model_metadata':c.metadata(model),'case':label,'request':request,'response':response,'elapsed_s':time.monotonic()-start,
             'experimental_final':False,'purpose':'Calibração e medição; não é resposta experimental de uma estratégia.'}
        try:
            if response.get('done_reason')!='stop':raise ValueError('truncada')
            judgment=__import__('json').loads(response['message']['content'])
            row['score']=c.score_claims(judgment,data['context'])
            row['verdicts']=[claim['verdict'] for claim in judgment['claims']]
        except Exception as ex:row['error']=str(ex)
        c.append('benchmark-avaliadores.jsonl',row)
        print(model,label,round(row['elapsed_s'],1),response.get('eval_count'),row.get('score'),row.get('verdicts'),row.get('error'),flush=True)
    c.http('/api/generate',{'model':model,'keep_alive':0})
