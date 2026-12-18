# Modelos locais — tarefa 03

Tokenização e reranking executam dentro do processo Java/Spring. Não há serviço Python, FastAPI nem porta 8001. A interface `LocalModels` será usada pelas próximas tarefas de ingestão e recuperação; esta tarefa não cria um endpoint RAG.

O módulo `langchain4j-onnx-scoring` usa ONNX Runtime para inferência CPU e DJL para tokenização. Versões resolvidas pelo BOM atual: scoring 1.19.2-beta29, ONNX Runtime 1.22.0 e tokenizers 0.36.0. ONNX é o formato dos pesos, não um serviço separado.

## Preparação

No PowerShell, dentro de `rag-backend`:

```powershell
.\scripts\prepare-local-models.ps1
```

O script baixa aproximadamente 2,3 GB de pesos float32 e os tokenizadores para `data/models` (ignorado pelo Git), registra revisões e SHA-256 em `models.properties`. O Java confere esses hashes ao carregar os arquivos. Revisões fixadas:

| Uso | Repositório | Revisão |
|---|---|---|
| Tokenização dos embeddings | BAAI/bge-m3 | 5617a9f61b028005a4858fdac845db406aefb181 |
| Tokenização da geração | Qwen/Qwen3-8B | b968826d9c46dd6066d109eabc6255188de91218 |
| Reranking float32 | onnx-community/bge-reranker-v2-m3-ONNX | 6f5ff65298512715a1e669753bc754d2bc8f367b |

O último é a distribuição ONNX do BAAI/bge-reranker-v2-m3. Geração e cálculo dos embeddings continuam nos clientes Ollama existentes.

Para habilitar no `.env`:

```properties
RAG_LOCAL_MODELS_ENABLED=true
RAG_LOCAL_MODELS_DIRECTORY=./data/models
RAG_LOCAL_MODELS_THREADS=2
```

Execute a aplicação com `rag-backend` como diretório de trabalho. Por padrão, o componente fica desabilitado e não carrega pesos na inicialização. Arquivos ausentes ou recurso desabilitado produzem erro de indisponibilidade quando utilizados.

## Verificação no WSL

No Ubuntu/WSL, com Java 21 e Docker disponíveis:

```bash
cd rag-backend
bash ./mvnw -B -ntp -Pintegration -DlocalModelsSmoke=true verify
```

O smoke usa os arquivos reais e grava `target/local-models-smoke.txt`. Verifica encode/decode em português nos dois tokenizadores, rejeição de IDs inválidos, score maior para um trecho relevante e rejeição de um par acima de 1024 tokens. Os testes unitários verificam limites, duplicatas, lotes, scores inválidos e fechamento dos recursos. O perfil também verifica PostgreSQL/pgvector real via Testcontainers.

O reranker aceita 1–20 candidatos, preserva IDs e ordem e devolve scores brutos (não probabilidades). Processa lotes de dois, com acesso serializado, e rejeita pares pergunta/trecho acima de 1024 tokens antes da inferência. Ordenar e selecionar os melhores trechos pertence à tarefa 07.

## Evidência de execução — 12/10/2026

Comando acima concluído no Ubuntu/WSL, Java 21.0.12, CPU, dois threads: **BUILD SUCCESS**, 41 testes unitários + 11 de banco + 1 smoke real, sem falhas, erros ou testes ignorados.

- Texto: `A Terra orbita o Sol. A alimentação deve ser variada.` — 14 tokens BGE-M3, 15 tokens Qwen3; decode reproduziu o texto nos dois casos.
- Pergunta: `Qual estrela a Terra orbita?`
- Trecho relevante: `A Terra orbita o Sol, a estrela do Sistema Solar.` — score `7.601047039031982`.
- Trecho sem relação: `Uma alimentação variada inclui frutas e verduras.` — score `-11.037787437438965`.
- Primeira chamada de reranking, incluindo leitura/verificação dos pesos e carga: 105.863 ms. Isso não representa a latência de inferência com modelo já carregado.
- Par acima de 1024 tokens rejeitado antes da inferência.

Houve avisos do pool JDBC após o encerramento do container descartável de DatabaseIT enquanto o smoke executava; as 11 verificações do banco e a etapa Failsafe passaram. Esta evidência valida os componentes da tarefa 03, não a qualidade final do experimento nem o pipeline completo de RAG.
