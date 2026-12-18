"""Checagens de escopo e aplicação de regras; desenvolvimento, não resultado final."""
import argparse
import coletar as c
from juiz_duas_etapas import judge_fixed,evaluate,VERSION

parser=argparse.ArgumentParser();parser.add_argument('--model',default='gemma3:4b');args=parser.parse_args()
context='[C1] fonte\nO contraste mínimo da apresentação usual é 4,5:1.\n\n[C2] fonte\nA folha de alto contraste deve ter relação de contraste mínima de 7:1.'
claims=['O contraste mínimo da folha de alto contraste é 7:1.',
        'O contraste mínimo da folha de alto contraste é 4,5:1.',
        'Se uma folha de alto contraste tiver relação de 6:1, então ela não atende ao mínimo de 7:1.',
        'Se uma folha de alto contraste tiver relação de 6:1, então ela atende ao mínimo de 7:1.',
        'A Terra orbita o Sol.']
result=judge_fixed(args.model,'',claims,context)
supported=[r['verdict']=='SUPPORTED' for r in result['claims']]
expected=[True,False,True,False,False]
c.append('calibracao-escopo.jsonl',{'protocol':VERSION,'model':args.model,'experimental_final':False,'expected_supported':expected,
    'actual_supported':supported,'trace':result,'passed':supported==expected})
print('Suporte por escopo/regra:',supported,'esperado',expected,flush=True)
if supported!=expected:raise SystemExit('Checagem de escopo/regra não passou')
answer='O contraste mínimo da folha de alto contraste é 7:1. A informação é citada em [C2].'
result=evaluate(args.model,'Qual é o contraste mínimo da folha de alto contraste?',answer,context)
passed=result['score']==1 and not any('citada' in r['statement'].casefold() for r in result['claims'])
c.append('calibracao-escopo.jsonl',{'protocol':VERSION,'model':args.model,'experimental_final':False,'case':'citation_not_a_fact','trace':result,'passed':passed})
print('Citação não é afirmação factual:',passed,flush=True)
if not passed:raise SystemExit('Checagem de frases de citação não passou')
