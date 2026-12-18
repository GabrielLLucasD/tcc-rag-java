package br.com.gabriellucas.tcc.rag.document.controller;

import java.util.List;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.document.dto.ChunkResponse;
import br.com.gabriellucas.tcc.rag.document.dto.DocumentResponse;
import br.com.gabriellucas.tcc.rag.document.service.DocumentIngestionService;
import br.com.gabriellucas.tcc.rag.document.service.DocumentIngestionService.UploadResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Endpoints de documentos da tarefa 04: upload com extração síncrona, listagem por
 * corpus e leitura dos trechos. O controller só valida a entrada e devolve o resultado
 * do serviço.
 */
@RestController
@RequestMapping("/api")
public class DocumentController {

    private final DocumentIngestionService ingestion;

    public DocumentController(DocumentIngestionService ingestion) {
        this.ingestion = ingestion;
    }

    @PostMapping("/corpora/{corpusId}/documents")
    public ResponseEntity<DocumentResponse> upload(
            @PathVariable String corpusId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "sourceUrl", required = false) String sourceUrl,
            @RequestParam(value = "license", required = false) String license) {
        UploadResult result = ingestion.upload(corpusId, file, sourceUrl, license);
        return ResponseEntity.status(result.existing() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(result.document());
    }

    @GetMapping("/corpora/{corpusId}/documents")
    public List<DocumentResponse> list(@PathVariable String corpusId) {
        return ingestion.list(corpusId);
    }

    @GetMapping("/documents/{id}/chunks")
    public List<ChunkResponse> chunks(@PathVariable UUID id) {
        return ingestion.listChunks(id);
    }
}
