package com.fieldwise.farmingassistant.service;

import org.springframework.http.HttpStatus;

/**
 * Typed exception for Google Gemini API, configuration, quota, and connectivity failures.
 */
public class GeminiApiException extends RuntimeException {

    private final HttpStatus status;

    public GeminiApiException(String message) {
        this(message, HttpStatus.SERVICE_UNAVAILABLE, null);
    }

    public GeminiApiException(String message, HttpStatus status) {
        this(message, status, null);
    }

    public GeminiApiException(String message, Throwable cause) {
        this(message, HttpStatus.SERVICE_UNAVAILABLE, cause);
    }

    public GeminiApiException(String message, HttpStatus status, Throwable cause) {
        super(message, cause);
        this.status = status != null ? status : HttpStatus.SERVICE_UNAVAILABLE;
    }

    public HttpStatus getStatus() {
        return status;
    }

    /**
     * Validates that a Gemini API key has been configured when running with live Spring configuration.
     */
    public static void requireApiKeyConfigured(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new GeminiApiException(
                    "Gemini API key is missing. Set the GEMINI_API_KEY environment variable and restart the application.",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
    }

    /**
     * Translates an upstream Spring AI / Google GenAI exception into an actionable GeminiApiException
     * without duplicating classification logic across services.
     */
    public static GeminiApiException fromException(String operation, Throwable throwable) {
        if (throwable instanceof GeminiApiException existing) {
            return existing;
        }

        String combinedMessages = collectMessages(throwable);
        String lower = combinedMessages.toLowerCase();

        if (lower.contains("api key")
                || lower.contains("api_key")
                || lower.contains("api-key")
                || lower.contains("unauthenticated")
                || lower.contains("permission_denied")
                || lower.contains(" 401")
                || lower.contains(" 403")
                || lower.contains("invalid_argument: api key")) {
            return new GeminiApiException(
                    "Gemini API key is missing or invalid. Please check your GEMINI_API_KEY configuration.",
                    HttpStatus.SERVICE_UNAVAILABLE,
                    throwable
            );
        }

        if (lower.contains("429")
                || lower.contains("resource_exhausted")
                || lower.contains("quota")
                || lower.contains("rate limit")
                || lower.contains("too many requests")) {
            return new GeminiApiException(
                    "Gemini API rate limit or quota exceeded (429). Please wait a moment and try again.",
                    HttpStatus.TOO_MANY_REQUESTS,
                    throwable
            );
        }

        if (lower.contains("connection refused")
                || lower.contains("connect")
                || lower.contains("unknownhost")
                || lower.contains("timed out")
                || lower.contains("timeout")
                || lower.contains("network")
                || lower.contains("unable to reach")) {
            return new GeminiApiException(
                    "Unable to connect to the Gemini API. Please check your internet connection and try again.",
                    HttpStatus.SERVICE_UNAVAILABLE,
                    throwable
            );
        }

        String rootDetail = rootCauseMessage(throwable);
        return new GeminiApiException(
                operation + " failed: " + rootDetail,
                HttpStatus.SERVICE_UNAVAILABLE,
                throwable
        );
    }

    private static String collectMessages(Throwable throwable) {
        StringBuilder sb = new StringBuilder();
        Throwable current = throwable;
        int depth = 0;
        while (current != null && depth < 10) {
            sb.append(current.getClass().getSimpleName()).append(": ");
            if (current.getMessage() != null) {
                sb.append(current.getMessage());
            }
            sb.append(" | ");
            current = current.getCause();
            depth++;
        }
        return sb.toString();
    }

    private static String rootCauseMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return (current.getMessage() != null && !current.getMessage().isBlank())
                ? current.getMessage()
                : current.getClass().getSimpleName();
    }
}
