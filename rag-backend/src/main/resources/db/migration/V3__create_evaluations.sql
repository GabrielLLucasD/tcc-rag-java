-- Cada tentativa é preservada, sem alterar a geração original.
CREATE TABLE rag_evaluation (
    id UUID PRIMARY KEY,
    query_id UUID NOT NULL REFERENCES rag_query(id),
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ,
    score DOUBLE PRECISION,
    error_message TEXT,
    snapshot_json JSONB NOT NULL,
    CONSTRAINT ck_evaluation_score CHECK (score IS NULL OR (score >= 0 AND score <= 1)),
    CONSTRAINT ck_evaluation_status CHECK (status IN ('RUNNING','SUCCEEDED','FAILED','NOT_SCORABLE'))
);
CREATE INDEX idx_rag_evaluation_query ON rag_evaluation(query_id, created_at);
