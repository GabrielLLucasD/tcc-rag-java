"""Geração final congelada independentemente da seleção do avaliador, sem inspecionar respostas."""
import ctypes, datetime as dt, hashlib, json, shutil, subprocess, sys
import coletar as c

MODEL='tcc-qwen3-1.7b-nothink:v1'
OLLAMA='ollama'
snapshot=c.ROOT/'software-geracao-final';snapshot.mkdir(exist_ok=True)
source=c.ROOT/'coletar.py';target=snapshot/'coletar.py'
if not target.exists():shutil.copyfile(source,target)
prompt=c.PROJECT/'rag-backend/src/main/resources/rag-system-prompt.txt'
info={'frozen_before_generation':dt.datetime.now(dt.timezone.utc).isoformat(),'questions':150,'conditions':c.CONDITIONS,
    'records_expected':900,'model':c.metadata(MODEL),'ollama':c.http('/api/version'),
    'bank_file_sha256':hashlib.sha256((c.ROOT/'perguntas-congeladas.jsonl').read_bytes()).hexdigest(),
    'bank_text_sha256':c.sha((c.ROOT/'perguntas-congeladas.jsonl').read_text(encoding='utf-8-sig')),
    'collector_sha256':hashlib.sha256(source.read_bytes()).hexdigest(),'prompt_sha256':hashlib.sha256(prompt.read_bytes()).hexdigest(),
    'options':{'temperature':0,'seed':42,'top_p':1,'num_ctx':4096,'num_predict':512,'think':False,'context_budget_tokens':3000},
    'evaluation_status':'Seleção usando somente calibrações e piloto; respostas finais não serão usadas para ajuste do juiz.',
    'human_independent_validation':False}
path=c.ROOT/'manifest-geracao-final.json'
if path.exists():
    old=json.loads(path.read_text(encoding='utf-8'))
    for key in ('model','bank_file_sha256','bank_text_sha256','options','prompt_sha256'):
        if old[key]!=info[key]:raise RuntimeError('Geração congelada mudou: '+key)
else:path.write_text(json.dumps(info,ensure_ascii=False,indent=2),encoding='utf-8')
shutil.copyfile(prompt,snapshot/'rag-system-prompt.txt')

def state(status,**extra):
    (c.ROOT/'andamento-coleta.json').write_text(json.dumps({'stage':'GENERATION_FINAL','status':status,
        'at':dt.datetime.now(dt.timezone.utc).isoformat(),**extra},ensure_ascii=False,indent=2),encoding='utf-8')

ctypes.windll.kernel32.SetThreadExecutionState(0x80000001)
success=False
try:
    if len(c.read(c.ROOT/'recuperacao-final.jsonl'))!=600:raise RuntimeError('Recuperação incompleta')
    for model in ('gemma3:4b','llama3.2:3b','bge-m3'):
        subprocess.run([OLLAMA,'stop',model],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    state('RUNNING')
    subprocess.run([sys.executable,'-X','utf8',str(c.ROOT/'coletar.py'),'generate','--split','final',
        '--model',MODEL,'--context-window','4096'],check=True,cwd=c.PROJECT)
    records=c.read(c.ROOT/'respostas-final.jsonl')
    if len(records)!=900 or len({c.key(r) for r in records})!=900:raise RuntimeError('Geração incompleta ou duplicada')
    success=True
except Exception as ex:
    state('FAILED',error=str(ex));raise
finally:
    subprocess.run([OLLAMA,'stop',MODEL],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    if success:state('COMPLETED',answer_records=900,resources_released=True)
    ctypes.windll.kernel32.SetThreadExecutionState(0x80000000)
