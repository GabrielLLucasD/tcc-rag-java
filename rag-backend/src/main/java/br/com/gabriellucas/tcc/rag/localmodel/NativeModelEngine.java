package br.com.gabriellucas.tcc.rag.localmodel;

import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer;
import ai.onnxruntime.OrtSession;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.scoring.onnx.OnnxScoringModel;
import br.com.gabriellucas.tcc.rag.shared.error.InvalidRequestException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.BitSet;
import java.util.EnumMap;
import com.fasterxml.jackson.databind.ObjectMapper;

final class NativeModelEngine implements ModelEngine {
    private final Path directory;
    private final int threads;
    private final Properties manifest = new Properties();
    private HuggingFaceTokenizer embedding;
    private HuggingFaceTokenizer generation;
    private HuggingFaceTokenizer pairTokenizer;
    private OnnxScoringModel scorer;
    private final Map<LocalModels.Tokenizer, BitSet> vocabularies = new EnumMap<>(LocalModels.Tokenizer.class);

    NativeModelEngine(Path directory, int threads) {
        this.directory = directory;
        this.threads = threads;
        try (var input = Files.newInputStream(directory.resolve("models.properties"))) {
            manifest.load(input);
            for (String role : List.of("embedding", "generation", "reranker")) {
                if (manifest.getProperty(role + ".revision", "").isBlank()) throw new IOException("Revisão ausente: " + role);
            }
        } catch (IOException error) {
            throw new IllegalStateException("Execute scripts/prepare-local-models.ps1", error);
        }
    }

    private HuggingFaceTokenizer tokenizer(LocalModels.Tokenizer kind) {
        if (kind == LocalModels.Tokenizer.EMBEDDING) {
            if (embedding == null) embedding = loadTokenizer("embedding", false);
            return embedding;
        }
        if (generation == null) generation = loadTokenizer("generation", false);
        return generation;
    }

    private HuggingFaceTokenizer loadTokenizer(String role, boolean special) {
        try {
            return HuggingFaceTokenizer.newInstance(checkedFile(role + "/tokenizer.json"),
                    Map.of("addSpecialTokens", Boolean.toString(special), "padding", "false", "truncation", "false"));
        } catch (IOException error) {
            throw new IllegalStateException("Tokenizador local inválido: " + role, error);
        }
    }

    @Override public long[] encode(String text, LocalModels.Tokenizer kind) {
        return tokenizer(kind).encode(text, false, false).getIds();
    }

    @Override public String decode(long[] tokens, LocalModels.Tokenizer kind) {
        BitSet vocabulary = vocabularies.computeIfAbsent(kind, this::loadVocabulary);
        for (long token : tokens) {
            if (token < 0 || token > Integer.MAX_VALUE || !vocabulary.get((int) token)) {
                throw new InvalidRequestException("Token fora do vocabulário");
            }
        }
        return tokenizer(kind).decode(tokens, false);
    }

    private BitSet loadVocabulary(LocalModels.Tokenizer kind) {
        String role = kind == LocalModels.Tokenizer.EMBEDDING ? "embedding" : "generation";
        try {
            var root = new ObjectMapper().readTree(checkedFile(role + "/tokenizer.json").toFile());
            var vocab = root.path("model").path("vocab");
            var valid = new BitSet();
            if (vocab.isArray()) valid.set(0, vocab.size());
            else if (vocab.isObject()) vocab.elements().forEachRemaining(id -> valid.set(id.asInt()));
            else throw new IllegalStateException("Vocabulário não reconhecido");
            root.path("added_tokens").forEach(token -> valid.set(token.path("id").asInt()));
            return valid;
        } catch (IOException error) {
            throw new IllegalStateException("Falha ao ler vocabulário", error);
        }
    }

    @Override public int pairLength(String question, String text) {
        if (pairTokenizer == null) pairTokenizer = loadTokenizer("reranker", true);
        return pairTokenizer.encode(question, text, true, false).getIds().length;
    }

    @Override public List<Double> score(String question, List<String> texts) {
        if (scorer == null) {
            try {
                Path model = checkedFile("reranker/onnx/model.onnx");
                checkedFile("reranker/onnx/model.onnx_data");
                var options = new OrtSession.SessionOptions();
                options.setIntraOpNumThreads(threads);
                options.setInterOpNumThreads(1);
                // LangChain4j subtrai 2 deste argumento ao configurar o limite do tokenizer.
                // O serviço já rejeitou pares >1024, portanto o score não deve truncar entradas.
                scorer = new OnnxScoringModel(model.toString(), options,
                        checkedFile("reranker/tokenizer.json").toString(), 1026, false);
            } catch (Exception error) {
                throw new IllegalStateException("Falha ao carregar reranker ONNX", error);
            }
        }
        return scorer.scoreAll(texts.stream().map(TextSegment::from).toList(), question).content();
    }

    private Path checkedFile(String relative) {
        Path path = directory.resolve(relative);
        String expected = manifest.getProperty(relative + ".sha256");
        if (expected == null) throw new IllegalStateException("Hash ausente: " + relative);
        try (var input = Files.newInputStream(path)) {
            var digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[1024 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) digest.update(buffer, 0, read);
            if (!HexFormat.of().formatHex(digest.digest()).equals(expected)) throw new IllegalStateException("Hash divergente: " + relative);
            return path;
        } catch (IOException | java.security.NoSuchAlgorithmException error) {
            throw new IllegalStateException("Arquivo indisponível: " + relative, error);
        }
    }

    @Override public String revision() { return manifest.getProperty("reranker.revision"); }

    @Override public void close() {
        try { if (scorer != null) scorer.close(); }
        finally {
            if (embedding != null) embedding.close();
            if (generation != null) generation.close();
            if (pairTokenizer != null) pairTokenizer.close();
        }
    }
}
