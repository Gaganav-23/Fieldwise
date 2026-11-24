package com.fieldwise.farmingassistant.util;

/**
 * Module 6 — Secure server-side validation of uploaded image formats using magic bytes.
 * Does not trust client-provided file extensions or browser MIME headers.
 */
public final class ImageFormatValidator {

    public static final long MAX_IMAGE_SIZE_BYTES = 5 * 1024 * 1024; // 5 MB

    private ImageFormatValidator() {}

    /**
     * Inspects magic bytes to detect whether an image is a supported format:
     * JPEG (image/jpeg), PNG (image/png), or WebP (image/webp).
     *
     * @param bytes raw file bytes
     * @return detected canonical MIME type, or null if unsupported/invalid
     */
    public static String detectMimeType(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            return null;
        }

        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF &&
            (bytes[1] & 0xFF) == 0xD8 &&
            (bytes[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((bytes[0] & 0xFF) == 0x89 &&
            bytes[1] == 0x50 && // P
            bytes[2] == 0x4E && // N
            bytes[3] == 0x47 && // G
            bytes[4] == 0x0D &&
            bytes[5] == 0x0A &&
            bytes[6] == 0x1A &&
            bytes[7] == 0x0A) {
            return "image/png";
        }

        // WebP: RIFF [4 bytes size] WEBP
        if (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F' &&
            bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "image/webp";
        }

        return null;
    }
}
