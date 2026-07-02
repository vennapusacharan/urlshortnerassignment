package com.urlshortener.backend.exception;
public class QrGenerationException extends RuntimeException {
    public QrGenerationException(String message, Throwable cause) { super(message, cause); }
}
