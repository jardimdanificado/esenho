package org.json;

/** Test-runtime compatibility exception; Android supplies org.json in production. */
public class JSONException extends RuntimeException {
    public JSONException(String message) { super(message); }
    public JSONException(String message, Throwable cause) { super(message, cause); }
}
