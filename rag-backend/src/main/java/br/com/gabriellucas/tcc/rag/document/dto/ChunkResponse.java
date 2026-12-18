package br.com.gabriellucas.tcc.rag.document.dto;

import java.util.UUID;

import br.com.gabriellucas.tcc.rag.document.entity.DocumentChunk;

/** Trecho persistido, com a origem real (página de PDF ou seção de HTML). */
public record ChunkResponse(
        UUID id,
        int ordinal,
        String text,
        int tokenCount,
        Integer pageStart,
        Integer pageEnd,
        String section) {

    public static ChunkResponse from(DocumentChunk chunk) {
        return new ChunkResponse(chunk.getId(), chunk.getOrdinal(), chunk.getText(),
                chunk.getTokenCount(), chunk.getPageStart(), chunk.getPageEnd(), chunk.getSection());
    }
}
