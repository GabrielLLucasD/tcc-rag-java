package br.com.gabriellucas.tcc.rag.document.service;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.config.RagProperties;
import org.springframework.stereotype.Component;

/**
 * Armazenamento do arquivo original enviado, fora do banco de dados.
 *
 * <p>O nome físico é sempre o UUID do documento mais a extensão detectada; o nome
 * recebido nunca vira caminho. A gravação acontece em arquivo temporário e termina em
 * movimentação atômica, de modo que uma falha no meio não deixa arquivo parcial no
 * destino.
 */
@Component
public class DocumentStorage {

    private final Path directory;

    public DocumentStorage(RagProperties properties) {
        this.directory = Path.of(Objects.requireNonNull(properties, "properties")
                .storage().directory()).resolve("documents");
    }

    /** Grava o original e devolve o caminho final persistido em {@code storage_path}. */
    public String store(byte[] content, UUID documentId, String extension) throws IOException {
        Files.createDirectories(directory);
        Path target = directory.resolve(documentId + extension);
        Path temporary = directory.resolve(documentId + extension + ".part");
        Files.write(temporary, content);
        try {
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return target.toString();
    }

    /** Remove arquivo gravado sem documento correspondente; nunca propaga falha. */
    public void deleteQuietly(String storagePath) {
        if (storagePath == null || storagePath.isBlank()) {
            return;
        }
        try {
            Files.deleteIfExists(Path.of(storagePath));
        } catch (IOException | RuntimeException exception) {
            // A limpeza não pode mascarar o erro original da ingestão.
        }
    }
}
