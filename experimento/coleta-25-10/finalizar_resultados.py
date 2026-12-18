"""Exporta somente resultados efetivamente coletados, sem completar valores ausentes."""
import json, os, statistics, sys
import coletar as c
os.environ['MPLCONFIGDIR']=str(c.ROOT/'matplotlib-cache')
sys.path.insert(0,str(c.ROOT/'deps'))
import matplotlib
matplotlib.use('Agg')
import matplotlib.pyplot as plt
import numpy as np

summary=json.loads((c.ROOT/'resumo-final.json').read_text(encoding='utf-8'))
if not summary['collection_complete']:raise RuntimeError('Coleta incompleta; não produzir texto final como se estivesse concluída')
answers=c.read(c.ROOT/'respostas-final.jsonl')
evaluations=c.read(c.ROOT/'avaliacoes-final.jsonl')
retrieval=c.read(c.ROOT/'recuperacao-final.jsonl')
desc={(r['base'],r['strategy'],r['metric']):r for r in summary['descriptive']}
results=c.ROOT/'resultados';results.mkdir(exist_ok=True)

def number(value,digits=3):
    return '—' if value is None else f'{value:.{digits}f}'.replace('.',',')

lines=['# Resultados da coleta final','',
    f'Banco: 150 perguntas (50 por base). Registros: {len(retrieval)} recuperações, {len(answers)} gerações e {len(evaluations)} avaliações lógicas. '
    'O número de chamadas ao modelo avaliador é maior e variável, pois cada afirmação e ponto é julgado isoladamente.', '',
    'Resultados do piloto, calibrações, aquecimentos e repetições não integram estas tabelas.', '',
    '## Comparação principal','',
    '| Base | Estratégia | F média | F válidas | Cobertura correta média | Abstenções puras | Recuperação mediana (s) | Geração mediana (s) |',
    '|---|---|---:|---:|---:|---:|---:|---:|']
for base in ('astronomia','alimentacao','acessibilidade'):
    for strategy in c.STRATEGIES:
        f=desc.get((base,strategy,'faithfulness'),{})
        coverage=desc.get((base,strategy,'reference_coverage'),{})
        group=[r for r in answers if r['corpus_id']==base and r['condition']==strategy]
        times=[(r['result']['retrievalMs']+r['result']['rerankMs'])/1000 for r in retrieval if r['corpus_id']==base and r['condition']==strategy]
        gen=[r['elapsed_s'] for r in group]
        lines.append(f'| {base} | {strategy} | {number(f.get("mean"))} | {f.get("valid_n",0)}/50 | '
            f'{number(coverage.get("mean"))} | {sum(r["abstained"] for r in group)}/50 | '
            f'{number(statistics.median(times) if times else None,2)} | {number(statistics.median(gen) if gen else None,2)} |')
lines.extend(['','F é a fração de afirmações da resposta sustentadas pelos trechos enviados. A cobertura correta é a fração dos pontos de referência efetivamente expressos na resposta. '
    'A cobertura não penaliza por si só informações adicionais; a fidelidade examina o suporte dessas afirmações. '
    'As médias descritivas usam as notas válidas de cada condição; a inferência usa somente perguntas com quatro notas válidas.', '',
    '## Controles','', '| Base | Condição | Cobertura correta média | Válidas | Abstenções puras |','|---|---|---:|---:|---:|'])
for base in ('astronomia','alimentacao','acessibilidade'):
    for strategy in c.CONDITIONS[4:]:
        r=desc.get((base,strategy,'reference_coverage'),{})
        group=[x for x in answers if x['corpus_id']==base and x['condition']==strategy]
        lines.append(f'| {base} | {strategy} | {number(r.get("mean"))} | {r.get("valid_n",0)}/50 | {sum(x["abstained"] for x in group)}/50 |')
failed_gen=sum(r['status']!='SUCCEEDED' for r in answers)
failed_eval=sum(r['status']=='FAILED' for r in evaluations)
not_scorable=sum(r['status']=='NOT_SCORABLE' for r in evaluations)
mixed=sum(r.get('mixed_abstention',False) for r in answers)
lines.extend(['','O controle de contexto vazio mantém a instrução de responder apenas pelo contexto; '
    'verifica o comportamento sem evidências, sem medir diretamente o conhecimento paramétrico do gerador.', '', '## Perdas e limites','',
    f'Gerações com falha técnica: {failed_gen}. Avaliações com falha técnica: {failed_eval}. '
    f'Registros não avaliáveis: {not_scorable}. Respostas com fatos e frase de abstenção: {mixed}. '
    'Falhas não foram transformadas em zero ou em nota perfeita. Abstenções puras têm F ausente e cobertura zero.', '',
    'Não houve validação humana independente do juiz. Os resultados dependem dos modelos, prompts, critérios e banco documental registrados. '
    'Os estratos pretendidos de paráfrase e necessidade de múltiplos chunks não foram validados independentemente. '
    'Não se apresentam métricas de cobertura literal de evidências sem um mapeamento documental verificado.', ''])
stability=c.ROOT/'estabilidade-piloto.json'
if stability.exists():
    s=json.loads(stability.read_text(encoding='utf-8'))
    lines.extend([f'Nas {s["total"]} repetições adicionais do piloto, {s["identical"]} respostas foram textualmente idênticas à primeira execução. '
        'A análise final usa somente a primeira geração de cada condição; as repetições não servem para escolher uma resposta melhor.', ''])
resources=summary.get('evaluation_resources',[])
if resources:
    calls=sum(r['api_requests'] for r in resources)
    inputs=sum(r['known_input_tokens'] or 0 for r in resources)
    outputs=sum(r['known_output_tokens'] or 0 for r in resources)
    recorded=sum(r['output_usage_records'] for r in resources)
    lines.extend(['## Recursos da avaliação','',f'Foram registradas {calls} chamadas ao juiz. '
        f'Os registros de uso disponíveis somam {inputs} tokens de entrada e {outputs} de saída, com uso de saída informado em {recorded} chamadas. '
        'Valores ausentes não são substituídos por consumo zero. A planilha `avaliacao-recursos-final.csv` separa os procedimentos.', ''])
infer=summary['inference']
lines.extend(['## Análise estatística','',
    f'Estado: {infer["status"]}. Perguntas com quatro notas de fidelidade válidas: {infer["complete_questions"]}.', ''])
if infer.get('hypotheses'):
    significant=[r for r in infer['hypotheses'] if r.get('reject_after_global_gate')]
    estimable=sum(r['estimable'] for r in infer['hypotheses'])
    lines.append(f'Dos 22 testes planejados, {estimable} puderam ser estimados. '
        f'{len(significant)} comparações pareadas passaram pelo teste global e pela correção de Holm a 5%. '
        'A ausência de rejeição não demonstra equivalência entre estratégias.')
    lines.extend(['','| Hipótese | Diferença média | p sem correção | p Holm | Estimável |','|---|---:|---:|---:|---|'])
    for r in infer['hypotheses']:
        lines.append(f'| {r["hypothesis"]} | {number(r.get("effect"))} | {number(r.get("unadjusted_p"),5)} | '
            f'{number(r.get("adjusted_p"),5)} | {r["estimable"]} |')
    if not estimable:lines.extend(['','A falta de variabilidade ou a covariância singular impediu os testes. Não foram fabricados valores de p.'])
lines.extend(['','## Uso no artigo','',
    'Usar a tabela principal e, se houver espaço, a figura de fidelidade. Descrever os controles em um parágrafo. '
    'Conferir os números e atualizar a metodologia para o modelo realmente utilizado e para a execução em lotes separados. '
    'A figura apresenta intervalos descritivos de 95% por reamostragem de perguntas, não uma prova isolada de diferença.', ''])
(results/'RESULTADOS-COLETA.md').write_text('\n'.join(lines),encoding='utf-8')

fig,axes=plt.subplots(1,3,figsize=(10.5,3.6),sharey=True)
colors=['#2878B5','#42A87D','#E3A43B','#8A65B3']
for ax,base in zip(axes,('astronomia','alimentacao','acessibilidade')):
    values=[desc.get((base,s,'faithfulness'),{}) for s in c.STRATEGIES]
    means=np.array([r.get('mean') if r.get('mean') is not None else np.nan for r in values])
    low=np.array([max(0,m-r['ci95_low']) if np.isfinite(m) and r.get('ci95_low') is not None else 0 for m,r in zip(means,values)])
    high=np.array([max(0,r['ci95_high']-m) if np.isfinite(m) and r.get('ci95_high') is not None else 0 for m,r in zip(means,values)])
    ax.bar(range(4),means,color=colors,yerr=[low,high],capsize=3)
    ax.set_title(base.capitalize());ax.set_xticks(range(4),['Vetorial','BM25','Híbrida','Híbrida +\nreranking'],rotation=25,ha='right')
    ax.set_ylim(0,1.12);ax.grid(axis='y',alpha=.18);ax.set_axisbelow(True)
    for i,(m,r) in enumerate(zip(means,values)):
        if np.isfinite(m):ax.text(i,min(1.07,m+high[i]+.025),f'n={r["valid_n"]}',ha='center',fontsize=8)
axes[0].set_ylabel('Fidelidade média (0–1)')
fig.tight_layout();fig.savefig(results/'fidelidade-por-base.png',dpi=300,bbox_inches='tight');plt.close(fig)
print('Resultados exportados:',results/'RESULTADOS-COLETA.md',flush=True)
