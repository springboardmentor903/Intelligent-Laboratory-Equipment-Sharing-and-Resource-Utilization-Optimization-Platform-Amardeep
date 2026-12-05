package com.labresource.platform.storage.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorageService {

    public static final long MAX_FILE_SIZE_BYTES = 10L * 1024L * 1024L; // 10 MB
    public static final long SIGNED_URL_TTL_SECONDS = 600L; // 10 minutes
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/pdf",
            "image/png",
            "image/jpeg"
    );

    private final Path rootDir;
    private final byte[] signingSecretBytes;

    public FileStorageService(
            @Value("${app.storage.local-dir:storage-uploads}") String localDir,
            @Value("${jwt.secret:TPZr8jSEc6CCwxwT0kh3Z8tcm1OL5dm9yKIJibwNQ5U=}") String signingSecret) {
        this.rootDir = Paths.get(localDir).toAbsolutePath().normalize();
        this.signingSecretBytes = signingSecret.getBytes(StandardCharsets.UTF_8);
    }

    public ValidatedFile validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File is required and cannot be empty.");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new IllegalArgumentException("File exceeds maximum allowed size of 10 MB.");
        }

        String contentType = file.getContentType() != null
                ? file.getContentType().trim().toLowerCase(Locale.ROOT)
                : "";
        if ("image/jpg".equals(contentType)) {
            contentType = "image/jpeg";
        }
        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new IllegalArgumentException("Unsupported file type. Only PDF, PNG, and JPEG are allowed.");
        }

        String originalFilename = file.getOriginalFilename() != null
                ? Paths.get(file.getOriginalFilename()).getFileName().toString()
                : "document";
        String lowerName = originalFilename.toLowerCase(Locale.ROOT);
        if (!hasMatchingExtension(lowerName, contentType)) {
            throw new IllegalArgumentException("File extension does not match its declared type (" + contentType + ").");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read uploaded file content.", ex);
        }

        if (!matchesMagicBytes(bytes, contentType)) {
            throw new IllegalArgumentException("File content does not match a valid " + contentType + " signature.");
        }

        return new ValidatedFile(originalFilename, contentType, bytes);
    }

    public String store(String folder, ValidatedFile validated) {
        String safeFolder = folder.replaceAll("[^a-zA-Z0-9_-]", "_");
        String ext = extensionFor(validated.contentType());
        String key = safeFolder + "/" + UUID.randomUUID() + ext;
        Path target = rootDir.resolve(key).normalize();
        if (!target.startsWith(rootDir)) {
            throw new SecurityException("Invalid storage path.");
        }
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, validated.bytes());
            return key;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store file in storage.", ex);
        }
    }

    public void deleteQuietly(String fileReference) {
        if (fileReference == null || fileReference.isBlank()) return;
        try {
            Path target = rootDir.resolve(fileReference).normalize();
            if (target.startsWith(rootDir)) {
                Files.deleteIfExists(target);
            }
        } catch (IOException ignored) {
            // Best-effort cleanup so DB rollback or replacement never masks primary failure
        }
    }

    public String generateSignedDownloadPath(Long documentId, long expiresEpochSeconds) {
        String sig = sign(documentId + ":" + expiresEpochSeconds);
        return "/api/storage/files/" + documentId + "?expires=" + expiresEpochSeconds + "&sig=" + sig;
    }

    public boolean verifySignedDownload(Long documentId, long expiresEpochSeconds, String sig) {
        if (sig == null || sig.isBlank()) return false;
        long now = Instant.now().getEpochSecond();
        if (expiresEpochSeconds < now || expiresEpochSeconds > now + SIGNED_URL_TTL_SECONDS + 30) {
            return false;
        }
        String expected = sign(documentId + ":" + expiresEpochSeconds);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                sig.getBytes(StandardCharsets.UTF_8));
    }

    public Resource loadAsResource(String fileReference) {
        try {
            Path target = rootDir.resolve(fileReference).normalize();
            if (!target.startsWith(rootDir) || !Files.exists(target)) {
                throw new IllegalArgumentException("Stored file not found.");
            }
            return new UrlResource(target.toUri());
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read stored file.", ex);
        }
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(signingSecretBytes, "HmacSHA256"));
            byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to sign storage URL.", ex);
        }
    }

    private boolean hasMatchingExtension(String lowerName, String contentType) {
        return switch (contentType) {
            case "application/pdf" -> lowerName.endsWith(".pdf");
            case "image/png" -> lowerName.endsWith(".png");
            case "image/jpeg" -> lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg");
            default -> false;
        };
    }

    private boolean matchesMagicBytes(byte[] bytes, String contentType) {
        if (bytes == null || bytes.length < 4) return false;
        return switch (contentType) {
            case "application/pdf" -> bytes.length >= 5
                    && bytes[0] == 0x25 && bytes[1] == 0x50 && bytes[2] == 0x44 && bytes[3] == 0x46 && bytes[4] == 0x2D;
            case "image/png" -> bytes.length >= 8
                    && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
                    && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A;
            case "image/jpeg" -> (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
            default -> false;
        };
    }

    private String extensionFor(String contentType) {
        return switch (contentType) {
            case "application/pdf" -> ".pdf";
            case "image/png" -> ".png";
            case "image/jpeg" -> ".jpg";
            default -> "";
        };
    }

    public record ValidatedFile(String originalFilename, String contentType, byte[] bytes) {}
}
