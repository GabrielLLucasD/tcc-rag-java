package br.com.gabriellucas.tcc.rag.retrieval.controller;

import br.com.gabriellucas.tcc.rag.retrieval.RetrievalStrategy;
import br.com.gabriellucas.tcc.rag.retrieval.dto.RetrievalResult;
import br.com.gabriellucas.tcc.rag.retrieval.service.RetrievalService;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import br.com.gabriellucas.tcc.rag.shared.error.ServiceUnavailableException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/retrieval")
public class RetrievalController {
    private final ObjectProvider<RetrievalService> service;
    public RetrievalController(ObjectProvider<RetrievalService> service) { this.service = service; }
    @GetMapping("/search")
    public RetrievalResult search(@RequestParam String corpusId, @RequestParam String question,
            @RequestParam RetrievalStrategy strategy) { var available=service.getIfAvailable(); if(available==null) throw new ServiceUnavailableException("Modelos de embedding não estão habilitados"); return available.search(corpusId, question, strategy); }
}
