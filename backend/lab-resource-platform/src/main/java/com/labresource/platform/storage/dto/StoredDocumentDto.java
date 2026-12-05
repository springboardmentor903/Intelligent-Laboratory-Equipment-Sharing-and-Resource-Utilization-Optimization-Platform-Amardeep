package com.labresource.platform.storage.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class StoredDocumentDto {
    private Long id;
    private Long institutionId;
    private String entityType;
    private Long entityId;
    private String originalFilename;
    private String contentType;
    private Long fileSizeBytes;
    private Long uploadedBy;
    private String uploadedByName;
    private LocalDateTime uploadedAt;

    @Data
    @Builder
    public static class SignedLinkDto {
        private Long documentId;
        private String url;
        private String filename;
        private String contentType;
        private LocalDateTime expiresAt;
    }
}
