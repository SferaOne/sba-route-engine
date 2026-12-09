package com.sba.routeengine.search;

/** Diagnostics of a rate source: integrity, header or malformed row. */
public class RateSourceException extends RuntimeException {

    public RateSourceException(String message) {
        super(message);
    }
}
