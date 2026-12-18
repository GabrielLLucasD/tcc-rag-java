"""Dados sintéticos SOMENTE para verificar a análise; nunca são resultados do TCC."""
import numpy as np
import pandas as pd
import analisar as a

rng=np.random.default_rng(123)
rows=[]
for base in a.BASES:
    for i in range(20):
        question_effect=rng.uniform(-.08,.08)
        for j,strategy in enumerate(a.STRATEGIES):
            rows.append({'corpus_id':base,'question_id':f'{base}-{i}','condition':strategy,
                         'score':.3+j*.1+question_effect+rng.normal(0,.025)})
frame=pd.DataFrame(rows)
r=a.inferential(frame)
assert r['complete_questions']==60 and len(r['hypotheses'])==22
assert all(t['estimable'] for t in r['hypotheses'])
assert all(t['adjusted_p']>=t['unadjusted_p'] for t in r['hypotheses'])
pair=next(t for t in r['hypotheses'] if t['hypothesis']=='pair:astronomia:VECTOR-BM25')
expected=frame[frame.corpus_id=='astronomia'].pivot(index='question_id',columns='condition',values='score')
assert abs(pair['effect']-(expected.VECTOR-expected.BM25).mean())<1e-12
frame.loc[:,'score']=1.
ceiling=a.inferential(frame)
assert not any(t['estimable'] for t in ceiling['hypotheses'])
missing=pd.DataFrame([dict(row,score=np.nan) for row in rows])
assert a.inferential(missing)['status']=='NO_COMPLETE_CASES'
print('Verificações sintéticas: contraste pareado, família de 22 testes, Holm, efeito teto e perdas OK. Nenhum dado sintético foi exportado como resultado.')
