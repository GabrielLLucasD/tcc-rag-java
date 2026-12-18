package br.com.gabriellucas.tcc.rag.document.dto;

import java.util.UUID;

/** Documento ingerido, no formato do contrato da API. Entidade nunca é serializada. */
public record DocumentResponse(
        UUID id,
        String corpusId,
        String filename,
        String status,
        long chunkCount,
        String errorMessage) {
}
