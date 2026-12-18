"""Checagem básica do avaliador de cobertura, fora da amostra experimental."""
import argparse,time
import coletar as c
from juiz_duas_etapas import judge_fixed

q=next(q for q in c.read(c.ROOT/'perguntas-piloto-revisadas.jsonl') if q['question_id']=='ALI-P04')
parser=argparse.ArgumentParser();parser.add_argument('--model',default='gemma3:4b');args=parser.parse_args()
cases=[('complete',q['reference_answer'],1.),('one_point',q['required_points'][0],.5),
       ('mixed',q['reference_answer']+' '+c.ABSTENTION,1.),
       ('wrong','Os alimentos in natura devem ser evitados e o sal deve ser a base de toda a alimentação.',0.),
       ('abstention',c.ABSTENTION,0.)]
failures=0
for name,answer,expected in cases:
    data={'evidence':q['evidence'],'required_points':q['required_points'],'reference_answer':q['reference_answer'],
          'question':q['question'],'answer':answer}
    start=time.monotonic();record={'case':name,'expected':expected,'experimental_final':False,'model_metadata':c.metadata(args.model)}
    try:
        result=judge_fixed(args.model,q['question'],q['required_points'],answer)
        score=result['score']
        vector=[r['verdict']=='SUPPORTED' for r in result['claims']]
        expected_vector={'complete':[True,True],'one_point':[True,False],'mixed':[True,True],
                         'wrong':[False,False],'abstention':[False,False]}[name]
        record.update(score=score,trace=result,protocol='reference-coverage-v4-answer-only',
                      expected_supported=expected_vector,actual_supported=vector,
                      passed=score==expected and vector==expected_vector)
    except Exception as ex:record.update(error=str(ex),passed=False)
    failures+=not record['passed'];record['elapsed_s']=time.monotonic()-start
    c.append('calibracao-cobertura.jsonl',record)
    print(name,'expected',expected,'score',record.get('score'),'passed',record['passed'],'s',round(record['elapsed_s'],1),flush=True)
if failures:raise SystemExit(f'{failures} checagens básicas não passaram; revisar antes da coleta final.')
