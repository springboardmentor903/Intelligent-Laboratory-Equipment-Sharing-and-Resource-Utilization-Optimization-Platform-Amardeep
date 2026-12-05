package com.labresource.platform.sharing.repository;

import com.labresource.platform.sharing.entity.AccessGrant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AccessGrantRepository extends JpaRepository<AccessGrant, Long> {

    List<AccessGrant> findByAgreementIdOrderByGrantedAtDesc(Long agreementId);

    List<AccessGrant> findByUserIdOrderByGrantedAtDesc(Long userId);

    List<AccessGrant> findByUserIdAndStatus(Long userId, String status);

    Optional<AccessGrant> findByAgreementIdAndUserId(Long agreementId, Long userId);
}
