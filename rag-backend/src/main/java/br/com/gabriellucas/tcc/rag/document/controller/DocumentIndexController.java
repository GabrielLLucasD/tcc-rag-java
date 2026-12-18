package br.com.gabriellucas.tcc.rag.document.controller;

import java.util.UUID;
import br.com.gabriellucas.tcc.rag.document.service.DocumentIndexService;
import org.springframework.beans.factory.ObjectProvider;
import br.com.gabriellucas.tcc.rag.shared.error.ServiceUnavailableException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/documents")
public class DocumentIndexController {
    private final ObjectProvider<DocumentIndexService> service;
    public DocumentIndexController(ObjectProvider<DocumentIndexService> service) { this.service = service; }
    @PostMapping("/{id}/index")
    public ResponseEntity<Void> index(@PathVariable UUID id) { var available=service.getIfAvailable(); if(available==null) throw new ServiceUnavailableException("Embeddings não estão habilitados"); available.index(id); return ResponseEntity.ok().build(); }
}
