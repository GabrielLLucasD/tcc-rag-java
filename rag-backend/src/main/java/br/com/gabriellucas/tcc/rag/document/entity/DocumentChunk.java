package br.com.gabriellucas.tcc.rag.document.entity;

import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Trecho extraído de um documento. {document_id, ordinal} é único para que a
 * reindexação reuse os mesmos IDs de trecho e embeddings de forma estável.
 */
@Entity
@Table(name = "document_chunk", uniqueConstraints = @UniqueConstraint(
        name = "uq_document_chunk_ordinal",
        columnNames = {"document_id", "ordinal"}))
public class DocumentChunk {

    @Id
    @Column(nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private Document document;

    @Column(nullable = false)
    private int ordinal;

    @Column(nullable = false, columnDefinition = "text")
    private String text;

    @Column(name = "text_sha256", nullable = false, length = 64)
    private String textSha256;

    @Column(name = "token_count", nullable = false)
    private int tokenCount;

    @Column(name = "page_start")
    private Integer pageStart;

    @Column(name = "page_end")
    private Integer pageEnd;

    @Column(length = 255)
    private String section;

    protected DocumentChunk() {
        // JPA
    }

    public DocumentChunk(UUID id, Document document, int ordinal, String text, String textSha256,
                         int tokenCount, Integer pageStart, Integer pageEnd, String section) {
        this.id = Objects.requireNonNull(id, "id");
        this.document = Objects.requireNonNull(document, "document");
        this.ordinal = ordinal;
        this.text = Objects.requireNonNull(text, "text");
        this.textSha256 = Objects.requireNonNull(textSha256, "textSha256");
        this.tokenCount = tokenCount;
        this.pageStart = pageStart;
        this.pageEnd = pageEnd;
        this.section = section;
    }

    public UUID getId() {
        return id;
    }

    public Document getDocument() {
        return document;
    }

    public int getOrdinal() {
        return ordinal;
    }

    public String getText() {
        return text;
    }

    public String getTextSha256() {
        return textSha256;
    }

    public int getTokenCount() {
        return tokenCount;
    }

    public Integer getPageStart() {
        return pageStart;
    }

    public Integer getPageEnd() {
        return pageEnd;
    }

    public String getSection() {
        return section;
    }
}