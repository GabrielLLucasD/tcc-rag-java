package br.com.gabriellucas.tcc.rag.shared.error;

import org.springframework.http.HttpStatus;

/** Conflito com o estado atual do recurso → 409. */
public class ConflictException extends ApiException {

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
