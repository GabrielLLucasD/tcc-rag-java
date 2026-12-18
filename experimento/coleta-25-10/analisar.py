"""Tabelas e análise dos registros reais. Piloto nunca é incorporado ao final."""
import argparse, collections, csv, itertools, json, sys, warnings
from pathlib import Path
ROOT=Path(__file__).resolve().parent
sys.path.insert(0,str(ROOT/'deps'))
import numpy as np
import pandas as pd
from scipy import stats
import statsmodels.api as sm
from statsmodels.stats.multitest import multipletests
import coletar as c

BASES=['astronomia','alimentacao','acessibilidade']
STRATEGIES=c.STRATEGIES

def clean(value):
    if isinstance(value,dict):return {str(k):clean(v) for k,v in value.items()}
    if isinstance(value,(list,tuple)):return [clean(v) for v in value]
    if isinstance(value,np.generic):value=value.item()
    if isinstance(value,float) and not np.isfinite(value):return None
    return value

def write_csv(name,rows):
    if not rows:return
    with (ROOT/name).open('w',encoding='utf-8-sig',newline='') as out:
        w=csv.DictWriter(out,fieldnames=list(rows[0]),delimiter=';');w.writeheader();w.writerows(rows)

def hypothesis(model,cov,contrast,name,clusters):
    contrast=np.atleast_2d(contrast)
    covariance=contrast@cov@contrast.T
    record={'hypothesis':name,'unadjusted_p':None,'adjusted_p':None,'estimable':False,'df_num':len(contrast),'df_denom':clusters-1}
    tolerance=max(float(np.max(np.abs(cov)))*1e-10,1e-14)
    if np.linalg.matrix_rank(covariance,tol=tolerance)<len(contrast):
        record['reason']='Covariância do contraste singular; não forçar teste.'
        return record
    estimate=contrast@model.params
    if len(contrast)==1:
        se=float(np.sqrt(covariance[0,0]));effect=float(estimate[0]);t=effect/se
        record.update(effect=effect,standard_error=se,statistic=t,unadjusted_p=float(2*stats.t.sf(abs(t),clusters-1)))
    else:
        f=float(estimate@np.linalg.solve(covariance,estimate)/len(contrast))
        record.update(statistic=f,unadjusted_p=float(stats.f.sf(f,len(contrast),clusters-1)))
    record['estimable']=True
    return record

def inferential(frame):
    # Casos completos: as quatro estratégias têm fidelidade numérica para a mesma pergunta.
    wide=frame.pivot(index=['corpus_id','question_id'],columns='condition',values='score')
    wide=wide.reindex(columns=STRATEGIES).dropna()
    if wide.empty:return {'status':'NO_COMPLETE_CASES','complete_questions':0,'hypotheses':[]}
    counts=wide.reset_index().groupby('corpus_id').size().to_dict()
    if any(counts.get(base,0)<2 for base in BASES):
        return {'status':'INSUFFICIENT_COMPLETE_BASES','complete_questions':len(wide),'by_corpus':counts,'hypotheses':[]}
    long=wide.reset_index().melt(id_vars=['corpus_id','question_id'],value_vars=STRATEGIES,var_name='condition',value_name='score')
    cells=list(itertools.product(BASES,STRATEGIES));cell_index={cell:i for i,cell in enumerate(cells)}
    X=np.zeros((len(long),len(cells)))
    for i,row in enumerate(long.itertuples()):X[i,cell_index[(row.corpus_id,row.condition)]]=1
    groups=long['question_id'].astype('category').cat.codes.to_numpy()
    model=sm.OLS(long['score'].to_numpy(),X).fit(cov_type='cluster',cov_kwds={'groups':groups,'use_correction':True},use_t=True)
    covariance=model.cov_params();g=len(wide);tests=[]
    def diff(base,a,b):
        r=np.zeros(12);r[cell_index[(base,a)]]=1;r[cell_index[(base,b)]]=-1;return r
    for base in BASES:
        rows=[diff(base,s,STRATEGIES[0]) for s in STRATEGIES[1:]]
        tests.append(hypothesis(model,covariance,rows,'global:'+base,g))
    interaction=[diff(base,s,STRATEGIES[0])-diff(BASES[0],s,STRATEGIES[0]) for base in BASES[1:] for s in STRATEGIES[1:]]
    tests.append(hypothesis(model,covariance,interaction,'interaction:strategy_by_corpus',g))
    paired_rng=np.random.default_rng(42)
    for base in BASES:
        for a,b in itertools.combinations(STRATEGIES,2):
            test=hypothesis(model,covariance,diff(base,a,b),f'pair:{base}:{a}-{b}',g)
            values=(wide.loc[base,a]-wide.loc[base,b]).to_numpy(dtype=float)
            interval=np.quantile(paired_rng.choice(values,(5000,len(values)),replace=True).mean(axis=1),[.025,.975])
            test.update(effect=float(values.mean()),paired_questions=len(values),
                        descriptive_ci95_low=float(interval[0]),descriptive_ci95_high=float(interval[1]))
            tests.append(test)
    assert len(tests)==22
    # Preservar a família planejada: testes não estimáveis não são descartados para reduzir a correção.
    adjusted=multipletests([t['unadjusted_p'] if t['estimable'] else 1.0 for t in tests],method='holm',alpha=.05)[1]
    for test,p in zip(tests,adjusted):
        if test['estimable']:test['adjusted_p']=float(p)
    globals_={t['hypothesis'].split(':',1)[1]:t for t in tests[:3]}
    for t in tests[4:]:
        base=t['hypothesis'].split(':')[1]
        t['reject_after_global_gate']=bool(t['adjusted_p'] is not None and t['adjusted_p']<.05 and
            globals_[base]['adjusted_p'] is not None and globals_[base]['adjusted_p']<.05)
    return {'status':'COMPUTED','complete_questions':g,'by_corpus':counts,'observations':len(long),
        'model':'OLS de médias de 12 células; covariância agrupada por pergunta, correção de amostra finita',
        'family_size':22,'alpha':.05,'hypotheses':tests,
        'limitations':['Inferência aproximada; amostra de conveniência, perguntas elaboradas com auxílio de LLM.',
            'A repetição de fontes e temas pode criar dependência entre perguntas não capturada pelo agrupamento por pergunta.',
            'Notas automatizadas sem validação humana independente; fidelidade condicionada aos casos avaliáveis.']}

def main():
    ap=argparse.ArgumentParser();ap.add_argument('--split',choices=['pilot','final'],default='final');args=ap.parse_args()
    answers=c.read(ROOT/f'respostas-{args.split}.jsonl')
    evaluations=c.read(ROOT/f'avaliacoes-{args.split}.jsonl')
    if len({c.key(a) for a in answers})!=len(answers) or len({c.key(e) for e in evaluations})!=len(evaluations):
        raise ValueError('Registros duplicados: resolver explicitamente, sem selecionar a melhor nota')
    desc=[];rng=np.random.default_rng(42)
    for (base,condition,metric),group in itertools.groupby(sorted(evaluations,key=lambda r:(r['corpus_id'],r['condition'],r['metric'])),key=lambda r:(r['corpus_id'],r['condition'],r['metric'])):
        group=list(group);valid=[r['score'] for r in group if r['status']=='SUCCEEDED' and r['score'] is not None]
        a=np.asarray(valid,dtype=float)
        ci=np.quantile(rng.choice(a,(5000,len(a)),replace=True).mean(axis=1),[.025,.975]).tolist() if len(a) else [None,None]
        desc.append({'base':base,'strategy':condition,'metric':metric,'records':len(group),'valid_n':len(a),
            'failed_n':sum(r['status']=='FAILED' for r in group),'not_scorable_n':sum(r['status']=='NOT_SCORABLE' for r in group),
            'mean':float(a.mean()) if len(a) else None,'median':float(np.median(a)) if len(a) else None,
            'sd':float(a.std(ddof=1)) if len(a)>1 else None,'ceiling_n':int((a==1).sum()),'ci95_low':ci[0],'ci95_high':ci[1]})
    write_csv(f'descritiva-{args.split}.csv',desc)
    operational=[]
    for base,condition in itertools.product(BASES,c.CONDITIONS):
        group=[r for r in answers if r['corpus_id']==base and r['condition']==condition]
        if not group:continue
        durations=[r['response']['total_duration']/1e9 for r in group if r.get('response',{}).get('total_duration')]
        tokens=[r['response']['eval_count'] for r in group if r.get('response',{}).get('eval_count') is not None]
        operational.append({'base':base,'strategy':condition,'answers':len(group),'abstentions':sum(r['abstained'] for r in group),
            'failed':sum(r['status']!='SUCCEEDED' for r in group),'median_ollama_s':float(np.median(durations)) if durations else None,
            'mean_output_tokens':float(np.mean(tokens)) if tokens else None})
    write_csv(f'operacional-{args.split}.csv',operational)
    # Somar uso real das chamadas do juiz, inclusive chamadas associadas a uma falha de avaliação.
    usage=collections.defaultdict(list)
    raw_path=ROOT/'chamadas-juiz.jsonl'
    if raw_path.exists():
        with raw_path.open(encoding='utf-8') as source:
            for line in source:
                record=json.loads(line);audit=record.get('audit_context',{})
                if audit.get('split')!=args.split:continue
                response=record.get('response',{})
                usage[(audit['corpus_id'],audit['condition'],audit['metric'])].append({
                    'input':response.get('prompt_eval_count'),'output':response.get('eval_count'),
                    'duration':response.get('total_duration'),'evaluation_id':audit.get('evaluation_id')})
    resources=[]
    for (base,condition,metric),calls in sorted(usage.items()):
        inputs=[r['input'] for r in calls if r['input'] is not None]
        outputs=[r['output'] for r in calls if r['output'] is not None]
        durations=[r['duration']/1e9 for r in calls if r['duration'] is not None]
        resources.append({'base':base,'strategy':condition,'metric':metric,'api_requests':len(calls),
            'logical_evaluations_with_calls':len({r['evaluation_id'] for r in calls}),
            'input_usage_records':len(inputs),'output_usage_records':len(outputs),
            'known_input_tokens':sum(inputs) if inputs else None,'known_output_tokens':sum(outputs) if outputs else None,
            'median_native_call_s':float(np.median(durations)) if durations else None})
    write_csv(f'avaliacao-recursos-{args.split}.csv',resources)
    f=pd.DataFrame([r for r in evaluations if r['metric']=='faithfulness' and r['condition'] in STRATEGIES])
    expected_questions=150 if args.split=='final' else 18
    collection_complete=len(answers)==expected_questions*6 and len(evaluations)==expected_questions*10
    if args.split=='pilot':
        infer={'status':'PILOT_DESCRIPTIVE_ONLY','complete_questions':0,'hypotheses':[]}
    elif args.split=='final' and not collection_complete:
        infer={'status':'PARTIAL_COLLECTION_NO_INFERENCE','complete_questions':0,'hypotheses':[]}
    elif not f.empty:
        f.loc[f['status']!='SUCCEEDED','score']=np.nan
        infer=inferential(f)
    else:infer={'status':'NO_FAITHFULNESS_RECORDS','complete_questions':0,'hypotheses':[]}
    result={'split':args.split,'collection_complete':collection_complete,'expected_questions':expected_questions,
            'answer_records':len(answers),'evaluation_records':len(evaluations),'descriptive':desc,'operational':operational,
            'evaluation_resources':resources,'inference':infer}
    (ROOT/f'resumo-{args.split}.json').write_text(json.dumps(clean(result),ensure_ascii=False,indent=2,allow_nan=False),encoding='utf-8')
    print('Respostas',len(answers),'avaliações',len(evaluations),'inferência',infer['status'],'perguntas completas',infer['complete_questions'])
    if not answers:print('Ainda não há respostas coletadas. Nenhum resultado foi fabricado.')

if __name__=='__main__':main()
