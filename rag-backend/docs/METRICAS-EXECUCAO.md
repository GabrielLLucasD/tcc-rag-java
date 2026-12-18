# Registro de tokens e tempos das consultas

As métricas ficam no snapshot já existente de cada consulta, devolvido por POST/GET de consultas e persistido como JSON. Não há nova tabela, migração nem chamada adicional ao modelo.

## Tokens

- `usage.inputTokens` e `usage.outputTokens`: contagens informadas pelo provedor via LangChain4j, na mesma chamada que produz a resposta.
- Se o provedor não informar uso, `usage` fica `null`. Se informar só uma das contagens, a outra permanece `null`. Zero informado é preservado como zero.
- Não substituir essas contagens pela tokenização local do prompt: ela é usada para conferir limites, mas pode diferir da entrada efetiva preparada pelo provedor.
- A resposta fixa por ausência de contexto não chama o gerador; nesse caso `usage` e `generationMs` ficam `null`.
- Esses campos medem o uso de tokens da geração, não o consumo de embeddings, reranking, memória ou energia.

## Tempos

Todos os intervalos usam relógio monotônico e são registrados em milissegundos inteiros; execuções inferiores a 1 ms podem resultar em zero.

| Campo | Intervalo medido |
|---|---|
| `retrievalMs` | Busca, fusão quando aplicável e preparação dos resultados; exclui o intervalo de reordenação. A validação inicial de existência de documentos READY precede esse intervalo. |
| `rerankMs` | Preparação dos candidatos para o reranker, chamada de pontuação e ordenação/seleção final. Zero quando não há reordenação. |
| `generationMs` | Chamada síncrona ao cliente do gerador, incluindo transporte HTTP, espera e eventual carga do modelo pelo provedor. Não representa apenas inferência do modelo. |
| `totalMs` | Após a gravação inicial de RUNNING, desde a recuperação até a geração e o processamento de seu resultado, ou a decisão de abstenção. Exclui a montagem final do snapshot e a gravação de SUCCEEDED. |

Os intervalos de recuperação e reordenação não se sobrepõem. O total também inclui montagem/validação do contexto e do prompt, portanto não deve ser tratado como a soma exata dos três campos; há ainda arredondamento para milissegundos.

## Resposta preservada e limites

`rawOutput` guarda o texto retornado pelo modelo antes de remover espaços nas extremidades, não o JSON completo da resposta HTTP. `answer` mantém a resposta normalizada com `trim()`. O nome do modelo informado pelo provedor é preservado; quando ausente, utiliza-se o nome configurado.

Não é necessário executar novamente o modelo para consultar métricas no histórico. Em caso de erro de geração, a consulta é marcada como FAILED pelo fluxo existente; esta implementação não acrescenta medições parciais de falhas ao snapshot.

A comparação de tempos exige registrar hardware e condições de execução, incluindo aquecimento, concorrência e rede. Testes com dublês verificam o registro dos metadados, mas não comprovam a latência nem a disponibilidade das contagens em uma execução real do modelo instalado. O smoke com Ollama continua necessário antes da coleta final.
