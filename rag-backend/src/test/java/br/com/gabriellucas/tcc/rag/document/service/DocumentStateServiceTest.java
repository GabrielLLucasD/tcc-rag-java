package br.com.gabriellucas.tcc.rag.document.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.corpus.entity.Corpus;
import br.com.gabriellucas.tcc.rag.document.entity.Document;
import br.com.gabriellucas.tcc.rag.document.entity.DocumentStatus;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentRepository;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentChunkRepository;
import br.com.gabriellucas.tcc.rag.shared.error.ConflictException;
import br.com.gabriellucas.tcc.rag.shared.error.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Regras de transição de estado dos documentos; sem banco nem rede. */
class DocumentStateServiceTest {

    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final DocumentChunkRepository chunks = mock(DocumentChunkRepository.class);
    private final DocumentStateService service = new DocumentStateService(documents, chunks);
    private final Corpus corpus = mock(Corpus.class);
    private final UUID id = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(documents.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void marksExtractedFromProcessing() {
        given(doc(DocumentStatus.PROCESSING));
        Document result = service.markExtracted(id);
        assertThat(result.getStatus()).isEqualTo(DocumentStatus.EXTRACTED);
        verify(documents).save(any(Document.class));
    }

    @Test
    void rejectsExtractFromReady() {
        given(doc(DocumentStatus.READY));
        assertThatThrownBy(() -> service.markExtracted(id))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PROCESSING");
        verify(documents, never()).save(any());
    }

    @Test
    void beginsIndexingFromExtractedOrReady() {
        given(doc(DocumentStatus.EXTRACTED));
        assertThat(service.beginIndexing(id).getStatus()).isEqualTo(DocumentStatus.INDEXING);

        given(doc(DocumentStatus.READY));
        assertThat(service.beginIndexing(id).getStatus()).isEqualTo(DocumentStatus.INDEXING);
    }

    @Test
    void rejectsBeginIndexingFromProcessingOrFailedWithoutChunks() {
        given(doc(DocumentStatus.PROCESSING));
        assertThatThrownBy(() -> service.beginIndexing(id))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("EXTRACTED, READY");

        given(doc(DocumentStatus.FAILED));
        assertThatThrownBy(() -> service.beginIndexing(id))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("não possui trechos");
        verify(documents, never()).save(any());
    }

    @Test
    void retriesFailedDocumentWithChunksAndClearsPreviousError() {
        given(doc(DocumentStatus.FAILED));
        when(chunks.countByDocumentId(id)).thenReturn(2L);

        Document result = service.beginIndexing(id);

        assertThat(result.getStatus()).isEqualTo(DocumentStatus.INDEXING);
        assertThat(result.getErrorMessage()).isNull();
        verify(documents).save(result);
    }

    @Test
    void rejectsAlreadyIndexingDocument() {
        given(doc(DocumentStatus.INDEXING));
        assertThatThrownBy(() -> service.beginIndexing(id))
                .isInstanceOf(ConflictException.class);
        verify(documents, never()).save(any());
    }

    @Test
    void marksReadyOnlyFromIndexing() {
        given(doc(DocumentStatus.INDEXING));
        Document result = service.markReady(id);
        assertThat(result.getStatus()).isEqualTo(DocumentStatus.READY);
        assertThat(result.getErrorMessage()).isNull();

        given(doc(DocumentStatus.EXTRACTED));
        assertThatThrownBy(() -> service.markReady(id))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("INDEXING");
    }

    @Test
    void marksFailedFromAnyStatePersistingError() {
        given(doc(DocumentStatus.INDEXING));
        Document result = service.markFailed(id, "Ollama indisponível");
        assertThat(result.getStatus()).isEqualTo(DocumentStatus.FAILED);
        assertThat(result.getErrorMessage()).isEqualTo("Ollama indisponível");
        verify(documents).save(any(Document.class));
    }

    @Test
    void requiredLookupThrowsResourceNotFound() {
        when(documents.findById(id)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getRequired(id))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(id.toString());
    }

    private void given(Document document) {
        when(documents.findById(id)).thenReturn(Optional.of(document));
    }

    private static Document doc(DocumentStatus status) {
        Document document = new Document(UUID.randomUUID(), mock(Corpus.class), "artigo.pdf",
                "application/pdf", "https://exemplo.org/artigo.pdf", "CC-BY",
                "0".repeat(64), "data/artigo.pdf", Instant.parse("2026-01-01T00:00:00Z"));
        switch (status) {
            case EXTRACTED -> document.markExtracted();
            case INDEXING -> {
                document.markExtracted();
                document.markIndexing();
            }
            case READY -> {
                document.markExtracted();
                document.markIndexing();
                document.markReady();
            }
            case FAILED -> document.markFailed("erro anterior");
            default -> {
            }
        }
        return document;
    }
}
