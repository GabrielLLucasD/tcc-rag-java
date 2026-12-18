import time
import coletar as c

q=next(q for q in c.read(c.ROOT/'perguntas-piloto-revisadas.jsonl') if q['question_id']=='ALI-P04')
r=next(r for r in c.read(c.ROOT/'recuperacao-pilot.jsonl') if r['question_id']==q['question_id'] and r['condition']=='VECTOR')
template=(c.PROJECT/'rag-backend/src/main/resources/rag-system-prompt.txt').read_text(encoding='utf-8')
for model in ('tcc-qwen3-1.7b-nothink:v1','tcc-qwen3-4b-nothink:v1'):
    options={'num_ctx':4096,'num_predict':512,'temperature':0,'top_p':1,'seed':42}
    warm=c.http('/api/chat',{'model':model,'think':False,'stream':False,'messages':[{'role':'user','content':'Responda apenas OK.'}],
        'options':dict(options,num_predict=8),'keep_alive':'30m'})
    request={'model':model,'think':False,'stream':False,'messages':[{'role':'user','content':template.replace('{{QUESTION}}',q['question']).replace('{{CONTEXT}}',r['context'])}],
        'options':options,'keep_alive':'30m'}
    start=time.monotonic();result=c.http('/api/chat',request)
    c.append('benchmark-geradores.jsonl',{'model_metadata':c.metadata(model),'question_id':q['question_id'],'request':request,
        'response':result,'warmup':warm,'elapsed_s':time.monotonic()-start,'experimental_final':False})
    print(model, 'segundos',round(time.monotonic()-start,1),'fim',result.get('done_reason'), 'tokens',result.get('eval_count'),
          'resposta',result['message']['content'],flush=True)
    c.http('/api/generate',{'model':model,'keep_alive':0})
