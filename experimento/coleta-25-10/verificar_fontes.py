"""Confere que os PDFs usados nas perguntas são os mesmos ingeridos pelo RAG."""
import hashlib, json, subprocess
import coletar as c

command=['wsl.exe','-d','Ubuntu','--','bash','-s']
script='''set -e
docker compose exec -T postgres sh -s <<'TCC_SCRIPT'
psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -At -F '|' <<'TCC_QUERY'
select corpus_id, filename, sha256 from document order by corpus_id, filename;
TCC_QUERY
TCC_SCRIPT
'''
result=subprocess.run(command,cwd=c.PROJECT/'rag-backend',input=script.encode('utf-8'),capture_output=True)
if result.returncode:raise RuntimeError(result.stderr.decode('utf-8',errors='replace'))
records=[]
for line in result.stdout.decode('utf-8').splitlines():
    if not line.strip():continue
    corpus,filename,stored_sha=line.split('|')
    path=c.PROJECT/'arquivos/docs do experimento'/filename
    if not path.exists():raise RuntimeError('Fonte local ausente: '+filename)
    with path.open('rb') as source:actual=hashlib.file_digest(source,'sha256').hexdigest()
    records.append({'corpus_id':corpus,'filename':filename,'database_sha256':stored_sha,
        'local_pdf_sha256':actual,'identical':stored_sha==actual})
assert len(records)==5,'Quantidade inesperada de documentos no banco'
(c.ROOT/'verificacao-fontes.json').write_text(json.dumps(records,ensure_ascii=False,indent=2),encoding='utf-8')
print('PDFs idênticos aos ingeridos:',sum(r['identical'] for r in records),'/5')
if not all(r['identical'] for r in records):raise SystemExit('Há divergência entre PDFs e documentos ingeridos; conferir antes da geração final.')
