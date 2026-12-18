"""Deriva apenas o template, mantendo os pesos oficiais Qwen instalados."""
import json
import coletar as c

TEMPLATE='''{{- range .Messages }}<|im_start|>{{ .Role }}
{{ .Content }}<|im_end|>
{{ end }}<|im_start|>assistant
<think>

</think>

'''

for size in ('1.7b','4b'):
    original='qwen3:'+size
    target='tcc-qwen3-'+size+'-nothink:v1'
    source=c.http('/api/show',{'model':original})
    request={'model':target,'from':original,'template':TEMPLATE,'stream':False}
    result=c.http('/api/create',request)
    c.append('modelos-derivados.jsonl',{'original':c.metadata(original),'derived':c.metadata(target),
        'source_show':source,'request':request,'response':result,
        'reason':'Template original abria <think> mesmo em requisição think=false. Prefixo vazio e fechado desativa raciocínio antes da resposta.',
        'reference':'https://qwen.readthedocs.io/en/stable/inference/transformers.html'})
    print(target,result,flush=True)
