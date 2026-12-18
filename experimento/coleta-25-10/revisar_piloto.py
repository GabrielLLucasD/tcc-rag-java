"""Correções documentais feitas pelo assistente; não é validação humana."""
import json
from pathlib import Path
ROOT=Path(__file__).resolve().parent
drafts=[json.loads(x) for x in (ROOT/'perguntas-candidatas.jsonl').read_text(encoding='utf-8').splitlines()]
pages=json.loads((ROOT/'fontes-extraidas.json').read_text(encoding='utf-8'))
edits={
'ACE-P06':('Um portal oferece uma folha de alto contraste com relação de 6:1. Ela atende ao mínimo estabelecido pelo eMAG para essa folha? Justifique.', ['Não. A folha de alto contraste deve ter relação de pelo menos 7:1.']),
'ACE-P05':('Por que o modo normal de um link deve ser sublinhado na primeira folha de alto contraste?', ['Para que o link se diferencie do texto normal.']),
'ACE-P04':('Como diferem a função dos atalhos da barra de acessibilidade e a organização exigida para o mapa do sítio?', ['Os atalhos levam diretamente ao conteúdo, ao menu e à busca.', 'O mapa apresenta a estrutura do sítio em lista hierárquica, com os níveis necessários.']),
'ACE-P03':('Até qual percentual de redimensionamento a página deve permanecer legível e funcional segundo o eMAG?', ['Até 200%.']),
'ACE-P02':('Quais são as combinações para acionar o atalho de número 3 no Internet Explorer, no Firefox para Windows, no Firefox para Mac OS e no Opera?', ['Internet Explorer: Alt+3 e depois Enter; Firefox para Windows: Alt+Shift+3.', 'Firefox para Mac OS: Ctrl+Alt+3; Opera: Shift+Escape+3.']),
'ACE-P01':('O uso de tabelas para diagramação é recomendado ou desaconselhado pelo eMAG?', ['É desaconselhado.']),
'ALI-P06':('Uma associação de moradores organiza ações para superar obstáculos à alimentação adequada. As recomendações do capítulo sobre esses obstáculos também se dirigem a esse grupo? Por quê?', ['Sim. Elas se dirigem também a cidadãos e membros de comunidades e de organizações da sociedade civil que atuam pelo bem comum.']),
'ALI-P05':('Por que o preço de alguns legumes, verduras e frutas, isoladamente, não basta para concluir que uma alimentação baseada nesses alimentos custa mais que uma baseada em ultraprocessados?', ['O Guia informa que, apesar do preço superior de alguns desses alimentos, o custo total da alimentação baseada em alimentos in natura ou minimamente processados ainda é menor no Brasil.']),
'ALI-P04':('Como diferem os papéis dos alimentos in natura ou minimamente processados e dos óleos, gorduras, sal e açúcar na alimentação recomendada pelo Guia?', ['Os alimentos in natura ou minimamente processados devem ser a base da alimentação.', 'Óleos, gorduras, sal e açúcar devem ser usados em pequenas quantidades ao temperar e cozinhar.']),
'ALI-P03':('No grupo usado pelo Guia como referência para exemplos de refeições saudáveis, qual é a participação mínima dos alimentos in natura ou minimamente processados e suas preparações no total diário de calorias?', ['Pelo menos 85% do total de calorias.']),
'ALI-P02':('Quais três locais de compra são citados expressamente pelo Guia para encontrar variedades de alimentos in natura ou minimamente processados?', ['Mercados, feiras livres e feiras de produtores.']),
'ALI-P01':('Qual é a função essencial da publicidade de alimentos, segundo o Guia?', ['Aumentar a venda de produtos.']),
'AST-P06':('Uma hipótese de formação dos planetas propõe uma atmosfera turbulenta e em rotação em torno do Sol. Qual dificuldade física ainda precisa ser esclarecida nessa hipótese, segundo o texto?', ['Os processos físicos responsáveis por gerar as turbulências ainda estão em discussão.']),
'AST-P05':('Por que a observação de discos protoplanetários é apresentada como evidência favorável ao modelo padrão de formação planetária?', ['O modelo prevê objetos em estágios intermediários de formação, e os discos observados comprovam a existência dessa fase.']),
'AST-P04':('Como diferem as atmosferas de Mercúrio e Vênus e seus efeitos sobre as temperaturas superficiais descritas no texto?', ['Mercúrio tem atmosfera muito tênue e grande variação da temperatura superficial.', 'Vênus tem atmosfera muito densa que produz efeito estufa extremo e temperaturas superficiais superiores a 400 graus.']),
'AST-P03':('Quais são as proporções aproximadas de hidrogênio e hélio na composição de Júpiter e Saturno apresentadas no texto?', ['Aproximadamente 75% de hidrogênio e 25% de hélio.']),
'AST-P02':('Quais compostos são representados pelas fórmulas H2O, CH4 e NH3 no trecho sobre os planetas gigantes?', ['H2O: água; CH4: metano; NH3: amônio, conforme a nomenclatura empregada no documento.']),
'AST-P01':('Quais são as duas denominações atribuídas a Chiron em razão de sua dualidade asteroide-cometa?', ['Asteroide (2060) Chiron e cometa periódico 95P/Chiron.']),
}
out=[]
for q in drafts:
    if q['question_id'] not in edits:continue
    question,points=edits[q['question_id']]
    q.update(question=question,required_points=points,reference_answer=' '.join(points),
        review_status='source_checked',review_agent='Codex: revisão automática contra passagens documentais',
        independent_human_review=False)
    if q['question_id'] in ('ACE-P03','ALI-P03'):
        filename,page=('EMAG.pdf',61) if q['question_id']=='ACE-P03' else ('guia-alimentar-para-a-populacao-brasileira_2014-1.pdf',56)
        p=next(p for p in pages if p['file']==filename and p['pdf_page']==page)
        q['evidence']=[dict(p,id=q['question_id']+'-E1')]
    out.append(q)
assert len(out)==18
path=ROOT/'perguntas-piloto-revisadas.jsonl'
path.write_text(''.join(json.dumps(q,ensure_ascii=False)+'\n' for q in out),encoding='utf-8')
print('Piloto:',len(out),'perguntas. Revisão automática; sem validação humana independente.')
