package br.com.gabriellucas.tcc.rag.document.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import br.com.gabriellucas.tcc.rag.corpus.entity.Corpus;
import br.com.gabriellucas.tcc.rag.corpus.service.CorpusService;
import br.com.gabriellucas.tcc.rag.document.entity.Document;
import br.com.gabriellucas.tcc.rag.document.entity.DocumentChunk;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentChunkRepository;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentRepository;
import br.com.gabriellucas.tcc.rag.document.service.TextChunker.Segment;
import br.com.gabriellucas.tcc.rag.localmodel.LocalModels;
import br.com.gabriellucas.tcc.rag.shared.error.InvalidRequestException;
import br.com.gabriellucas.tcc.rag.shared.error.PayloadTooLargeException;
import br.com.gabriellucas.tcc.rag.shared.error.ResourceNotFoundException;
import br.com.gabriellucas.tcc.rag.shared.error.ServiceUnavailableException;
import br.com.gabriellucas.tcc.rag.shared.error.UnsupportedMediaTypeException;
import br.com.gabriellucas.tcc.rag.testsupport.TestRagProperties;
import br.com.gabriellucas.tcc.rag.testsupport.WhitespaceTokenizerDouble;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

class DocumentIngestionServiceTest {

    private static final String HTML = "<html><body><p>Conteúdo do documento em português.</p></body></html>";
    private static final byte[] HTML_BYTES = HTML.getBytes(StandardCharsets.UTF_8);
    private static final String CORPUS = "astronomia";

    private final CorpusService corpora = mock(CorpusService.class);
    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final DocumentChunkRepository chunks = mock(DocumentChunkRepository.class);
    private final DocumentStateService states = mock(DocumentStateService.class);
    private final DocumentTextExtractor extractor = mock(DocumentTextExtractor.class);
    private final DocumentStorage storage = mock(DocumentStorage.class);
    private final AtomicReference<Document> saved = new AtomicReference<>();
    private final List<DocumentChunk> persistedChunks = new ArrayList<>();

    private final DocumentIngestionService service = new DocumentIngestionService(corpora, documents,
            chunks, states, extractor,
            new TextChunker(new WhitespaceTokenizerDouble(), TestRagProperties.chunking(350, 50)),
            storage, new ImmediateTransactions());

    @BeforeEach
    void setUp() throws Exception {
        Corpus corpus = corpus(CORPUS);
        when(corpora.getRequired(CORPUS)).thenReturn(corpus);
        when(documents.findByCorpusIdAndSha256(anyString(), anyString())).thenReturn(Optional.empty());
        when(documents.save(any(Document.class))).thenAnswer(invocation -> {
            Document document = invocation.getArgument(0);
            saved.set(document);
            return document;
        });
        when(documents.findById(any(UUID.class))).thenAnswer(invocation -> Optional.ofNullable(saved.get()));
        // Modela o DocumentStateService real: ele muta a entidade persistida
        doAnswer(invocation -> {
            saved.get().markExtracted();
            return saved.get();
        }).when(states).markExtracted(any(UUID.class));
        doAnswer(invocation -> {
            saved.get().markFailed(invocation.getArgument(1, String.class));
            return saved.get();
        }).when(states).markFailed(any(UUID.class), anyString());
        when(chunks.countByDocumentId(any(UUID.class))).thenReturn(2L);
        when(chunks.saveAll(any())).thenAnswer(invocation -> {
            ((Iterable<DocumentChunk>) invocation.getArgument(0)).forEach(persistedChunks::add);
            return invocation.getArgument(0);
        });
        when(storage.store(any(), any(), any())).thenReturn("data/documents/novo.html");
        when(extractor.extract(any(), any(), any())).thenReturn(List.of(
                new Segment("Primeiro trecho do documento.", 1, null),
                new Segment("Segundo trecho do documento.", 2, null)));
    }

    @Test
    void storesOriginalCreatesDocumentAndPersistsChunksWithRealOrigin() throws Exception {
        var result = service.upload(CORPUS, upload(), "https://exemplo.org/artigo", "CC-BY-4.0");

        assertThat(result.existing()).isFalse();
        assertThat(result.document().corpusId()).isEqualTo(CORPUS);
        assertThat(result.document().filename()).isEqualTo("documento.html");
        assertThat(result.document().status()).isEqualTo("EXTRACTED");
        assertThat(result.document().chunkCount()).isEqualTo(2L);
        assertThat(result.document().errorMessage()).isNull();

        Document document = saved.get();
        // findById é o stub que aplica markExtracted, como o estado real após a transação 2
        assertThat(document.getStatus().name()).isEqualTo("EXTRACTED");
        assertThat(document.getStoragePath()).isEqualTo("data/documents/novo.html");
        assertThat(document.getSha256()).isEqualTo(sha256(HTML_BYTES));
        assertThat(document.getSourceUrl()).isEqualTo("https://exemplo.org/artigo");
        assertThat(document.getLicense()).isEqualTo("CC-BY-4.0");

        List<DocumentChunk> entities = persistedChunks;
        assertThat(entities).hasSize(2);
        assertThat(entities).extracting(DocumentChunk::getOrdinal).containsExactly(0, 1);
        assertThat(entities.get(0).getText()).isEqualTo("Primeiro trecho do documento.");
        assertThat(entities.get(0).getTextSha256()).isEqualTo(sha256("Primeiro trecho do documento."
                .getBytes(StandardCharsets.UTF_8)));
        assertThat(entities.get(0).getPageStart()).isEqualTo(1);
        assertThat(entities.get(0).getPageEnd()).isEqualTo(1);
        assertThat(entities.get(1).getPageStart()).isEqualTo(2);
        assertThat(entities).allSatisfy(entity -> {
            assertThat(entity.getId()).isNotNull();
            // 4 palavras por segmento com o tokenizer dublê
            assertThat(entity.getTokenCount()).isEqualTo(4);
            assertThat(entity.getSection()).isNull();
        });
        verify(states).markExtracted(document.getId());
    }

    @Test
    void stripsPathFromFilenameAndNeverUsesItAsStoragePath() throws Exception {
        var result = service.upload(CORPUS,
                new MockMultipartFile("file", "../../etc/guia.html", "text/html", HTML_BYTES), null, null);

        assertThat(result.document().filename()).isEqualTo("guia.html");
        assertThat(saved.get().getStoragePath()).doesNotContain("guia", "..");
        verify(storage).store(any(), any(UUID.class), eq(".html"));
    }

    @Test
    void returnsExistingDocumentWithoutRedoingIngestion() throws Exception {
        Document existing = document("documento.html", "text/html", sha256(HTML_BYTES));
        when(documents.findByCorpusIdAndSha256(CORPUS, sha256(HTML_BYTES)))
                .thenReturn(Optional.of(existing));

        var result = service.upload(CORPUS, upload(), null, null);

        assertThat(result.existing()).isTrue();
        assertThat(result.document().id()).isEqualTo(existing.getId());
        assertThat(result.document().status()).isEqualTo("EXTRACTED");
        assertThat(result.document().chunkCount()).isEqualTo(2L);
        verifyNoInteractions(extractor, storage);
        verify(documents, never()).save(any());
        verify(states, never()).markExtracted(any());
    }

    @Test
    void resolvesConcurrentDuplicateFromUniqueConstraintAndRemovesStoredFile() throws Exception {
        Document winner = document("documento.html", "text/html", sha256(HTML_BYTES));
        when(documents.findByCorpusIdAndSha256(CORPUS, sha256(HTML_BYTES)))
                .thenReturn(Optional.empty(), Optional.of(winner));
        when(documents.save(any(Document.class)))
                .thenThrow(new DataIntegrityViolationException("uq_document_corpus_sha256"));

        var result = service.upload(CORPUS, upload(), null, null);

        assertThat(result.existing()).isTrue();
        assertThat(result.document().id()).isEqualTo(winner.getId());
        verify(storage).deleteQuietly("data/documents/novo.html");
        verifyNoInteractions(extractor);
    }

    @Test
    void rejectsUnsupportedContentWith415BeforeCreatingAnything() {
        var file = new MockMultipartFile("file", "notas.txt", "text/plain",
                "texto simples, sem PDF nem HTML".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.upload(CORPUS, file, null, null))
                .isInstanceOf(UnsupportedMediaTypeException.class);

        verifyNoInteractions(documents, storage, extractor, states);
    }

    @Test
    void rejectsEmptyFileAndOversizedFileWith400And413() {
        var empty = new MockMultipartFile("file", "vazio.html", "text/html", new byte[0]);
        assertThatThrownBy(() -> service.upload(CORPUS, empty, null, null))
                .isInstanceOf(InvalidRequestException.class);

        var oversized = new MockMultipartFile("file", "grande.html", "text/html",
                new byte[(int) DocumentIngestionService.MAX_UPLOAD_BYTES + 1]);
        assertThatThrownBy(() -> service.upload(CORPUS, oversized, null, null))
                .isInstanceOf(PayloadTooLargeException.class);

        assertThatThrownBy(() -> service.upload(CORPUS, null, null, null))
                .isInstanceOf(InvalidRequestException.class);
        verifyNoInteractions(documents, storage, extractor);
    }

    @Test
    void rejectsUnknownCorpusWith404BeforeReadingTheFile() {
        when(corpora.getRequired("inexistente"))
                .thenThrow(new ResourceNotFoundException("Corpus não encontrado: inexistente"));

        assertThatThrownBy(() -> service.upload("inexistente", upload(), null, null))
                .isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(documents, storage, extractor);
    }

    @Test
    void rejectsMetadataBeyondColumnLimitsWith400() {
        assertThatThrownBy(() -> service.upload(CORPUS, upload(), "x".repeat(2049), null))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("sourceUrl");
        assertThatThrownBy(() -> service.upload(CORPUS, upload(), null, "x".repeat(256)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("license");
        verifyNoInteractions(documents, storage, extractor);
    }

    @Test
    void emptyExtractionFailsExplicitlyAndKeepsDocumentNotUsable() throws Exception {
        when(extractor.extract(any(), any(), any())).thenReturn(List.of());
        when(chunks.countByDocumentId(any(UUID.class))).thenReturn(0L);

        var result = service.upload(CORPUS, upload(), null, null);

        assertThat(result.existing()).isFalse();
        assertThat(result.document().status()).isEqualTo("FAILED");
        assertThat(result.document().chunkCount()).isZero();
        assertThat(result.document().errorMessage()).contains("Extração vazia");
        verify(states).markFailed(eq(saved.get().getId()), contains("Extração vazia"));
        verify(chunks, never()).saveAll(any());
        verify(storage, never()).deleteQuietly(any());
    }

    @Test
    void missingTokenizerRecordsFailureAndReturns503InsteadOfSuccess() throws Exception {
        LocalModels disabled = new LocalModels() {
            @Override
            public long[] encode(String text, Tokenizer tokenizer) {
                throw new ServiceUnavailableException(
                        "Modelos locais desabilitados ou encerrados");
            }

            @Override
            public String decode(long[] tokens, Tokenizer tokenizer) {
                throw new ServiceUnavailableException(
                        "Modelos locais desabilitados ou encerrados");
            }

            @Override
            public RerankResult rerank(String question, List<Candidate> candidates) {
                throw new UnsupportedOperationException();
            }
        };
        DocumentIngestionService withoutTokenizer = new DocumentIngestionService(corpora, documents,
                chunks, states, extractor, new TextChunker(disabled, TestRagProperties.chunking(350, 50)),
                storage, new ImmediateTransactions());

        assertThatThrownBy(() -> withoutTokenizer.upload(CORPUS, upload(), null, null))
                .isInstanceOf(ServiceUnavailableException.class);

        verify(states).markFailed(eq(saved.get().getId()), contains("Modelos locais"));
        verify(chunks, never()).saveAll(any());
    }

    @Test
    void listsDocumentsAndChunksOnlyForExistingResources() {
        Document first = document("a.pdf", "application/pdf", "a".repeat(64));
        Document second = document("b.pdf", "application/pdf", "b".repeat(64));
        when(documents.findByCorpusIdOrderByCreatedAtAscIdAsc(CORPUS)).thenReturn(List.of(first, second));
        when(chunks.countByDocumentId(first.getId())).thenReturn(1L);
        when(chunks.countByDocumentId(second.getId())).thenReturn(0L);

        var listed = service.list(CORPUS);

        assertThat(listed).extracting(document -> document.id().toString())
                .containsExactly(first.getId().toString(), second.getId().toString());
        assertThat(listed).extracting(document -> document.chunkCount())
                .containsExactly(1L, 0L);
        assertThat(listed).allSatisfy(document -> {
            assertThat(document.corpusId()).isEqualTo(CORPUS);
            assertThat(document.status()).isEqualTo("EXTRACTED");
        });
        assertThat(service.listChunks(first.getId())).isEmpty();
    }

    private static MockMultipartFile upload() {
        return new MockMultipartFile("file", "documento.html", "text/html", HTML_BYTES);
    }

    private static Corpus corpus(String id) {
        Corpus corpus = mock(Corpus.class);
        when(corpus.getId()).thenReturn(id);
        return corpus;
    }

    private static Document document(String filename, String mediaType, String sha256) {
        Document document = new Document(UUID.randomUUID(), corpus(CORPUS), filename, mediaType,
                null, null, sha256, "data/documents/" + UUID.randomUUID() + ".bin", Instant.now());
        document.markExtracted();
        return document;
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    /** Transação imediata: executa o callback sem banco, para o teste unitário. */
    private static final class ImmediateTransactions implements PlatformTransactionManager {
        @Override
        public TransactionStatus getTransaction(TransactionDefinition definition) {
            return new SimpleTransactionStatus();
        }

        @Override
        public void commit(TransactionStatus status) {
        }

        @Override
        public void rollback(TransactionStatus status) {
        }
    }
}
