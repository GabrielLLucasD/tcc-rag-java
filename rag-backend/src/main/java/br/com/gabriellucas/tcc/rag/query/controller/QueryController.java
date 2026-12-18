package br.com.gabriellucas.tcc.rag.query.controller;
import java.util.UUID;
import br.com.gabriellucas.tcc.rag.query.dto.*;
import br.com.gabriellucas.tcc.rag.query.service.QueryService;
import org.springframework.beans.factory.ObjectProvider;
import br.com.gabriellucas.tcc.rag.shared.error.ServiceUnavailableException;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api")
public class QueryController {
 private final ObjectProvider<QueryService> service; public QueryController(ObjectProvider<QueryService> service){this.service=service;}
 @PostMapping("/corpora/{corpusId}/queries") public QueryResponse ask(@PathVariable String corpusId,@RequestBody QueryRequest request){var available=service.getIfAvailable(); if(available==null) throw new ServiceUnavailableException("Geração e embeddings não estão habilitados"); return available.ask(corpusId,request.question(),request.strategy());}
 @GetMapping("/queries/{id}") public QueryResponse get(@PathVariable UUID id){var available=service.getIfAvailable(); if(available==null) throw new ServiceUnavailableException("Geração e embeddings não estão habilitados"); return available.get(id);}
}
