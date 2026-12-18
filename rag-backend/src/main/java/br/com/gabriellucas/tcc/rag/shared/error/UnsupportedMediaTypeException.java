package br.com.gabriellucas.tcc.rag.shared.error;

import org.springframework.http.HttpStatus;

/** Formato não aceito → 415. */
public class UnsupportedMediaTypeException extends ApiException {

    public UnsupportedMediaTypeException(String message) {
        super(HttpStatus.UNSUPPORTED_MEDIA_TYPE, message);
    }
}
