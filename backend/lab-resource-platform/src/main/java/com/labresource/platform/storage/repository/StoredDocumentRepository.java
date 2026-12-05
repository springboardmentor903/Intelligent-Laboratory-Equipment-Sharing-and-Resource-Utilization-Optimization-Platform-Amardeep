package com.labresource.platform.storage.repository;

import com.labresource.platform.storage.entity.StoredDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StoredDocumentRepository extends JpaRepository<StoredDocument, Long> {
    List<StoredDocument> findByEntityTypeAndEntityIdOrderByUploadedAtDesc(String entityType, Long entityId);
}
