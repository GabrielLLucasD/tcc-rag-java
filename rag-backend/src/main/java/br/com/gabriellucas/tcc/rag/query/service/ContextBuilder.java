package br.com.gabriellucas.tcc.rag.query.service;

import java.util.List;
import br.com.gabriellucas.tcc.rag.config.RagProperties;
import br.com.gabriellucas.tcc.rag.localmodel.LocalModels;
import br.com.gabriellucas.tcc.rag.retrieval.dto.RetrievedChunk;
import org.springframework.stereotype.Component;

@Component
public class ContextBuilder {
    private final LocalModels models; private final RagProperties properties;
    public ContextBuilder(LocalModels models, RagProperties properties) { this.models=models; this.properties=properties; }
    public BuiltContext build(String question, List<RetrievedChunk> chunks) {
        var sent = new java.util.ArrayList<RetrievedChunk>();
        for (var chunk : chunks) {
            var candidate = format(sent.size() + 1, chunk);
            var all = sent.stream().map(c -> format(sent.indexOf(c)+1,c)).collect(java.util.stream.Collectors.joining("\n\n"));
            var proposed = all.isBlank() ? candidate : all + "\n\n" + candidate;
            if (models.encode(proposed, LocalModels.Tokenizer.GENERATION).length > properties.generation().maxContextTokens()) break;
            sent.add(chunk);
        }
        var context = sent.stream().map(c -> format(sent.indexOf(c)+1,c)).collect(java.util.stream.Collectors.joining("\n\n"));
        return new BuiltContext(context, sent);
    }
    private String format(int label, RetrievedChunk c) { return "[C"+label+"] " + c.sourceName() + "\n" + c.text(); }
    public record BuiltContext(String text, List<RetrievedChunk> chunks) { public BuiltContext { chunks=List.copyOf(chunks); } }
}
