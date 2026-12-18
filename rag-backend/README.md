# API de recuperação e geração

O projeto usa Spring Boot, Java com alvo de compilação 21, Maven Wrapper e PostgreSQL 17 com pgvector. A execução do experimento usou JDK 25.

## Compilar e testar

No Windows, abra o PowerShell nesta pasta e execute `.\mvnw.cmd verify`. Em Linux ou macOS, use `./mvnw verify`. O perfil opcional `-Pintegration` requer Docker.

## Executar localmente

1. Copie `.env.example` para `.env` e defina uma senha local exclusiva para o banco.
2. Execute `docker compose up -d postgres`. O Compose publica o banco em 127.0.0.1 na porta 5433 por padrão.
3. Execute `.\mvnw.cmd spring-boot:run` ou `./mvnw spring-boot:run`. O Flyway aplica as migrações na inicialização.
4. Confira `GET /api/health`, `GET /api/corpora` e a documentação interativa em `http://localhost:8080/swagger-ui.html`.

A API aceita documentos em `POST /api/corpora/{corpusId}/documents`. A indexação usa `POST /api/documents/{id}/index`. A busca é exposta em `GET /api/retrieval/search`. O banco inicia sem os documentos da pesquisa.

## Modelos

A geração, os embeddings e a avaliação ficam desativados por padrão. Para preparar tokenizadores e o modelo de reordenação, consulte [modelos locais](docs/MODELOS-LOCAIS.md). Os recursos que usam Ollama requerem uma instância local e os modelos correspondentes. Para embeddings, configure `OLLAMA_EMBEDDING_MODEL=bge-m3` e `RAG_EMBEDDING_ENABLED=true`.

Os valores do exemplo são do desenvolvimento da API. A coleta do artigo usou o backend para recuperação e os [scripts do experimento](../experimento/coleta-25-10) para geração e avaliação. Consulte os [manifestos finais](../experimento/coleta-25-10/configuracao) para distinguir os parâmetros de cada etapa.
