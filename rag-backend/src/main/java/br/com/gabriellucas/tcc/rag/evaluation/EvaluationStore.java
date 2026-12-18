package br.com.gabriellucas.tcc.rag.evaluation;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.context.event.EventListener;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import br.com.gabriellucas.tcc.rag.shared.error.ResourceNotFoundException;

@Repository
public class EvaluationStore {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json = new ObjectMapper();
    public EvaluationStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public void start(UUID id, UUID queryId, Map<String,Object> snapshot) {
        jdbc.update("INSERT INTO rag_evaluation(id,query_id,status,created_at,snapshot_json) VALUES (?,?,'RUNNING',CURRENT_TIMESTAMP,?::jsonb)",
                id, queryId, encode(snapshot));
    }
    public void snapshot(UUID id, Map<String,Object> snapshot) {
        jdbc.update("UPDATE rag_evaluation SET snapshot_json=?::jsonb WHERE id=?", encode(snapshot), id);
    }
    public void finish(UUID id, String status, Double score, String error, Map<String,Object> snapshot) {
        jdbc.update("UPDATE rag_evaluation SET status=?,score=?,error_message=?,snapshot_json=?::jsonb,finished_at=CURRENT_TIMESTAMP WHERE id=?",
                status, score, error, encode(snapshot), id);
    }
    public Map<String,Object> get(UUID id) {
        var rows = jdbc.query("SELECT * FROM rag_evaluation WHERE id=?", (rs,n) -> {
            var row = new LinkedHashMap<String,Object>();
            row.put("id", rs.getString("id")); row.put("queryId", rs.getString("query_id"));
            row.put("status", rs.getString("status")); row.put("score", rs.getObject("score"));
            row.put("createdAt", rs.getString("created_at")); row.put("finishedAt", rs.getString("finished_at"));
            row.put("error", rs.getString("error_message"));
            try { row.put("snapshot", json.readValue(rs.getString("snapshot_json"), Map.class)); }
            catch (java.io.IOException e) { throw new IllegalStateException(e); }
            return (Map<String,Object>)row;
        }, id);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Avaliação não encontrada: " + id);
        return rows.getFirst();
    }
    public List<UUID> ids(UUID queryId) {
        return jdbc.query("SELECT id FROM rag_evaluation WHERE query_id=? ORDER BY created_at,id", (rs,n) -> rs.getObject(1,UUID.class), queryId);
    }
    @EventListener(ApplicationReadyEvent.class)
    public void recoverInterrupted() {
        jdbc.update("UPDATE rag_evaluation SET status='FAILED',finished_at=CURRENT_TIMESTAMP,error_message='Processo interrompido antes de concluir a avaliação' WHERE status='RUNNING'");
    }
    private String encode(Object value) {
        try { return json.writeValueAsString(value); }
        catch (java.io.IOException e) { throw new IllegalStateException(e); }
    }
}
