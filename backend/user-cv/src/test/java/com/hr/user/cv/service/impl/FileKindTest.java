package com.hr.user.cv.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.hr.user.cv.service.impl.AttachmentServiceImpl.FileKind;

class FileKindTest {

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    @Test
    void nhanDungFileHopLe() {
        assertEquals(FileKind.PDF, FileKind.detect("cv.PDF", bytes("%PDF-1.7\n")));
        assertEquals(FileKind.DOCX, FileKind.detect("cv.docx", new byte[] {'P', 'K', 3, 4, 0}));
        assertEquals(FileKind.PNG, FileKind.detect("a.png",
                new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}));
        assertEquals(FileKind.JPEG, FileKind.detect("a.jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0}));
        assertEquals(FileKind.WEBP, FileKind.detect("a.webp", bytes("RIFF\0\0\0\0WEBPVP8 ")));
    }

    @Test
    void tuChoiHtmlVaFileDoiDuoi() {
        assertNull(FileKind.detect("evil.html", bytes("<html><script>")));
        // Đổi đuôi .pdf nhưng nội dung là HTML
        assertNull(FileKind.detect("evil.pdf", bytes("<html><script>")));
        // Nội dung PDF nhưng đuôi .html
        assertNull(FileKind.detect("evil.html", bytes("%PDF-1.7")));
        assertNull(FileKind.detect("x.pdf", new byte[0]));
    }
}
