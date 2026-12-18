package br.com.gabriellucas.tcc.rag.shared.error;

import org.springframework.http.HttpStatus;

/** Arquivo ou conteúdo grande demais → 413. */
public class PayloadTooLargeException extends ApiException {

    public PayloadTooLargeException(String message) {
        super(HttpStatus.PAYLOAD_TOO_LARGE, message);
    }
}
