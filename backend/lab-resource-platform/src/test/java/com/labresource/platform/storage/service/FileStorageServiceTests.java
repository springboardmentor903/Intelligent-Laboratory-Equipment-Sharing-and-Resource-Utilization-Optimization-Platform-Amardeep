package com.labresource.platform.storage.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class FileStorageServiceTests {

    @TempDir
    Path tempDir;

    private FileStorageService storageService;

    @BeforeEach
    void setUp() {
        storageService = new FileStorageService(tempDir.toString(), "test-secret-key-for-hmac-signing");
    }

    @Test
    void rejectsOversizedFile() {
        byte[] tooBig = new byte[(int) FileStorageService.MAX_FILE_SIZE_BYTES + 1];
        MockMultipartFile file = new MockMultipartFile("file", "big.pdf", "application/pdf", tooBig);

        assertThrows(IllegalArgumentException.class, () -> storageService.validateFile(file));
    }

    @Test
    void rejectsSpoofedMagicBytes() {
        MockMultipartFile fakePdf = new MockMultipartFile("file", "fake.pdf", "application/pdf", "NOT_A_PDF".getBytes());

        assertThrows(IllegalArgumentException.class, () -> storageService.validateFile(fakePdf));
    }

    @Test
    void acceptsValidPdfAndVerifiesSignedLink() {
        byte[] pdfBytes = "%PDF-1.4\n%test".getBytes();
        MockMultipartFile validPdf = new MockMultipartFile("file", "cert.pdf", "application/pdf", pdfBytes);

        FileStorageService.ValidatedFile validated = storageService.validateFile(validPdf);
        String ref = storageService.store("calibration-certs", validated);
        assertNotNull(ref);

        long expires = Instant.now().getEpochSecond() + 300;
        String signedPath = storageService.generateSignedDownloadPath(42L, expires);
        String sig = signedPath.substring(signedPath.indexOf("sig=") + 4);

        assertTrue(storageService.verifySignedDownload(42L, expires, sig));
        assertFalse(storageService.verifySignedDownload(42L, Instant.now().getEpochSecond() - 10, sig));
        assertFalse(storageService.verifySignedDownload(43L, expires, sig));
    }
}
