"""Resume somente metadados operacionais; não lê respostas para ajustar o juiz."""
import collections,csv,hashlib,json,statistics
import coletar as c

source=c.ROOT/'respostas-final.jsonl'
rows=c.read(source)
if len(rows)!=900 or len({(r['question_id'],r['condition']) for r in rows})!=900:
    raise RuntimeError('Coleta de geração incompleta ou duplicada')
groups=[]
for name,conditions in [('Quatro estratégias',set(c.STRATEGIES)),('Contexto vazio',{'NO_RETRIEVAL'}),
                        ('Contexto de referência',{'REFERENCE_CONTEXT'})]:
    selected=[r for r in rows if r['condition'] in conditions]
    usage=[r['response'].get('eval_count') for r in selected]
    known=[n for n in usage if n is not None]
    groups.append({'condition_group':name,'answers':len(selected),
                   'median_call_s':statistics.median(r['elapsed_s'] for r in selected),
                   'mean_output_tokens':statistics.mean(known) if known else None,
                   'output_usage_records':len(known),'pure_standard_abstentions':sum(r['abstained'] for r in selected)})
record={'source_sha256':hashlib.sha256(source.read_bytes()).hexdigest(),'records':len(rows),
        'status':dict(collections.Counter(r['status'] for r in rows)),
        'done_reasons':dict(collections.Counter(r['response'].get('done_reason') for r in rows)),
        'groups':groups,'note':'Descritiva operacional; não representa fidelidade, correção ou cobertura.'}
(c.ROOT/'geracao-operacional-final.json').write_text(json.dumps(record,ensure_ascii=False,indent=2),encoding='utf-8')
with (c.ROOT/'geracao-operacional-final.csv').open('w',encoding='utf-8-sig',newline='') as out:
    writer=csv.DictWriter(out,fieldnames=list(groups[0]),delimiter=';');writer.writeheader();writer.writerows(groups)
print(json.dumps(record,ensure_ascii=False,indent=2))
