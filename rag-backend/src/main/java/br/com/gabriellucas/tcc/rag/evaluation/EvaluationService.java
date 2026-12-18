package br.com.gabriellucas.tcc.rag.evaluation;

import java.util.*;
import java.nio.charset.StandardCharsets;
import com.fasterxml.jackson.databind.ObjectMapper;
import br.com.gabriellucas.tcc.rag.query.entity.QueryStatus;
import br.com.gabriellucas.tcc.rag.query.repository.RagQueryRepository;
import br.com.gabriellucas.tcc.rag.shared.error.*;
import org.springframework.stereotype.Service;
import org.springframework.core.io.ClassPathResource;

@Service
public class EvaluationService {
    private final RagQueryRepository queries;
    private final EvaluationStore store;
    private final OllamaJudgeClient client;
    private final EvaluationProperties p;
    private final ObjectMapper json = new ObjectMapper();
    private final String system;
    public EvaluationService(RagQueryRepository queries, EvaluationStore store, OllamaJudgeClient client, EvaluationProperties p) throws java.io.IOException {
        this.queries=queries; this.store=store; this.client=client; this.p=p;
        system=new ClassPathResource("evaluation-system-prompt.txt").getContentAsString(StandardCharsets.UTF_8);
    }
    public synchronized Map<String,Object> evaluate(UUID queryId) {
        if (!p.enabled()) throw new ServiceUnavailableException("Habilite RAG_EVALUATION_ENABLED para avaliar");
        var q=queries.findById(queryId).orElseThrow(() -> new ResourceNotFoundException("Consulta não encontrada: " + queryId));
        if (q.getStatus()!=QueryStatus.SUCCEEDED) throw new InvalidRequestException("Somente consultas SUCCEEDED podem ser avaliadas");
        String context=FaithfulnessProtocol.context(q.getSnapshot());
        var input=new LinkedHashMap<String,Object>();
        input.put("question",q.getQuestion()); input.put("answer",q.getAnswer()); input.put("context",context);
        var snapshot=new LinkedHashMap<String,Object>();
        snapshot.put("protocol",FaithfulnessProtocol.VERSION); snapshot.put("input",input);
        snapshot.put("inputSha256",FaithfulnessProtocol.sha256(encode(input)));
        snapshot.put("systemPrompt",system); snapshot.put("humanValidated",false);
        snapshot.put("requestedModel",p.model()); snapshot.put("baseUrl",p.baseUrl().toString());
        UUID id=UUID.randomUUID(); store.start(id,queryId,snapshot);
        long start=System.nanoTime();
        try {
            if (q.isAbstained() || q.getAnswer()==null || q.getAnswer().isBlank()) {
                snapshot.put("notScorableReason","ABSTENTION_OR_EMPTY_ANSWER");
                store.finish(id,"NOT_SCORABLE",null,null,snapshot); return store.get(id);
            }
            if (context.isBlank()) throw new IllegalStateException("Contexto enviado ausente; não é possível avaliar fidelidade");
            String tagsRaw=client.get("/api/tags");
            var tags=json.readTree(tagsRaw).path("models");
            com.fasterxml.jackson.databind.JsonNode metadata=null;
            String requested=p.model().contains(":") ? p.model() : p.model()+":latest";
            for (var tag:tags) if (requested.equals(tag.path("name").asText()) || requested.equals(tag.path("model").asText())) metadata=tag;
            if (metadata==null || metadata.path("digest").asText().isBlank()) throw new IllegalStateException("Modelo avaliador não instalado: " + p.model());
            snapshot.put("modelMetadata",json.convertValue(metadata,Map.class));
            snapshot.put("ollamaVersion",json.readTree(client.get("/api/version")).path("version").asText());
            var options=Map.of("temperature",0.0,"seed",p.seed(),"num_ctx",p.contextWindow(),"num_predict",p.maxOutputTokens());
            var messages=FaithfulnessProtocol.messages(system,encode(input));
            var request=Map.of("model",p.model(),"stream",false,"format",FaithfulnessProtocol.schema(),"messages",messages,"options",options,"keep_alive","5m");
            // Limite conservador por bytes UTF-8, incluindo schema e margem do template.
            // Prefere rejeitar a cortar silenciosamente o contexto do experimento.
            if (encode(messages).getBytes(StandardCharsets.UTF_8).length + encode(FaithfulnessProtocol.schema()).getBytes(StandardCharsets.UTF_8).length + 1024
                    > p.contextWindow()-p.maxOutputTokens()) throw new IllegalStateException("Entrada excede o orçamento conservador do avaliador; aumente context-window, sem cortar evidências");
            snapshot.put("request",request); store.snapshot(id,snapshot);
            String raw=client.chat(encode(request)); snapshot.put("rawResponse",raw); store.snapshot(id,snapshot);
            var after=json.readTree(client.get("/api/tags")).path("models");
            boolean sameRevision=false;
            for (var tag:after) if (requested.equals(tag.path("name").asText())
                    && metadata.path("digest").asText().equals(tag.path("digest").asText())) sameRevision=true;
            if (!sameRevision) throw new IllegalStateException("Revisão do avaliador mudou durante a avaliação");
            var response=json.readTree(raw);
            if (!response.path("done").asBoolean() || !"stop".equals(response.path("done_reason").asText()))
                throw new IllegalStateException("Avaliação incompleta ou truncada: " + response.path("done_reason").asText());
            snapshot.put("actualModel",response.path("model").asText());
            var scored=FaithfulnessProtocol.parse(response.path("message").path("content").asText(),context);
            snapshot.put("claims",scored.claims()); snapshot.put("supportedClaims",scored.supported());
            snapshot.put("totalClaims",scored.claims().size());
            if (scored.score()==null) snapshot.put("notScorableReason","NO_VERIFIABLE_CLAIMS");
            snapshot.put("evaluationMs",(System.nanoTime()-start)/1_000_000);
            store.finish(id,scored.score()==null?"NOT_SCORABLE":"SUCCEEDED",scored.score(),null,snapshot);
        } catch (Exception e) {
            snapshot.put("evaluationMs",(System.nanoTime()-start)/1_000_000);
            store.finish(id,"FAILED",null,e.getMessage(),snapshot);
        }
        return store.get(id);
    }
    private String encode(Object value) {
        try { return json.writeValueAsString(value); }
        catch (java.io.IOException e) { throw new IllegalStateException(e); }
    }
}
