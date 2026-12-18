package br.com.gabriellucas.tcc.rag.document.entity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.corpus.entity.Corpus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Documento ingerido de um corpus. Entidade nunca serializada na API; o UUID é gerado
 * pela aplicação (nunca pelo banco) para permitir manter referências estáveis.
 */
@Entity
@Table(name = "document", uniqueConstraints = @UniqueConstraint(
        name = "uq_document_corpus_sha256",
        columnNames = {"corpus_id", "sha256"}))
public class Document {

    @Id
    @Column(nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "corpus_id", nullable = false)
    private Corpus corpus;

    @Column(nullable = false, length = 255)
    private String filename;

    @Column(name = "media_type", nullable = false, length = 255)
    private String mediaType;

    @Column(name = "source_url", length = 2048)
    private String sourceUrl;

    @Column(length = 255)
    private String license;

    @Column(nullable = false, length = 64)
    private String sha256;

    @Column(name = "storage_path", nullable = false, length = 2048)
    private String storagePath;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private DocumentStatus status;

    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Document() {
        // JPA
    }

    public Document(UUID id, Corpus corpus, String filename, String mediaType, String sourceUrl,
                    String license, String sha256, String storagePath, Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.corpus = Objects.requireNonNull(corpus, "corpus");
        this.filename = Objects.requireNonNull(filename, "filename");
        this.mediaType = Objects.requireNonNull(mediaType, "mediaType");
        this.sourceUrl = sourceUrl;
        this.license = license;
        this.sha256 = Objects.requireNonNull(sha256, "sha256");
        this.storagePath = Objects.requireNonNull(storagePath, "storagePath");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.status = DocumentStatus.PROCESSING;
    }

    public UUID getId() {
        return id;
    }

    public Corpus getCorpus() {
        return corpus;
    }

    public String getFilename() {
        return filename;
    }

    public String getMediaType() {
        return mediaType;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public String getLicense() {
        return license;
    }

    public String getSha256() {
        return sha256;
    }

    public String getStoragePath() {
        return storagePath;
    }

    public DocumentStatus getStatus() {
        return status;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void markExtracted() {
        this.status = DocumentStatus.EXTRACTED;
        this.errorMessage = null;
    }

    public void markIndexing() {
        this.status = DocumentStatus.INDEXING;
        this.errorMessage = null;
    }

    public void markReady() {
        this.status = DocumentStatus.READY;
        this.errorMessage = null;
    }

    public void markFailed(String errorMessage) {
        this.status = DocumentStatus.FAILED;
        this.errorMessage = errorMessage;
    }
}