# Resultados da coleta final

Banco: 150 perguntas (50 por base). Registros: 600 recuperações, 900 gerações e 1500 avaliações lógicas. O número de chamadas ao modelo avaliador é maior e variável, pois cada afirmação e ponto é julgado isoladamente.

Resultados do piloto, calibrações, aquecimentos e repetições não integram estas tabelas.

## Comparação principal

| Base | Estratégia | F média | F válidas | Cobertura correta média | Abstenções puras | Recuperação mediana (s) | Geração mediana (s) |
|---|---|---:|---:|---:|---:|---:|---:|
| astronomia | VECTOR | 0,681 | 46/50 | 0,403 | 3/50 | 0,18 | 4,15 |
| astronomia | BM25 | 0,710 | 45/50 | 0,393 | 3/50 | 0,00 | 4,09 |
| astronomia | HYBRID | 0,712 | 45/50 | 0,443 | 4/50 | 0,17 | 3,84 |
| astronomia | HYBRID_RERANK | 0,753 | 46/50 | 0,433 | 3/50 | 20,96 | 4,00 |
| alimentacao | VECTOR | 0,743 | 46/50 | 0,330 | 4/50 | 0,21 | 4,06 |
| alimentacao | BM25 | 0,712 | 48/50 | 0,340 | 1/50 | 0,00 | 4,11 |
| alimentacao | HYBRID | 0,700 | 47/50 | 0,430 | 3/50 | 0,20 | 3,74 |
| alimentacao | HYBRID_RERANK | 0,733 | 46/50 | 0,370 | 1/50 | 18,50 | 3,98 |
| acessibilidade | VECTOR | 0,692 | 50/50 | 0,450 | 0/50 | 0,17 | 4,06 |
| acessibilidade | BM25 | 0,660 | 48/50 | 0,440 | 2/50 | 0,00 | 3,73 |
| acessibilidade | HYBRID | 0,650 | 49/50 | 0,430 | 1/50 | 0,18 | 3,53 |
| acessibilidade | HYBRID_RERANK | 0,667 | 47/50 | 0,370 | 3/50 | 18,30 | 3,55 |

F é a fração de afirmações da resposta sustentadas pelos trechos enviados. A cobertura correta é a fração dos pontos de referência efetivamente expressos na resposta. A cobertura não penaliza por si só informações adicionais; a fidelidade examina o suporte dessas afirmações. As médias descritivas usam as notas válidas de cada condição; a inferência usa somente perguntas com quatro notas válidas.

## Controles

| Base | Condição | Cobertura correta média | Válidas | Abstenções puras |
|---|---|---:|---:|---:|
| astronomia | NO_RETRIEVAL | 0,040 | 50/50 | 43/50 |
| astronomia | REFERENCE_CONTEXT | 0,523 | 50/50 | 4/50 |
| alimentacao | NO_RETRIEVAL | 0,010 | 50/50 | 48/50 |
| alimentacao | REFERENCE_CONTEXT | 0,450 | 50/50 | 5/50 |
| acessibilidade | NO_RETRIEVAL | 0,000 | 50/50 | 47/50 |
| acessibilidade | REFERENCE_CONTEXT | 0,460 | 50/50 | 3/50 |

O controle de contexto vazio mantém a instrução de responder apenas pelo contexto; verifica o comportamento sem evidências, sem medir diretamente o conhecimento paramétrico do gerador.

## Perdas e limites

Gerações com falha técnica: 0. Avaliações com falha técnica: 0. Registros não avaliáveis: 37. Respostas com fatos e frase de abstenção: 135. Falhas não foram transformadas em zero ou em nota perfeita. Abstenções puras têm F ausente e cobertura zero.

Não houve validação humana independente do juiz. Os resultados dependem dos modelos, prompts, critérios e banco documental registrados. Os estratos pretendidos de paráfrase e necessidade de múltiplos chunks não foram validados independentemente. Não se apresentam métricas de cobertura literal de evidências sem um mapeamento documental verificado.

## Recursos da avaliação

Foram registradas 3130 chamadas ao juiz. Os registros de uso disponíveis somam 4004698 tokens de entrada e 133551 de saída, com uso de saída informado em 3130 chamadas. Valores ausentes não são substituídos por consumo zero. A planilha `avaliacao-recursos-final.csv` separa os procedimentos.

## Análise estatística

Estado: COMPUTED. Perguntas com quatro notas de fidelidade válidas: 130.

Dos 22 testes planejados, 22 puderam ser estimados. 0 comparações pareadas passaram pelo teste global e pela correção de Holm a 5%. A ausência de rejeição não demonstra equivalência entre estratégias.

| Hipótese | Diferença média | p sem correção | p Holm | Estimável |
|---|---:|---:|---:|---|
| global:astronomia | — | 0,84586 | 1,00000 | True |
| global:alimentacao | — | 0,67046 | 1,00000 | True |
| global:acessibilidade | — | 0,85753 | 1,00000 | True |
| interaction:strategy_by_corpus | — | 0,91418 | 1,00000 | True |
| pair:astronomia:VECTOR-BM25 | -0,039 | 0,52544 | 1,00000 | True |
| pair:astronomia:VECTOR-HYBRID | -0,031 | 0,54067 | 1,00000 | True |
| pair:astronomia:VECTOR-HYBRID_RERANK | -0,058 | 0,37038 | 1,00000 | True |
| pair:astronomia:BM25-HYBRID | 0,008 | 0,89465 | 1,00000 | True |
| pair:astronomia:BM25-HYBRID_RERANK | -0,018 | 0,71698 | 1,00000 | True |
| pair:astronomia:HYBRID-HYBRID_RERANK | -0,026 | 0,54592 | 1,00000 | True |
| pair:alimentacao:VECTOR-BM25 | 0,063 | 0,32565 | 1,00000 | True |
| pair:alimentacao:VECTOR-HYBRID | 0,053 | 0,38047 | 1,00000 | True |
| pair:alimentacao:VECTOR-HYBRID_RERANK | 0,010 | 0,85353 | 1,00000 | True |
| pair:alimentacao:BM25-HYBRID | -0,011 | 0,84720 | 1,00000 | True |
| pair:alimentacao:BM25-HYBRID_RERANK | -0,053 | 0,26880 | 1,00000 | True |
| pair:alimentacao:HYBRID-HYBRID_RERANK | -0,043 | 0,48987 | 1,00000 | True |
| pair:acessibilidade:VECTOR-BM25 | 0,042 | 0,47682 | 1,00000 | True |
| pair:acessibilidade:VECTOR-HYBRID | 0,040 | 0,49898 | 1,00000 | True |
| pair:acessibilidade:VECTOR-HYBRID_RERANK | 0,019 | 0,72839 | 1,00000 | True |
| pair:acessibilidade:BM25-HYBRID | -0,002 | 0,96950 | 1,00000 | True |
| pair:acessibilidade:BM25-HYBRID_RERANK | -0,023 | 0,67814 | 1,00000 | True |
| pair:acessibilidade:HYBRID-HYBRID_RERANK | -0,021 | 0,61162 | 1,00000 | True |
