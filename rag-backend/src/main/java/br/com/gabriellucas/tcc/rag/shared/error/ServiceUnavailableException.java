package br.com.gabriellucas.tcc.rag.shared.error;

import org.springframework.http.HttpStatus;

/** Dependência externa indisponível ou desabilitada → 503. */
public class ServiceUnavailableException extends ApiException {

    public ServiceUnavailableException(String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, message);
    }
}
