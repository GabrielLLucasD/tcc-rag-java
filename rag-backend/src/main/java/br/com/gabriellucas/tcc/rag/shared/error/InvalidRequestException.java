package br.com.gabriellucas.tcc.rag.shared.error;

import org.springframework.http.HttpStatus;

/** Entrada inválida que não é coberta pela validação de Bean Validation → 400. */
public class InvalidRequestException extends ApiException {

    public InvalidRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
