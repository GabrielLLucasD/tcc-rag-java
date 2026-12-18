package br.com.gabriellucas.tcc.rag.query.dto;

import java.util.List;
import java.util.UUID;

/**
 * Trecho registrado no snapshot de uma consulta: candidatos e trechos enviados sempre
 * com o texto e a ordem do momento, nunca apenas IDs que podem mudar depois.
 */
public record SnapshotChunk(
        UUID chunkId,
        UUID documentId,
        String text,
        String sourceName,
        Integer pageStart,
        Integer pageEnd,
        String section,
        double score,
        int rank) {
}