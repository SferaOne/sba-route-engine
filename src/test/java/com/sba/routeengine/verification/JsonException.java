package com.sba.routeengine.verification;

/** Raised when an input JSON document cannot be read or has an invalid shape. */
public class JsonException extends RuntimeException {
    public JsonException(String message, Throwable cause) {
        super(message, cause);
    }

    public JsonException(String message) {
        super(message);
    }
}