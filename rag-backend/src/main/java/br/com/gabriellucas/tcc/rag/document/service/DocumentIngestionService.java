package br.com.gabriellucas.tcc.rag.document.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.corpus.service.CorpusService;
import br.com.gabriellucas.tcc.rag.document.dto.ChunkResponse;
import br.com.gabriellucas.tcc.rag.document.dto.DocumentResponse;
import br.com.gabriellucas.tcc.rag.document.entity.Document;
import br.com.gabriellucas.tcc.rag.document.entity.DocumentChunk;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentChunkRepository;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentRepository;
import br.com.gabriellucas.tcc.rag.document.service.TextChunker.ChunkDraft;
import br.com.gabriellucas.tcc.rag.document.service.TextChunker.Segment;
import br.com.gabriellucas.tcc.rag.shared.error.ApiException;
import br.com.gabriellucas.tcc.rag.shared.error.ConflictException;
import br.com.gabriellucas.tcc.rag.shared.error.InvalidRequestException;
import br.com.gabriellucas.tcc.rag.shared.error.PayloadTooLargeException;
import br.com.gabriellucas.tcc.rag.shared.error.ServiceUnavailableException;
import br.com.gabriellucas.tcc.rag.shared.error.UnsupportedMediaTypeException;
import org.apache.tika.Tika;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.mime.MediaType;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * Upload, extração e divisão em trechos (tarefa 04).
 *
 * <p>O método principal não fica transacionado: extração Tika, tokenização e gravação de
 * arquivo acontecem fora de transação. As transações são curtas e separadas — criar o
 * documento, gravar trechos com EXTRACTED e registrar FAILED. Upload repetido no mesmo
 * corpus devolve o documento existente sem refazer a ingestão, inclusive quando outra
 * requisição vence a corrida pela unique constraint (corpus_id, sha256).
 */
@Service
public class DocumentIngestionService {

    /** Limite do arquivo enviado; espelha spring.servlet.multipart.max-file-size. */
    public static final long MAX_UPLOAD_BYTES = 30L * 1024 * 1024;

    private static final MediaType PDF = MediaType.application("pdf");
    private static final MediaType HTML = MediaType.text("html");
    private static final MediaType XHTML = MediaType.application("xhtml+xml");
    private static final int FILENAME_LIMIT = 255;
    private static final int SOURCE_URL_LIMIT = 2048;
    private static final int LICENSE_LIMIT = 255;

    /** Documento devolvido e se ele já existia antes desta requisição. */
    public record UploadResult(DocumentResponse document, boolean existing) {
    }

    private final CorpusService corpora;
    private final DocumentRepository documents;
    private final DocumentChunkRepository chunks;
    private final DocumentStateService states;
    private final DocumentTextExtractor extractor;
    private final TextChunker chunker;
    private final DocumentStorage storage;
    private final TransactionTemplate transactions;

    public DocumentIngestionService(CorpusService corpora, DocumentRepository documents,
            DocumentChunkRepository chunks, DocumentStateService states,
            DocumentTextExtractor extractor, TextChunker chunker, DocumentStorage storage,
            PlatformTransactionManager transactionManager) {
        this.corpora = Objects.requireNonNull(corpora, "corpora");
        this.documents = Objects.requireNonNull(documents, "documents");
        this.chunks = Objects.requireNonNull(chunks, "chunks");
        this.states = Objects.requireNonNull(states, "states");
        this.extractor = Objects.requireNonNull(extractor, "extractor");
        this.chunker = Objects.requireNonNull(chunker, "chunker");
        this.storage = Objects.requireNonNull(storage, "storage");
        this.transactions = new TransactionTemplate(
                Objects.requireNonNull(transactionManager, "transactionManager"));
    }

    /** Upload síncrono: extrai, divide em trechos e persiste tudo na própria chamada. */
    public UploadResult upload(String corpusId, MultipartFile file, String sourceUrl, String license) {
        corpora.getRequired(corpusId);
        validateMetadata(sourceUrl, license);
        // Valida o arquivo (nulo/vazio/tamanho) antes de tocar no nome do arquivo
        byte[] content = readContent(file);
        String filename = filename(file);
        MediaType mediaType = detect(content, filename);
        String sha256 = sha256(content);

        Optional<Document> duplicate = documents.findByCorpusIdAndSha256(corpusId, sha256);
        if (duplicate.isPresent()) {
            return existing(corpusId, duplicate.orElseThrow());
        }

        UUID id = UUID.randomUUID();
        String storagePath = store(content, id, extension(mediaType));
        Document document;
        try {
            document = create(corpusId, id, filename, mediaType, sourceUrl, license, sha256, storagePath);
        } catch (DataIntegrityViolationException race) {
            // Outra requisição gravou o mesmo conteúdo; não refaz a ingestão.
            storage.deleteQuietly(storagePath);
            Document winner = documents.findByCorpusIdAndSha256(corpusId, sha256)
                    .orElseThrow(() -> new ConflictException(
                            "Arquivo duplicado em andamento não localizado: " + sha256));
            return existing(corpusId, winner);
        }
        return ingest(corpusId, document, content, mediaType, filename);
    }

    /** Documentos do corpus, mais a contagem de trechos de cada um. */
    @Transactional(readOnly = true)
    public List<DocumentResponse> list(String corpusId) {
        corpora.getRequired(corpusId);
        return documents.findByCorpusIdOrderByCreatedAtAscIdAsc(corpusId).stream()
                .map(document -> response(corpusId, document, chunks.countByDocumentId(document.getId())))
                .toList();
    }

    /** Trechos de um documento em ordem de gravação, com página/seção reais. */
    @Transactional(readOnly = true)
    public List<ChunkResponse> listChunks(UUID documentId) {
        states.getRequired(documentId);
        return chunks.findByDocumentIdOrderByOrdinalAsc(documentId).stream()
                .map(ChunkResponse::from)
                .toList();
    }

    private UploadResult ingest(String corpusId, Document document, byte[] content,
            MediaType mediaType, String filename) {
        UUID id = document.getId();
        try {
            List<Segment> segments = extractor.extract(content, mediaType, filename);
            List<ChunkDraft> drafts = chunker.chunk(segments);
            if (drafts.isEmpty()) {
                throw new IllegalStateException("Extração vazia: nenhum texto útil extraído de " + filename);
            }
            saveChunks(id, drafts);
        } catch (ApiException dependencyFailure) {
            // 503/400 da dependência: o documento fica FAILED para auditoria e o erro é
            // devolvido ao cliente, sem transformar falha de ambiente em sucesso.
            fail(id, dependencyFailure.getMessage());
            throw dependencyFailure;
        } catch (Exception extractionFailure) {
            fail(id, "Falha na extração ou divisão em trechos: " + safeMessage(extractionFailure));
        }
        Document extracted = documents.findById(id).orElseThrow();
        return new UploadResult(response(corpusId, extracted, chunks.countByDocumentId(id)), false);
    }

    /** Transação curta: trechos e EXTRACTED juntos, nunca durante a extração. */
    private void saveChunks(UUID documentId, List<ChunkDraft> drafts) {
        transactions.executeWithoutResult(status -> {
            Document document = documents.findById(documentId).orElseThrow();
            List<DocumentChunk> entities = new ArrayList<>(drafts.size());
            for (int ordinal = 0; ordinal < drafts.size(); ordinal++) {
                ChunkDraft draft = drafts.get(ordinal);
                entities.add(new DocumentChunk(UUID.randomUUID(), document, ordinal, draft.text(),
                        sha256(draft.text().getBytes(StandardCharsets.UTF_8)), draft.tokenCount(),
                        draft.pageStart(), draft.pageEnd(), draft.section()));
            }
            chunks.saveAll(entities);
            states.markExtracted(documentId);
        });
    }

    private Document create(String corpusId, UUID id, String filename, MediaType mediaType,
            String sourceUrl, String license, String sha256, String storagePath) {
        return transactions.execute(status -> documents.save(new Document(id,
                corpora.getRequired(corpusId), filename, mediaType.toString(), sourceUrl, license,
                sha256, storagePath, Instant.now())));
    }

    private String store(byte[] content, UUID id, String extension) {
        try {
            return storage.store(content, id, extension);
        } catch (IOException | UncheckedIOException error) {
            throw new ServiceUnavailableException("Armazenamento local indisponível: " + safeMessage(error));
        }
    }

    private void fail(UUID id, String message) {
        try {
            states.markFailed(id, message == null || message.isBlank() ? "Falha na ingestão" : message);
        } catch (RuntimeException persistenceFailure) {
            // O erro da persistência não substitui o erro original da ingestão.
        }
    }

    private UploadResult existing(String corpusId, Document document) {
        return new UploadResult(response(corpusId, document, chunks.countByDocumentId(document.getId())),
                true);
    }

    /**
     * Monta a resposta sem tocar em {@code document.getCorpus()}: o relacionamento é
     * LAZY e a chamada ocorre fora de transação. O corpus já é conhecido pela rota ou
     * pela consulta que trouxe o documento.
     */
    private DocumentResponse response(String corpusId, Document document, long chunkCount) {
        return new DocumentResponse(document.getId(), corpusId, document.getFilename(),
                document.getStatus().name(), chunkCount, document.getErrorMessage());
    }

    private void validateMetadata(String sourceUrl, String license) {
        if (sourceUrl != null && sourceUrl.length() > SOURCE_URL_LIMIT) {
            throw new InvalidRequestException("sourceUrl excede " + SOURCE_URL_LIMIT + " caracteres");
        }
        if (license != null && license.length() > LICENSE_LIMIT) {
            throw new InvalidRequestException("license excede " + LICENSE_LIMIT + " caracteres");
        }
    }

    private byte[] readContent(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidRequestException("Informe o arquivo no campo file");
        }
        if (file.getSize() > MAX_UPLOAD_BYTES) {
            throw new PayloadTooLargeException("Arquivo excede o limite de "
                    + (MAX_UPLOAD_BYTES / (1024 * 1024)) + " MB");
        }
        try {
            byte[] content = file.getBytes();
            if (content.length > MAX_UPLOAD_BYTES) {
                throw new PayloadTooLargeException("Arquivo excede o limite de "
                        + (MAX_UPLOAD_BYTES / (1024 * 1024)) + " MB");
            }
            return content;
        } catch (IOException error) {
            throw new InvalidRequestException("Não foi possível ler o arquivo enviado");
        }
    }

    /** Formato decidido pela detecção Tika do conteúdo, nunca pela extensão declarada. */
    private MediaType detect(byte[] content, String filename) {
        Metadata metadata = new Metadata();
        if (filename != null && !filename.isBlank()) {
            metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, filename);
        }
        try {
            MediaType parsed = MediaType.parse(
                    new Tika().detect(new ByteArrayInputStream(content), metadata));
            MediaType detected = parsed == null ? null : parsed.getBaseType();
            if (detected != null
                    && (PDF.equals(detected) || HTML.equals(detected) || XHTML.equals(detected))) {
                return detected;
            }
            throw new UnsupportedMediaTypeException(
                    "Formato não aceito: " + detected + ". Envie um documento PDF ou HTML");
        } catch (IOException error) {
            throw new InvalidRequestException("Não foi possível identificar o formato do arquivo");
        }
    }

    private static String extension(MediaType mediaType) {
        if (PDF.equals(mediaType)) {
            return ".pdf";
        }
        return XHTML.equals(mediaType) ? ".xhtml" : ".html";
    }

    /** Nome recebido usado apenas como metadado; nunca como caminho de arquivo. */
    private static String filename(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null || name.isBlank()) {
            return "upload";
        }
        String base = name.replace('\\', '/');
        int slash = base.lastIndexOf('/');
        base = slash >= 0 ? base.substring(slash + 1) : base;
        if (base.isBlank()) {
            return "upload";
        }
        return base.length() <= FILENAME_LIMIT ? base : base.substring(0, FILENAME_LIMIT);
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 indisponível na JVM", error);
        }
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        if (message == null || message.isBlank()) {
            return error.getClass().getSimpleName();
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }
}
