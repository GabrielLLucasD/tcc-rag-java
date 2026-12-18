> Documento de desenvolvimento da API Java. A coleta final usou os scripts em Python e o avaliador Qwen3 4B Instruct 2507. Consulte o [relatório experimental](../../experimento/coleta-25-10/resultados/RESULTADOS-COLETA.md).

# Avaliação automatizada de fidelidade

Implementação de 25/10/2026. Fluxo Java integrado ao RAG existente, sem serviço Python/Ragas. As pontuações são estimativas automatizadas, sem validação humana independente. A execução técnica não demonstra validade nas três bases.

## Preparação e modelo

Ollama 0.40.11 instalado no Windows via pacote oficial `Ollama.Ollama`. Modelo inicial de piloto: `gemma3:4b`, diferente da família Qwen3 usada na geração. Download de aproximadamente 3,35 GB. A máquina possui GTX 1050 Ti/4 GB e aproximadamente 16 GB de RAM; inferência pode utilizar CPU e ser lenta. A escolha não comprova qualidade suficiente como juiz.

Revisão instalada em 25/10/2026:

```text
gemma3:4b - Q4_K_M
68ceab7e468a31c988b44d5a4984a0e21f58c4f7158c6ce29c1804babac38df7
```

Configurar no `.env` dentro de `rag-backend` e reiniciar o backend:

```properties
RAG_EVALUATION_ENABLED=true
OLLAMA_EVALUATION_BASE_URL=http://localhost:11434
OLLAMA_EVALUATION_MODEL=gemma3:4b
```

PostgreSQL e Ollama precisam estar acessíveis. Flyway aplica V3 automaticamente. Geração e embeddings podem ficar desabilitados para avaliar consultas já persistidas. A instalação do Gemma não instala Qwen3 nem o modelo de embeddings.

Defaults em `application.yml`: temperatura 0, semente 42, contexto 16.384, saída máxima 4.096 tokens, timeout 900 s e keep-alive cinco minutos. Semente/temperatura não garantem determinismo. Não atualizar modelo/prompt durante a coleta. O serviço serializa avaliações; a recuperação de tentativas interrompidas assume uma única instância local do backend.

## API e lote

```powershell
$queryId = 'UUID_DA_CONSULTA'
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/queries/$queryId/evaluations" -TimeoutSec 960
Invoke-RestMethod -Uri "http://localhost:8080/api/queries/$queryId/evaluations"
```

`GET /api/evaluations/{id}` consulta uma tentativa. Somente consultas `SUCCEEDED` podem ser avaliadas. Cada POST cria uma tentativa; não repetir julgamentos válidos por nota baixa. Em timeout do cliente, consultar a lista antes de repetir: o servidor pode ter concluído. Leituras continuam disponíveis com avaliação desabilitada.

Para lote, preparar CSV com IDs das consultas já geradas. Só `queryId` é obrigatório; demais campos identificam o experimento para exportação:

```csv
queryId,questionId,corpusId,strategy,split
UUID_REAL,Q001,astronomia,BM25,pilot
```

```powershell
.\scripts\evaluate-queries.ps1 -InputCsv .\data\consultas-piloto.csv
```

O script processa sequencialmente e grava JSONL completo e CSV resumido em `data/evaluations`. Rejeita IDs inválidos/duplicados. Cada execução cria arquivos novos; para retomar, preparar CSV só com pendências, conferindo o backend. Não tratar tentativas como observações independentes. Rótulos de corpus/estratégia do CSV precisam corresponder à geração; não são enviados ao juiz. O script não cria o banco de perguntas nem executa a geração das quatro estratégias.

## Protocolo faithfulness-v1

1. Lê pergunta, resposta e `snapshot.sentChunks` da geração original. Reconstrói o contexto com a formatação do `ContextBuilder`, `[C1] fonte\ntexto`. Não usa candidatos descartados, resposta de referência nem documentos externos.
2. Envia somente pergunta, resposta e contexto em JSON. O juiz não recebe técnica nem nome do gerador. Prompt versionado em `src/main/resources/evaluation-system-prompt.txt`. Instruções e dados são reunidos em uma mensagem user: o template Gemma instalado converte system em user, e turnos user consecutivos produziram omissão de afirmações no primeiro teste. A requisição completa preserva essa formatação.
3. Solicita decomposição de toda a resposta em afirmações atômicas e julgamento em uma chamada com JSON Schema. Categorias: `SUPPORTED`, `CONTRADICTED`, `UNSUPPORTED`.
4. Exige justificativa e evidência literal para suporte/contradição. Valida estrutura, duplicatas e presença das citações no contexto, ignorando diferenças de espaços. Essa checagem não verifica se a evidência implica semanticamente a afirmação.
5. Calcula em Java `supportedClaims / totalClaims`. Contradição e falta de suporte entram no denominador e não no numerador.

O modelo pode errar tanto na segmentação quanto no julgamento. O schema não assegura correção semântica. A fidelidade não mede automaticamente correção, completude ou qualidade da recuperação.

O orçamento de entrada usa um limite conservador de bytes UTF-8, schema e margem de template. Rejeita entradas grandes em vez de cortar evidências. É um controle conservador, não tokenização exata. Se necessário, aumentar a janela antes da coleta e manter a configuração comum. Término de saída diferente de `stop` é rejeitado.

## Estados e registros

| Estado | Nota | Significado |
|---|---|---|
| RUNNING | ausente | Tentativa iniciada |
| SUCCEEDED | 0 a 1 | Afirmações julgadas com saída válida |
| NOT_SCORABLE | ausente | Abstenção marcada pelo gerador, resposta vazia ou nenhuma afirmação verificável |
| FAILED | ausente | Falha de comunicação, JSON inválido, evidência inexistente, truncamento ou outro erro |

Abstenção não recebe 1 automaticamente. Uma nota 0 válida significa nenhuma afirmação sustentada; falha técnica não vira zero. Abstenções acompanhadas de outras afirmações dependem da classificação do gerador/juiz e merecem inspeção no piloto.

`rag_evaluation` preserva cada tentativa com UUID, consulta, horários, status, nota e motivo de falha. O snapshot contém entrada/SHA-256, prompt/protocolo, parâmetros, metadata/digest/quantização, versão Ollama, requisição, resposta bruta, afirmações e duração. Tokens e tempos nativos ficam em `rawResponse` (`prompt_eval_count`, `eval_count`, `total_duration`, `load_duration` etc.), separados da geração. A revisão é conferida antes/depois da chamada. Na inicialização, tentativas RUNNING abandonadas viram FAILED; nada é reexecutado automaticamente.

## Verificação e limites

Testes unitários verificam cálculo, falhas, ausência de afirmações, evidência inventada, abstenção e truncamento. `DatabaseIT` verifica a persistência das tentativas em PostgreSQL real. O teste real opt-in usa somente três exemplos sintéticos:

```powershell
$env:JAVA_HOME='C:/Program Files/Java/jdk-25'
.\mvnw.cmd -o -B -ntp '-Dtest=OllamaEvaluationSmokeTest' '-DevaluationSmoke=true' test
```

Saída: `target/evaluation-smoke.jsonl`. Aprovação comprova funcionamento em exemplos simples, não validade nas 150 perguntas. Antes da coleta, fechar modelo/prompt e conferir piloto das três bases. Auditoria pelo autor e ausência de segundo avaliador devem ser relatadas conforme realizadas. Significância estatística não corrige viés do juiz.

Referências: [API Ollama](https://docs.ollama.com/api/chat), [Windows](https://docs.ollama.com/windows), [Gemma 3](https://ollama.com/library/gemma3).

## Evidência de execução — 25/10/2026

- Windows/JDK 25, alvo Java 21: `mvnw.cmd -o -B -ntp -DevaluationSmoke=true verify` concluiu com **103 testes, zero falhas, erros ou ignorados**. Inclui 102 testes comuns e um teste real com três fixtures diferentes dos exemplos do prompt.
- O modelo real classificou corretamente: arquivo de 12 páginas (`SUPPORTED`), horário de biblioteca divergente (`CONTRADICTED`) e tamanho de equipe ausente no contexto (`UNSUPPORTED`). Respostas completas em `target/evaluation-smoke.jsonl`; log em `target/evaluation-final-build.log`.
- Ubuntu/WSL/Java 21: testes focados do avaliador mais `DatabaseIT` em PostgreSQL 17.11/pgvector real, **8 testes comuns e 12 de banco aprovados**. A migração V3 e preservação de tentativas com nota/falha sem nota foram verificadas. Log de integração: `/tmp/tcc-evaluation-integration.log` no WSL.
- Primeiros testes reais revelaram omissão de afirmação e falta de evidência literal; foram corrigidos a formatação da mensagem e exemplos no prompt. Saídas inválidas foram rejeitadas. Essa correção não demonstra ausência de outros erros nas bases reais.
- Script de lote conferido pelo parser PowerShell. Não houve execução de lote final, auditoria humana, nem validação de qualidade por domínio. O `.env` local foi habilitado; o backend precisa ser iniciado/reiniciado com PostgreSQL disponível para usar os endpoints.
