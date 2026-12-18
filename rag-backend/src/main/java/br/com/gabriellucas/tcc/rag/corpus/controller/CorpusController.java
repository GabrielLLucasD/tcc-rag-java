package br.com.gabriellucas.tcc.rag.corpus.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.gabriellucas.tcc.rag.corpus.dto.CorpusResponse;
import br.com.gabriellucas.tcc.rag.corpus.service.CorpusService;

@RestController
@RequestMapping("/api/corpora")
public class CorpusController {
    private final CorpusService service;

    public CorpusController(CorpusService service) {
        this.service = service;
    }

    @GetMapping
    public List<CorpusResponse> list() {
        return service.list();
    }
}
