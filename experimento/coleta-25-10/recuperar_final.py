"""Executa somente a recuperação final; encerra seu backend antes da geração."""
import collections, datetime, hashlib, json, shutil, subprocess, sys, time
import coletar as c

BACKEND=c.PROJECT/'rag-backend'
JAVA='java'
bank=c.ROOT/'perguntas-congeladas.jsonl'
questions=c.read(bank)
assert len(questions)==150 and collections.Counter(q['corpus_id'] for q in questions)=={'astronomia':50,'alimentacao':50,'acessibilidade':50}
snapshot=c.ROOT/'software-recuperacao-final'
snapshot.mkdir(exist_ok=True)
shutil.copyfile(c.ROOT/'coletar.py',snapshot/'coletar.py')
manifest={'created_at':datetime.datetime.now(datetime.timezone.utc).isoformat(),
    'scope_authorized':'150 perguntas do conjunto final.',
    'bank_sha256':hashlib.sha256(bank.read_bytes()).hexdigest(),'embedding':c.metadata('bge-m3'),
    'local_models_manifest':(BACKEND/'data/models/models.properties').read_text(),
    'backend_jar_sha256':hashlib.file_digest((BACKEND/'target/rag-backend-0.0.1-SNAPSHOT.jar').open('rb'),'sha256').hexdigest(),
    'collector_sha256':hashlib.sha256((snapshot/'coletar.py').read_bytes()).hexdigest(),
    'retrieval':{'strategies':c.STRATEGIES,'vector_candidates':20,'bm25_candidates':20,'rerank_candidates':20,
                 'sent_chunks':5,'exported_context_budget_qwen_tokens':3000,'reranker_threads':4,'rrf_constant':60},
    'runtime':'Windows; Java 25, aplicação alvo Java 21; PostgreSQL 17/pgvector no Ubuntu WSL',
    'hardware':{'cpu':'Intel Core i3-10100F','physical_cores':4,'logical_processors':8,'ram_gb':16,'gpu':'GTX 1050 Ti 4 GB'},
    'primary_response_metrics_frozen':False,'note':'Nenhuma resposta final existe nesta fase. Julgamento ainda em diagnóstico do piloto.'}
path=c.ROOT/'manifest-recuperacao-final.json'
if path.exists():
    old=json.loads(path.read_text(encoding='utf-8'))
    for key in ('bank_sha256','embedding','retrieval','backend_jar_sha256'):
        if old[key]!=manifest[key]:raise RuntimeError('Configuração mudou durante a recuperação: '+key)
else:path.write_text(json.dumps(manifest,ensure_ascii=False,indent=2),encoding='utf-8')

def state(status,**kwargs):
    (c.ROOT/'andamento-recuperacao.json').write_text(json.dumps({'stage':'retrieval','status':status,
        'at':datetime.datetime.now(datetime.timezone.utc).isoformat(),**kwargs},ensure_ascii=False,indent=2),encoding='utf-8')

java=None;keepalive=None;start=time.monotonic();success=False
try:
    state('STARTING')
    wsl_log=(BACKEND/'logs/wsl-coleta-final.log').open('a',encoding='utf-8')
    keepalive=subprocess.Popen(['wsl.exe','-d','Ubuntu','--','bash','-lc',
        'docker compose up -d postgres && exec tail -f /dev/null'],
        cwd=BACKEND,stdout=wsl_log,stderr=subprocess.STDOUT,creationflags=subprocess.CREATE_NO_WINDOW)
    log=(BACKEND/'logs/backend-recuperacao-final.log').open('a',encoding='utf-8')
    java=subprocess.Popen([JAVA,'-Xmx4g','--add-modules','jdk.incubator.vector','-jar','target/rag-backend-0.0.1-SNAPSHOT.jar'],
        cwd=BACKEND,stdout=log,stderr=subprocess.STDOUT,creationflags=subprocess.CREATE_NO_WINDOW)
    for attempt in range(90):
        if java.poll() is not None:raise RuntimeError('Backend encerrou ao iniciar; consultar log')
        try:c.http('/api/corpora',port=8080,timeout=2);break
        except Exception:time.sleep(1)
    else:raise RuntimeError('Backend não iniciou dentro do prazo de inicialização')
    state('RUNNING',backend_pid=java.pid)
    # Guardar a correspondência das fontes antes de observar resultados de estratégias.
    chunk_file=c.ROOT/'chunks-fontes.jsonl'
    if not chunk_file.exists():
        for base in ('astronomia','alimentacao','acessibilidade'):
            for doc in c.http(f'/api/corpora/{base}/documents',port=8080):
                if doc['status']!='READY':raise RuntimeError('Documento sem índice: '+doc['filename'])
                chunks=c.http(f'/api/documents/{doc["id"]}/chunks',port=8080)
                for chunk in chunks:c.append('chunks-fontes.jsonl',{'corpus_id':base,'source':doc,'chunk':chunk})
    subprocess.run([sys.executable,'-X','utf8',str(c.ROOT/'coletar.py'),'retrieve','--split','final'],cwd=c.PROJECT,check=True)
    rows=c.read(c.ROOT/'recuperacao-final.jsonl')
    if len(rows)!=600 or len({c.key(r) for r in rows})!=600:raise RuntimeError('Contagem final de recuperação incompleta ou duplicada')
    state('COMPLETED',records=len(rows),elapsed_s=time.monotonic()-start)
    success=True
    print('RECUPERAÇÃO FINAL COMPLETA:',len(rows),'consultas.',flush=True)
except Exception as ex:
    state('FAILED',error=str(ex),elapsed_s=time.monotonic()-start)
    raise
finally:
    if java is not None and java.poll() is None:java.terminate();java.wait(timeout=30)
    subprocess.run(['ollama','stop','bge-m3'],stdout=subprocess.DEVNULL)
    if keepalive is not None and keepalive.poll() is None:keepalive.terminate()
    if success:state('COMPLETED',records=600,resources_released=True,elapsed_s=time.monotonic()-start)
