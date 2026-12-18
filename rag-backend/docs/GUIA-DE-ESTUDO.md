> Documento de desenvolvimento da API Java. A coleta final usou os scripts em Python e o avaliador Qwen3 4B Instruct 2507. Consulte o [relatório experimental](../../experimento/coleta-25-10/resultados/RESULTADOS-COLETA.md).

# Guia de estudo do RAG deste TCC

Este documento explica o projeto começando pelo problema e chegando às classes. A ideia é que você consiga acompanhar o código sem precisar conhecer RAG previamente.

## 1. O que é RAG

RAG significa *Retrieval-Augmented Generation*: geração aumentada por recuperação.

Um modelo de linguagem sozinho responde usando o que aprendeu no treinamento. Isso não garante que ele conheça os documentos do TCC nem que cite uma fonte correta. O RAG acrescenta uma etapa antes da resposta:

```text
documentos → texto → trechos → embeddings → busca dos trechos relevantes
                                               ↓
pergunta → embedding → trechos recuperados → prompt → modelo gerador
```

Um embedding é uma lista de números que representa o significado aproximado de um texto. Textos semanticamente próximos ficam próximos no espaço vetorial. O PostgreSQL com pgvector compara o vetor da pergunta com os vetores dos trechos.

O projeto também manterá BM25, uma busca lexical baseada nas palavras. As tarefas posteriores comparam busca vetorial, BM25, híbrida e híbrida com reranking.

## 2. O fluxo completo deste projeto

1. Um PDF é enviado para um corpus.
2. O sistema calcula o SHA-256, detecta o tipo e salva o arquivo original em armazenamento local.
3. Apache Tika extrai o texto e informa as páginas do PDF.
4. `TextNormalizer` normaliza Unicode e espaços.
5. `TextChunker` divide o texto em janelas de até 350 tokens, com sobreposição de 50 tokens.
6. Cada trecho é salvo em `document_chunk`, com hash, ordinal, contagem e procedência.
7. `DocumentEmbeddingService` envia os textos ao modelo de embeddings e salva vetores de 1024 dimensões em `chunk_embedding`.
8. `VectorSearchService` transforma uma pergunta em vetor e busca os trechos mais próximos de documentos `READY`.
9. As tarefas 06 e 07 acrescentarão BM25, fusão e reranking.
10. A tarefa 08 montará o prompt, chamará o gerador e registrará o resultado para avaliação.

## 3. Arquitetura do código

O projeto usa uma arquitetura em camadas, organizada por domínio:

```text
controller → service → repository → PostgreSQL
                 ↓
              modelos externos
```

O controller conhece HTTP. O service contém regras de negócio. O repository contém acesso a banco. Entity representa dados persistidos. DTO representa o formato de entrada ou saída da API. Config concentra propriedades e criação de clientes externos.

Essa separação segue SOLID: cada classe tem uma responsabilidade principal; serviços dependem de interfaces ou componentes especializados; trocar o modelo ou o banco não exige colocar código de persistência dentro do controller.

## 4. Classes principais

### Inicialização e configuração

`RagBackendApplication` inicia o Spring Boot.

`RagProperties` lê e valida `application.yml`. Ele concentra geração, embeddings, armazenamento, chunking, modelos locais e limites de recuperação. Assim, regras como dimensão 1024 e janela de 350 tokens não ficam espalhadas em classes.

`ModelConfiguration` cria os clientes Ollama de geração e embeddings somente quando a propriedade `enabled` está ativa. Se embeddings estiverem desligados, a aplicação pode iniciar sem Ollama.

`LocalModelsConfiguration`, `LocalModelService` e `NativeModelEngine` cuidam dos tokenizadores locais e do reranker ONNX da tarefa 03. Eles não são o gerador nem o embedding Ollama.

### Corpus

`Corpus` é a entidade que identifica uma base: astronomia, alimentação ou acessibilidade.

`CorpusRepository` consulta a tabela `corpus`.

`CorpusService` aplica as regras do domínio, como garantir que um corpus exista.

`CorpusController` expõe a listagem HTTP. Ele não acessa o banco diretamente.

### Documentos e ingestão

`Document` guarda metadados do arquivo, seu hash, caminho local e estado (`PROCESSING`, `EXTRACTED`, `INDEXING`, `READY` ou `FAILED`). É uma Entity, pois possui identidade e ciclo de vida.

`DocumentChunk` guarda cada trecho, seu ordinal, texto, hash, tokens e origem. Também é Entity porque precisa ser referenciado por embeddings e consultas.

`DocumentRepository` e `DocumentChunkRepository` fazem consultas JPA.

`DocumentController` recebe o multipart HTTP, lista documentos e lista chunks. Ele delega todo o comportamento para `DocumentIngestionService`.

`DocumentIngestionService` coordena o caso de uso de upload: valida, calcula hash, salva o original, extrai, divide e persiste. Ele não implementa o parser PDF nem o algoritmo de chunking.

`DocumentTextExtractor` usa Apache Tika para PDF e HTML.

`TextNormalizer` limpa Unicode e espaços sem apagar conteúdo.

`TextChunker` aplica a divisão por tokens e a sobreposição.

`DocumentStorage` grava o arquivo original fora do banco e retorna o caminho seguro. O banco guarda esse caminho e os metadados; não colocamos o PDF inteiro em uma coluna da tabela.

`DocumentStateService` é responsável exclusivamente pelas transições de estado. Isso evita que a ingestão, a indexação ou um controller alterem estados de forma inconsistente.

### Embeddings e busca

`ChunkEmbeddingRepository` usa `JdbcTemplate` porque `vector(1024)` é uma coluna específica do pgvector. Ele faz upsert, remove vetores antigos e executa a consulta vetorial parametrizada.

`DocumentEmbeddingService` percorre os chunks, chama o `EmbeddingModel` e persiste cada vetor. A inferência ocorre fora de uma transação longa; um erro não cria um vetor falso.

`VectorSearchService` transforma a pergunta em embedding e pede ao repository os candidatos. Ele limita a busca a 20 resultados, filtra corpus e documentos `READY`, converte distância em score e cria `RetrievedChunk`.

`RetrievedChunk` é um DTO imutável para transportar um resultado de busca entre as estratégias e a futura geração.

### Consultas e experimento

`RagQuery` registra uma pergunta, estratégia, estado, resposta, parâmetros e snapshot.

Os DTOs em `query/dto` congelam os parâmetros e resultados usados no experimento. Isso é essencial para reproduzir uma execução depois.

`RetrievalStrategy` enumera as quatro estratégias que serão comparadas.

`shared/error` contém exceções e o handler HTTP comum. Assim, erros de validação, conflito, indisponibilidade e arquivo grande têm respostas consistentes.

## 5. Por que existem duas formas de persistência

As entidades relacionais comuns usam Spring Data JPA porque o mapeamento é simples e expressivo. Embeddings usam `JdbcTemplate` porque o tipo `vector(1024)` e o operador `<=>` são específicos do pgvector. Essa divisão é intencional: cada repository usa a ferramenta adequada ao seu armazenamento.

## 6. O PDF já pode ser armazenado?

Sim. A task 04 já implementou o fluxo de upload real. O sistema pode receber PDF, validar o limite de 30 MB, detectar o formato, salvar o arquivo original em `rag.storage.directory`, registrar o documento no banco, extrair o texto e salvar os chunks.

O que ainda não acontece automaticamente no upload é a geração dos embeddings. Isso é separado de propósito: primeiro confirmamos que o documento foi extraído corretamente; depois indexamos os chunks com o modelo de embeddings.

Para testar o armazenamento, inicie o PostgreSQL no Docker do WSL, configure o diretório de armazenamento no `.env`, suba a aplicação e use:

```powershell
curl.exe -X POST "http://localhost:8080/api/corpora/astronomia/documents" `
  -F "file=@C:\caminho\arquivo.pdf" `
  -F "license=fonte do TCC"
```

Depois consulte:

```text
GET /api/corpora/astronomia/documents
GET /api/documents/{id}/chunks
```

O documento deve aparecer com estado `EXTRACTED` e quantidade de chunks maior que zero. Ele só deve se tornar `READY` depois que o fluxo de indexação terminar com sucesso. Portanto, já podemos começar a armazenar os PDFs reais; antes da coleta definitiva, convém testar um PDF de cada corpus e conferir visualmente os chunks e páginas extraídos.

## 7. O que falta para o RAG responder perguntas

As tasks 01 a 05 estão implementadas. Ainda faltam BM25, fusão das estratégias, montagem do contexto, geração com Ollama, persistência completa das respostas e exportação para avaliação. O armazenamento e a extração dos PDFs já são utilizáveis, mas a aplicação ainda não oferece o endpoint final de perguntas.

Ao estudar o código, siga esta ordem: `DocumentController` → `DocumentIngestionService` → `DocumentTextExtractor`/`TextChunker` → entities e repositories → `DocumentEmbeddingService` → `VectorSearchService`. Essa sequência acompanha o caminho real de um arquivo até a recuperação.
