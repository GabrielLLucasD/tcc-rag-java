import collections, csv, hashlib, json
from pathlib import Path
ROOT=Path(__file__).resolve().parent
bank=ROOT/'perguntas-congeladas.jsonl'
questions=[json.loads(x) for x in bank.read_text(encoding='utf-8').splitlines()]
lines=['# Banco de perguntas proposto para a coleta', '',
       '150 perguntas; 50 por base. Elaboração e conferência documental com auxílio de LLM. '
       'Não houve validação humana independente. As páginas abaixo são as páginas físicas do PDF.', '',
       'Tipos por base: 10 factuais, 8 enumerações, 4 numéricas, 10 comparações, 10 explicações e 8 aplicações.', '',
       'As etiquetas de formulação e de exigência de múltiplas passagens representam o desenho pretendido. '
       'O número de passagens de referência, isoladamente, não prova que a pergunta exige dois chunks: '
       'essa classificação depende de conferir os chunks reais e deve ser ajustada antes de relatar o estrato.', '',
       'SHA-256 do banco: `'+hashlib.sha256(bank.read_bytes()).hexdigest()+'`.', '']
rows=[]
for base in ['astronomia','alimentacao','acessibilidade']:
    lines.extend(['## '+base.capitalize(),''])
    for q in questions:
        if q['corpus_id']!=base:continue
        refs='; '.join(f'{e["file"]}, PDF p. {e["pdf_page"]}' for e in q['evidence'])
        lines.extend([f'### {q["question_id"]} — {q["type"]}', '', q['question'], '',
                      '**Referência:** '+q['reference_answer'], '', '**Fonte:** '+refs, ''])
        rows.append({'id':q['question_id'],'base':base,'tipo':q['type'],'pergunta':q['question'],
                     'resposta_referencia':q['reference_answer'],'pontos_obrigatorios':' | '.join(q['required_points']),
                     'fontes':refs,'revisao_humana_independente':False})
(ROOT/'PERGUNTAS-PARA-REVISAO.md').write_text('\n'.join(lines),encoding='utf-8')
with (ROOT/'perguntas-para-revisao.csv').open('w',encoding='utf-8-sig',newline='') as out:
    writer=csv.DictWriter(out,fieldnames=rows[0].keys(),delimiter=';');writer.writeheader();writer.writerows(rows)
print('Exportadas',len(rows),'perguntas em Markdown e CSV.')
