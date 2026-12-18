package br.com.gabriellucas.tcc.rag.query.service;
import java.time.Instant;
import br.com.gabriellucas.tcc.rag.query.entity.QueryStatus;
import br.com.gabriellucas.tcc.rag.query.repository.RagQueryRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
@Component
public class QueryRecovery {
 private final RagQueryRepository queries; public QueryRecovery(RagQueryRepository queries){this.queries=queries;}
 @EventListener(ApplicationReadyEvent.class) public void failAbandoned(){queries.findByStatus(QueryStatus.RUNNING).forEach(q->{q.fail("Consulta interrompida durante a execução",Instant.now());queries.save(q);});}
}
