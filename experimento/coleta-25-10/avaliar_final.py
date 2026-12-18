"""Aguarda geração; qualifica juiz no piloto; congela avaliação antes das notas finais."""
import ctypes, datetime as dt, hashlib, json, shutil, subprocess, sys, time
import coletar as c

CANDIDATES=['qwen3:4b-instruct-2507-q4_K_M']
OLLAMA='ollama'
PROBES='AST-P03,AST-P05,ALI-P04,ALI-P02,ACE-P06,ACE-P01'

def stamp():return dt.datetime.now(dt.timezone.utc).isoformat()
def save(name,data):
    (c.ROOT/name).write_text(json.dumps(data,ensure_ascii=False,indent=2),encoding='utf-8')
def state(stage,status='RUNNING',**extra):
    save('andamento-avaliacao.json',dict(stage=stage,status=status,at=stamp(),**extra))
    print(stamp(),stage,status,extra,flush=True)
def run(script,*args):
    subprocess.run([sys.executable,'-X','utf8',str(c.ROOT/script),*args],check=True,cwd=c.PROJECT)
def stop(model):
    subprocess.run([OLLAMA,'stop',model],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
def freeze(judge):
    path=c.ROOT/'manifest-avaliacao-final.json'
    files={name:hashlib.sha256((c.ROOT/name).read_bytes()).hexdigest() for name in
           ('coletar.py','juiz_duas_etapas.py','calibrar_escopo.py','calibrar_cobertura.py','analisar.py','finalizar_resultados.py','avaliar_final.py')}
    if path.exists():
        old=json.loads(path.read_text(encoding='utf-8'))
        if old['software_sha256']!=files or old['judge']!=c.metadata(judge):
            raise RuntimeError('Avaliação já congelada mudou')
        return
    snapshot=c.ROOT/'software-avaliacao-final';snapshot.mkdir(exist_ok=True)
    for name in files:shutil.copyfile(c.ROOT/name,snapshot/name)
    save(path.name,{'frozen_before_final_grading':stamp(),'judge':c.metadata(judge),
         'selection_plan':'plano-selecao-juiz-v7.json','generation_manifest':'manifest-geracao-final.json',
         'generation_precedes_judge_selection':True,'selection_uses_final_answers':False,
         'human_independent_validation':False,'software_sha256':files,
         'faithfulness_records_expected':600,'coverage_records_expected':900,
         'num_ctx':6144,'temperature':0,'seed':42,
         'limitations':['Calibrações básicas de desenvolvimento não estimam acurácia independente.',
                        'Notas automáticas estão condicionadas ao juiz e ao protocolo.',
                        'Gerador e avaliador Qwen usam pesos distintos, mas a mesma família; podem compartilhar vieses.']})

stage='WAITING_GENERATION';judge=None
ctypes.windll.kernel32.SetThreadExecutionState(0x80000001)
try:
    state(stage)
    while True:
        path=c.ROOT/'andamento-coleta.json'
        try:progress=json.loads(path.read_text(encoding='utf-8'))
        except (OSError,json.JSONDecodeError):time.sleep(5);continue
        if progress.get('stage')=='GENERATION_FINAL':
            if progress['status']=='FAILED':raise RuntimeError('Geração falhou: '+progress.get('error',''))
            if progress['status']=='COMPLETED' and progress.get('resources_released'):break
        time.sleep(5)
    stage='JUDGE_QUALIFICATION';state(stage)
    manifest=c.ROOT/'manifest-avaliacao-final.json'
    if manifest.exists():judge=json.loads(manifest.read_text(encoding='utf-8'))['judge']['name']
    else:
        for candidate in CANDIDATES:
            state(stage,candidate=candidate)
            start=time.monotonic()
            while candidate not in {m['name'] for m in c.http('/api/tags')['models']}:
                if time.monotonic()-start>900:raise RuntimeError('Instalação do candidato não terminou em 15 minutos')
                time.sleep(5)
            try:
                run('calibrar_escopo.py','--model',candidate)
                run('calibrar_cobertura.py','--model',candidate)
                judge=candidate
            except subprocess.CalledProcessError as ex:
                c.append('selecao-juiz.jsonl',{'candidate':candidate,'passed':False,'error':str(ex),'experimental_final':False})
            finally:stop(candidate)
            if judge:
                c.append('selecao-juiz.jsonl',{'candidate':candidate,'passed':True,'experimental_final':False})
                break
    if judge is None:raise RuntimeError('Nenhum candidato passou nas checagens básicas. Respostas preservadas; não atribuir notas com juiz reprovado.')
    stage='PILOT_TECHNICAL_CHECK';state(stage,judge=judge)
    pilot=c.ROOT/'avaliacoes-pilot.jsonl'
    # Guardar cada diagnóstico por candidato sem misturar modelos/protocolos.
    if pilot.exists():
        archive=c.ROOT/('piloto-pre-selecao-'+dt.datetime.now().strftime('%Y%m%d-%H%M%S'))
        archive.mkdir();shutil.move(str(pilot),str(archive/pilot.name))
    for metric in ('faithfulness','reference_coverage'):
        run('coletar.py','evaluate','--bank','perguntas-piloto-revisadas.jsonl','--split','pilot',
            '--ids',PROBES,'--judge',judge,'--metric',metric)
    rows=c.read(pilot)
    if len(rows)!=60 or sum(r['status']=='FAILED' for r in rows)>3:
        raise RuntimeError('Diagnóstico técnico do piloto incompleto ou acima de 5% de falhas; notas finais não iniciadas.')
    freeze(judge)
    for metric in ('faithfulness','reference_coverage'):
        stage='EVALUATION_'+metric.upper();state(stage,judge=judge)
        run('coletar.py','evaluate','--split','final','--judge',judge,'--metric',metric)
    stop(judge)
    stage='ANALYSIS';state(stage)
    run('analisar.py','--split','final');run('finalizar_resultados.py')
    summary=json.loads((c.ROOT/'resumo-final.json').read_text(encoding='utf-8'))
    if not summary['collection_complete']:raise RuntimeError('Coleta incompleta; conferir perdas e contagens')
    state('COMPLETED','COMPLETED',answer_records=summary['answer_records'],evaluation_records=summary['evaluation_records'])
except Exception as ex:
    state(stage,'FAILED',error=str(ex));raise
finally:
    if judge:stop(judge)
    ctypes.windll.kernel32.SetThreadExecutionState(0x80000000)
