package br.com.gabriellucas.tcc.rag.query.entity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.corpus.entity.Corpus;
import br.com.gabriellucas.tcc.rag.query.dto.QuerySnapshot;
import br.com.gabriellucas.tcc.rag.retrieval.RetrievalStrategy;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Consulta RAG persistida. {@code snapshot_json} é mapeado com {@link JdbcTypeCode}(JSON):
 * o Hibernate usa um {@code JsonJavaType} e serializa/deserializa com o mapper Jackson
 * configurado (ver {@code hibernate.type.json_format_mapper} no application.yml).
 */
@Entity
@Table(name = "rag_query")
public class RagQuery {

    @Id
    @Column(nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "corpus_id", nullable = false)
    private Corpus corpus;

    @Column(nullable = false, length = 2000)
    private String question;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private RetrievalStrategy strategy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private QueryStatus status;

    @Column(columnDefinition = "text")
    private String answer;

    @Column(nullable = false)
    private boolean abstained;

    @Column(length = 255)
    private String model;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "snapshot_json", nullable = false)
    private QuerySnapshot snapshot;

    protected RagQuery() {
        // JPA
    }

    public RagQuery(UUID id, Corpus corpus, String question, RetrievalStrategy strategy, Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.corpus = Objects.requireNonNull(corpus, "corpus");
        this.question = Objects.requireNonNull(question, "question");
        this.strategy = Objects.requireNonNull(strategy, "strategy");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.status = QueryStatus.RUNNING;
        this.abstained = false;
        this.snapshot = QuerySnapshot.empty();
    }

    public UUID getId() {
        return id;
    }

    public Corpus getCorpus() {
        return corpus;
    }

    public String getQuestion() {
        return question;
    }

    public RetrievalStrategy getStrategy() {
        return strategy;
    }

    public QueryStatus getStatus() {
        return status;
    }

    public String getAnswer() {
        return answer;
    }

    public boolean isAbstained() {
        return abstained;
    }

    public String getModel() {
        return model;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public QuerySnapshot getSnapshot() {
        return snapshot;
    }

    /** Substitui o snapshot parcial durante a execução (auditoria progressiva). */
    public void updateSnapshot(QuerySnapshot snapshot) {
        this.snapshot = Objects.requireNonNull(snapshot, "snapshot");
    }

    /** RUNNING → SUCCEEDED, gravando resposta, omissão, modelo e snapshot final. */
    public void complete(String answer, boolean abstained, String model, QuerySnapshot snapshot,
                         Instant finishedAt) {
        this.status = QueryStatus.SUCCEEDED;
        this.answer = answer;
        this.abstained = abstained;
        this.model = model;
        this.snapshot = Objects.requireNonNull(snapshot, "snapshot");
        this.finishedAt = finishedAt;
    }

    /** Qualquer estado → FAILED, persistindo o motivo. */
    public void fail(String errorMessage, Instant finishedAt) {
        this.status = QueryStatus.FAILED;
        this.errorMessage = errorMessage;
        this.finishedAt = finishedAt;
    }
}