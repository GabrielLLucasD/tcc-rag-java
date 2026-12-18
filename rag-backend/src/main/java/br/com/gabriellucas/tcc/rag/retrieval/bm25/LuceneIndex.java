package br.com.gabriellucas.tcc.rag.retrieval.bm25;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.config.RagProperties;
import br.com.gabriellucas.tcc.rag.document.entity.DocumentChunk;
import br.com.gabriellucas.tcc.rag.retrieval.dto.RetrievedChunk;
import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.pt.PortugueseAnalyzer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.search.similarities.BM25Similarity;
import org.springframework.stereotype.Component;

/** Dono do índice Lucene persistido por corpus. Operações são serializadas por instância. */
@Component
public class LuceneIndex {
    private static final String CHUNK_ID = "chunkId";
    private static final String DOCUMENT_ID = "documentId";
    private static final String TEXT = "text";
    private static final String SOURCE = "source";
    private static final String PAGE_START = "pageStart";
    private static final String PAGE_END = "pageEnd";
    private static final String SECTION = "section";
    private static final String READY = "ready";

    private final Path root;
    private final Analyzer analyzer = new PortugueseAnalyzer();

    public LuceneIndex(RagProperties properties) {
        this.root = Path.of(properties.storage().directory()).resolve("lucene");
    }

    public synchronized void index(String corpusId, List<DocumentChunk> chunks) {
        try (var directory = FSDirectory.open(directory(corpusId));
             var writer = new IndexWriter(directory, config())) {
            for (DocumentChunk chunk : chunks) {
                writer.deleteDocuments(new Term(CHUNK_ID, chunk.getId().toString()));
                writer.addDocument(luceneDocument(chunk, false));
            }
            writer.commit();
        } catch (IOException error) {
            throw new IllegalStateException("Não foi possível atualizar o índice BM25", error);
        }
    }

    /** Publica os chunks do documento substituindo os mesmos IDs por versões elegíveis. */
    public synchronized void publish(String corpusId, UUID documentId, List<DocumentChunk> chunks) {
        try (var directory = FSDirectory.open(directory(corpusId));
             var writer = new IndexWriter(directory, config())) {
            writer.deleteDocuments(new Term(DOCUMENT_ID, documentId.toString()));
            for (DocumentChunk chunk : chunks) writer.addDocument(luceneDocument(chunk, true));
            writer.commit();
        } catch (IOException error) {
            throw new IllegalStateException("Não foi possível publicar o índice BM25", error);
        }
    }

    public synchronized List<RetrievedChunk> search(String corpusId, String question, int limit) {
        Path path = directory(corpusId);
        if (!Files.exists(path)) throw new IllegalStateException("Índice BM25 ausente; execute a reconstrução");
        try (var directory = FSDirectory.open(path); var reader = DirectoryReader.open(directory)) {
            BooleanQuery.Builder query = new BooleanQuery.Builder();
            for (String term : terms(question)) {
                query.add(new TermQuery(new Term(TEXT, term)), BooleanClause.Occur.SHOULD);
            }
            if (query.build().clauses().isEmpty()) return List.of();
            query.add(new TermQuery(new Term(READY, "true")), BooleanClause.Occur.FILTER);
            var hits = new IndexSearcher(reader);
            ScoreDoc[] scoreDocs = hits.search(query.build(), Math.min(limit, 20)).scoreDocs;
            return java.util.Arrays.stream(scoreDocs).map(hit -> read(hits, hit)).sorted(
                    Comparator.comparingDouble(RetrievedChunk::score).reversed()
                            .thenComparing(result -> result.chunkId().toString()))
                    .map(result -> new RetrievedChunk(result.chunkId(), result.documentId(), result.text(),
                            result.sourceName(), result.pageStart(), result.pageEnd(), result.section(),
                            result.score(), 0)).toList();
        } catch (IOException error) {
            throw new IllegalStateException("Índice BM25 ausente ou corrompido; execute a reconstrução", error);
        }
    }

    private RetrievedChunk read(IndexSearcher searcher, ScoreDoc hit) {
        try {
            Document doc = searcher.storedFields().document(hit.doc);
            return new RetrievedChunk(UUID.fromString(doc.get(CHUNK_ID)), UUID.fromString(doc.get(DOCUMENT_ID)),
                    doc.get(TEXT), doc.get(SOURCE), integer(doc.get(PAGE_START)), integer(doc.get(PAGE_END)),
                    doc.get(SECTION), hit.score, 0);
        } catch (IOException error) { throw new IllegalStateException("Falha lendo índice BM25", error); }
    }

    private Document luceneDocument(DocumentChunk chunk, boolean ready) {
        Document doc = new Document();
        doc.add(new StringField(CHUNK_ID, chunk.getId().toString(), Field.Store.YES));
        doc.add(new StringField(DOCUMENT_ID, chunk.getDocument().getId().toString(), Field.Store.YES));
        doc.add(new TextField(TEXT, chunk.getText(), Field.Store.YES));
        doc.add(new StringField(SOURCE, chunk.getDocument().getFilename(), Field.Store.YES));
        doc.add(new StringField(READY, Boolean.toString(ready), Field.Store.NO));
        if (chunk.getPageStart() != null) doc.add(new StringField(PAGE_START, chunk.getPageStart().toString(), Field.Store.YES));
        if (chunk.getPageEnd() != null) doc.add(new StringField(PAGE_END, chunk.getPageEnd().toString(), Field.Store.YES));
        if (chunk.getSection() != null) doc.add(new StringField(SECTION, chunk.getSection(), Field.Store.YES));
        return doc;
    }

    private IndexWriterConfig config() { return new IndexWriterConfig(analyzer).setSimilarity(new BM25Similarity(1.2f, 0.75f)); }
    private Path directory(String corpusId) { return root.resolve(corpusId); }
    private static Integer integer(String value) { return value == null ? null : Integer.valueOf(value); }

    private List<String> terms(String question) {
        try (TokenStream stream = analyzer.tokenStream(TEXT, question)) {
            CharTermAttribute attr = stream.addAttribute(CharTermAttribute.class);
            stream.reset(); var result = new java.util.ArrayList<String>();
            while (stream.incrementToken()) result.add(attr.toString());
            stream.end(); return result;
        } catch (IOException error) { throw new IllegalStateException("Falha analisando pergunta", error); }
    }

}
