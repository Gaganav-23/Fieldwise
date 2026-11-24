package com.fieldwise.farmingassistant.rag;

/**
 * Module 5 — Exception thrown when knowledge base parsing encounters malformed or duplicate records.
 */
public class KnowledgeBaseParseException extends RuntimeException {

    public KnowledgeBaseParseException(String message) {
        super(message);
    }

    public KnowledgeBaseParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
