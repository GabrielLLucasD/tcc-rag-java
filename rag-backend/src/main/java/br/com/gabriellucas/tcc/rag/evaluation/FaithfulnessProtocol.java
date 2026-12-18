package br.com.gabriellucas.tcc.rag.evaluation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import com.fasterxml.jackson.databind.ObjectMapper;
import br.com.gabriellucas.tcc.rag.query.dto.QuerySnapshot;

/** A nota é calculada em Java; o modelo entrega somente afirmações e julgamentos. */
public final class FaithfulnessProtocol {
    public static final String VERSION = "faithfulness-v1";
    private FaithfulnessProtocol() { }
    public enum Verdict { SUPPORTED, CONTRADICTED, UNSUPPORTED }
    public record Claim(String statement, Verdict verdict, String evidence, String reason) { }
    public record Judgment(List<Claim> claims) { }
    public record Scored(List<Claim> claims, int supported, Double score) { }

    /** Gemma representa system como user; uma única mensagem evita turnos user consecutivos. */
    public static List<Map<String,String>> messages(String instructions, String inputJson) {
        return List.of(Map.of("role","user","content",instructions
                + "\n\nDADOS PARA AVALIAR (JSON):\n" + inputJson
                + "\n\nAvalie todas as afirmações do campo answer com base apenas no campo context. Retorne o JSON de julgamento."));
    }

    public static String context(QuerySnapshot snapshot) {
        var out = new java.util.ArrayList<String>();
        for (var chunk : snapshot.sentChunks())
            out.add("[C" + (out.size() + 1) + "] " + chunk.sourceName() + "\n" + chunk.text());
        return String.join("\n\n", out);
    }

    public static Scored parse(String json, String context) {
        try {
            Judgment judgment = new ObjectMapper().readValue(json, Judgment.class);
            if (judgment.claims() == null) throw new IllegalArgumentException("claims ausente");
            var seen = new java.util.HashSet<String>();
            int supported = 0;
            for (var c : judgment.claims()) {
                if (c == null || c.statement() == null || c.statement().isBlank() || c.verdict() == null
                        || c.reason() == null || c.reason().isBlank() || c.evidence() == null)
                    throw new IllegalArgumentException("Afirmação incompleta");
                if (!seen.add(normalize(c.statement()))) throw new IllegalArgumentException("Afirmação duplicada");
                if (c.verdict() != Verdict.UNSUPPORTED && (c.evidence().isBlank()
                        || !normalize(context).contains(normalize(c.evidence()))))
                    throw new IllegalArgumentException("Evidência não encontrada no contexto");
                if (c.verdict() == Verdict.SUPPORTED) supported++;
            }
            return new Scored(List.copyOf(judgment.claims()), supported,
                    judgment.claims().isEmpty() ? null : (double) supported / judgment.claims().size());
        } catch (java.io.IOException e) { throw new IllegalArgumentException("JSON de avaliação inválido", e); }
    }

    public static Map<String, Object> schema() {
        return Map.of("type", "object", "additionalProperties", false, "required", List.of("claims"),
                "properties", Map.of("claims", Map.of("type", "array", "items", Map.of(
                        "type", "object", "additionalProperties", false,
                        "required", List.of("statement", "verdict", "evidence", "reason"),
                        "properties", Map.of("statement", Map.of("type", "string"),
                                "verdict", Map.of("type", "string", "enum", List.of("SUPPORTED", "CONTRADICTED", "UNSUPPORTED")),
                                "evidence", Map.of("type", "string"), "reason", Map.of("type", "string"))))));
    }
    public static String sha256(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static String normalize(String s) { return s.replaceAll("\\s+", " ").trim(); }
}
