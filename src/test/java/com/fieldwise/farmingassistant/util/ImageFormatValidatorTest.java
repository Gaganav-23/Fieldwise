package com.fieldwise.farmingassistant.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ImageFormatValidatorTest {

    @Test
    @DisplayName("Should detect valid JPEG magic bytes")
    void testDetectJpeg() {
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 74, 70, 73, 70, 0, 1};
        assertEquals("image/jpeg", ImageFormatValidator.detectMimeType(jpegBytes));
    }

    @Test
    @DisplayName("Should detect valid PNG magic bytes")
    void testDetectPng() {
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};
        assertEquals("image/png", ImageFormatValidator.detectMimeType(pngBytes));
    }

    @Test
    @DisplayName("Should detect valid WebP magic bytes")
    void testDetectWebP() {
        byte[] webpBytes = new byte[]{
                'R', 'I', 'F', 'F',
                0x20, 0x00, 0x00, 0x00, // file size
                'W', 'E', 'B', 'P',
                'V', 'P', '8', ' '
        };
        assertEquals("image/webp", ImageFormatValidator.detectMimeType(webpBytes));
    }

    @Test
    @DisplayName("Should reject unsupported formats such as GIF, PDF, plain text, or random bytes")
    void testRejectUnsupportedFormats() {
        // GIF
        byte[] gifBytes = "GIF89a123456789".getBytes();
        assertNull(ImageFormatValidator.detectMimeType(gifBytes));

        // PDF
        byte[] pdfBytes = "%PDF-1.4 1234567".getBytes();
        assertNull(ImageFormatValidator.detectMimeType(pdfBytes));

        // Text
        byte[] textBytes = "Hello World! This is plain text.".getBytes();
        assertNull(ImageFormatValidator.detectMimeType(textBytes));

        // Too short (< 12 bytes)
        byte[] shortBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
        assertNull(ImageFormatValidator.detectMimeType(shortBytes));

        // Null
        assertNull(ImageFormatValidator.detectMimeType(null));
    }
}
