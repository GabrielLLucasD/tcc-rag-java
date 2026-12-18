-- Persistência mínima do contrato: documentos, trechos, embeddings e consultas.

CREATE TABLE document (
    id UUID PRIMARY KEY,
    corpus_id VARCHAR(32) NOT NULL REFERENCES corpus(id),
    filename VARCHAR(255) NOT NULL,
    media_type VARCHAR(255) NOT NULL,
    source_url VARCHAR(2048),
    license VARCHAR(255),
    sha256 VARCHAR(64) NOT NULL,
    storage_path VARCHAR(2048) NOT NULL,
    status VARCHAR(32) NOT NULL,
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_document_corpus_sha256 UNIQUE (corpus_id, sha256)
);

CREATE INDEX idx_document_corpus_id ON document (corpus_id);
CREATE INDEX idx_document_corpus_status ON document (corpus_id, status);

CREATE TABLE document_chunk (
    id UUID PRIMARY KEY,
    document_id UUID NOT NULL REFERENCES document(id),
    ordinal INTEGER NOT NULL,
    text TEXT NOT NULL,
    text_sha256 VARCHAR(64) NOT NULL,
    token_count INTEGER NOT NULL,
    page_start INTEGER,
    page_end INTEGER,
    section VARCHAR(255),
    CONSTRAINT uq_document_chunk_ordinal UNIQUE (document_id, ordinal)
);

CREATE INDEX idx_document_chunk_document_id ON document_chunk (document_id);

CREATE TABLE chunk_embedding (
    chunk_id UUID PRIMARY KEY REFERENCES document_chunk(id),
    embedding vector(1024) NOT NULL,
    model VARCHAR(255) NOT NULL,
    model_revision VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE rag_query (
    id UUID PRIMARY KEY,
    corpus_id VARCHAR(32) NOT NULL REFERENCES corpus(id),
    question VARCHAR(2000) NOT NULL,
    strategy VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    answer TEXT,
    abstained BOOLEAN NOT NULL,
    model VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ,
    error_message TEXT,
    snapshot_json JSONB NOT NULL
);

CREATE INDEX idx_rag_query_corpus_id ON rag_query (corpus_id);
CREATE INDEX idx_rag_query_status ON rag_query (status);