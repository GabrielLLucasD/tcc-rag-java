"""Fila local: aguarda recuperação, confere piloto, gera, avalia e exporta resultados."""
import ctypes, datetime as dt, hashlib, json, shutil, subprocess, sys, time
import coletar as c

MODEL='tcc-qwen3-1.7b-nothink:v1'
JUDGE='gemma3:4b'
OLLAMA='ollama'
PROBES='AST-P03,AST-P05,ALI-P04,ALI-P02,ACE-P06,ACE-P01'

def state(stage,status='RUNNING',**extra):
    (c.ROOT/'andamento-coleta.json').write_text(json.dumps({'stage':stage,'status':status,
        'at':dt.datetime.now(dt.timezone.utc).isoformat(),**extra},ensure_ascii=False,indent=2),encoding='utf-8')
    print(dt.datetime.now().isoformat(timespec='seconds'),stage,status,flush=True)

def run(script,*args):
    subprocess.run([sys.executable,'-X','utf8',str(c.ROOT/script),*args],check=True,cwd=c.PROJECT)

def stop(model):
    subprocess.run([OLLAMA,'stop',model],check=True,stdout=subprocess.DEVNULL)

def freeze():
    snapshot=c.ROOT/'software-coleta-final';snapshot.mkdir(exist_ok=True)
    files={}
    for name in ('coletar.py','juiz_duas_etapas.py','analisar.py','finalizar_resultados.py'):
        source=c.ROOT/name;files[name]=hashlib.sha256(source.read_bytes()).hexdigest()
        target=snapshot/name
        if target.exists() and hashlib.sha256(target.read_bytes()).hexdigest()!=files[name]:
            raise RuntimeError('Não sobrescrever versão de software já congelada: '+name)
        if not target.exists():shutil.copyfile(source,target)
    prompt=(c.PROJECT/'rag-backend/src/main/resources/rag-system-prompt.txt').read_text(encoding='utf-8')
    (snapshot/'rag-system-prompt.txt').write_text(prompt,encoding='utf-8')
    info={'protocol_version':'execution-v3','frozen_before_final_generation':dt.datetime.now(dt.timezone.utc).isoformat(),
        'questions':150,'questions_per_corpus':50,'main_conditions':c.STRATEGIES,'controls':c.CONDITIONS[4:],
        'generation_records_expected':900,'faithfulness_records_expected':600,'coverage_records_expected':900,
        'model':c.metadata(MODEL),'judge':c.metadata(JUDGE),'ollama':c.http('/api/version'),
        'generation':{'num_ctx':4096,'num_predict':512,'max_context_tokens':3000,'seed':42,'temperature':0,'top_p':1,'think':False,'target_max_words':100},
        'evaluation':{'num_ctx':6144,'seed':42,'temperature':0,'decomposition_max_output':512,'single_verdict_max_output':256,
            'faithfulness':'Extração sem fonte; julgamento isolado de cada afirmação contra os trechos enviados; proporção SUPPORTED.',
            'coverage':'Julgamento isolado de cada ponto de referência contra o texto da resposta; proporção presente e correto.',
            'source_ids':'O programa anexa o texto original de IDs válidos; repetições do mesmo ID são deduplicadas sem mudar vereditos.',
            'human_independent_validation':False,'api_calls':'Variável: uma extração e uma chamada por afirmação; cobertura uma chamada por ponto. Não são apenas 1500 chamadas API.'},
        'abstention':'Somente resposta de abstenção pura é F não avaliável/C zero; respostas mistas são avaliadas.',
        'collection':'Etapas em lotes separados no mesmo computador; tempos por etapa, sem inventar latência online ponta a ponta.',
        'storage':'Arquivos JSONL com requisições, respostas brutas, tempos, tokens e hashes; núcleo de recuperação Java reutilizado.',
        'software_sha256':files,'prompt_sha256':c.sha(prompt),
        'bank_sha256':hashlib.sha256((c.ROOT/'perguntas-congeladas.jsonl').read_bytes()).hexdigest(),
        'pilot':'108 gerações, 36 repetições adicionais; diagnóstico do juiz em seis perguntas cobrindo os seis tipos e três bases.',
        'limitations':['Estratos de formulação e multipassagem são rótulos pretendidos; não afirmar validação independente desses estratos.',
            'Cobertura literal das passagens só deve ser reportada se o mapeamento documental for implementado e verificado.',
            'Calibrações de desenvolvimento não são uma estimativa independente da acurácia do juiz.']}
    path=c.ROOT/'manifest-execucao-final.json'
    if path.exists():
        old=json.loads(path.read_text(encoding='utf-8'))
        for key in ('model','judge','generation','evaluation','software_sha256','prompt_sha256','bank_sha256'):
            if old[key]!=info[key]:raise RuntimeError('Configuração congelada mudou: '+key)
    else:path.write_text(json.dumps(info,ensure_ascii=False,indent=2),encoding='utf-8')
    return info

stage='WAITING_RETRIEVAL'
ctypes.windll.kernel32.SetThreadExecutionState(0x80000001)
try:
    state(stage)
    while True:
        path=c.ROOT/'andamento-recuperacao.json'
        if path.exists():
            try:progress=json.loads(path.read_text(encoding='utf-8'))
            except (json.JSONDecodeError,OSError):time.sleep(1);continue
            if progress['status']=='FAILED':raise RuntimeError('A recuperação falhou: '+progress.get('error',''))
            if progress['status']=='COMPLETED' and progress.get('resources_released'):break
        time.sleep(5)
    stage='PILOT_CHECK';state(stage)
    run('calibrar_cobertura.py')
    for metric in ('faithfulness','reference_coverage'):
        run('coletar.py','evaluate','--bank','perguntas-piloto-revisadas.jsonl','--split','pilot',
            '--ids',PROBES,'--judge',JUDGE,'--metric',metric)
    rows=c.read(c.ROOT/'avaliacoes-pilot.jsonl')
    if len(rows)!=60 or sum(r['status']=='FAILED' for r in rows)>3:
        raise RuntimeError('Diagnóstico do piloto incompleto ou com mais de 5% de falhas técnicas; conferir antes de gerar o final.')
    original={(r['question_id'],r['condition']):r for r in c.read(c.ROOT/'respostas-pilot.jsonl')}
    comparisons=[]
    for rep in (1,2):
        extra=c.read(c.ROOT/f'respostas-pilot-repeticao-{rep}.jsonl');assert len(extra)==18
        for r in extra:comparisons.append({'question_id':r['question_id'],'condition':r['condition'],'repetition':rep,
            'same_answer':r['answer']==original[(r['question_id'],r['condition'])]['answer']})
    (c.ROOT/'estabilidade-piloto.json').write_text(json.dumps({'comparisons':comparisons,'total':36,
        'identical':sum(r['same_answer'] for r in comparisons),'experimental_final':False},ensure_ascii=False,indent=2),encoding='utf-8')
    stop(JUDGE)
    info=freeze()
    stage='GENERATION_FINAL';state(stage)
    run('coletar.py','generate','--split','final','--model',MODEL,'--context-window','4096')
    if len(c.read(c.ROOT/'respostas-final.jsonl'))!=900:raise RuntimeError('Geração final incompleta')
    stop(MODEL)
    for metric in ('faithfulness','reference_coverage'):
        stage='EVALUATION_'+metric.upper();state(stage)
        run('coletar.py','evaluate','--split','final','--judge',JUDGE,'--metric',metric)
    stop(JUDGE)
    stage='ANALYSIS';state(stage)
    run('analisar.py','--split','final')
    run('finalizar_resultados.py')
    summary=json.loads((c.ROOT/'resumo-final.json').read_text(encoding='utf-8'))
    if not summary['collection_complete']:raise RuntimeError('Contagens finais incompletas')
    state('COMPLETED','COMPLETED',answer_records=summary['answer_records'],evaluation_records=summary['evaluation_records'])
except Exception as ex:
    state(stage,'FAILED',error=str(ex))
    raise
finally:
    ctypes.windll.kernel32.SetThreadExecutionState(0x80000000)
