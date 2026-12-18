package br.com.gabriellucas.tcc.rag.evaluation;

import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class EvaluationController {
    private final EvaluationService service;
    private final EvaluationStore store;
    public EvaluationController(EvaluationService service, EvaluationStore store) { this.service=service; this.store=store; }
    @PostMapping("/queries/{queryId}/evaluations")
    public Map<String,Object> evaluate(@PathVariable UUID queryId) { return service.evaluate(queryId); }
    @GetMapping("/queries/{queryId}/evaluations")
    public List<Map<String,Object>> list(@PathVariable UUID queryId) { return store.ids(queryId).stream().map(store::get).toList(); }
    @GetMapping("/evaluations/{id}")
    public Map<String,Object> get(@PathVariable UUID id) { return store.get(id); }
}
