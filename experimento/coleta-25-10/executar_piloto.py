"""Etapas exclusivas por modelo. Só diagnóstico; nunca inclui piloto no resultado final."""
import json, subprocess, sys, time
import coletar as c

PYTHON=sys.executable
MODEL='tcc-qwen3-1.7b-nothink:v1'
OLLAMA='ollama'
PROBES='AST-P03,AST-P05,ALI-P04,ALI-P02,ACE-P06,ACE-P01'
REPEATS='AST-P05,ALI-P04,ACE-P04'

def run(script,*args):
    print('INÍCIO',script,*args,flush=True)
    subprocess.run([PYTHON,'-X','utf8',str(c.ROOT/script),*args],check=True,cwd=c.PROJECT)
    print('FIM',script,flush=True)

for repetition in (1,2):
    run('coletar.py','generate','--bank','perguntas-piloto-revisadas.jsonl','--split','pilot',
        '--model',MODEL,'--context-window','4096','--ids',REPEATS,'--repeat-id',str(repetition))
subprocess.run([OLLAMA,'stop',MODEL],check=True,stdout=subprocess.DEVNULL)
run('calibrar_cobertura.py')
for metric in ('faithfulness','reference_coverage'):
    run('coletar.py','evaluate','--bank','perguntas-piloto-revisadas.jsonl','--split','pilot',
        '--ids',PROBES,'--judge','gemma3:4b','--metric',metric)
subprocess.run([OLLAMA,'stop','gemma3:4b'],check=True,stdout=subprocess.DEVNULL)
original={(r['question_id'],r['condition']):r for r in c.read(c.ROOT/'respostas-pilot.jsonl')}
comparison=[]
for repetition in (1,2):
    rows=c.read(c.ROOT/f'respostas-pilot-repeticao-{repetition}.jsonl')
    assert len(rows)==18
    for row in rows:
        first=original[(row['question_id'],row['condition'])]
        comparison.append({'question_id':row['question_id'],'condition':row['condition'],'repetition':repetition,
            'same_answer':row['answer']==first['answer'],'status':row['status'],'original_status':first['status']})
(c.ROOT/'estabilidade-piloto.json').write_text(json.dumps({'comparisons':comparison,'identical':sum(r['same_answer'] for r in comparison),
    'total':len(comparison),'experimental_final':False},ensure_ascii=False,indent=2),encoding='utf-8')
run('analisar.py','--split','pilot')
print('PILOTO CONCLUÍDO. Conferir qualidade antes de autorizar início final.',flush=True)
