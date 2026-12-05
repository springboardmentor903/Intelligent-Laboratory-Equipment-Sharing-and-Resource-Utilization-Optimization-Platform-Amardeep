package com.labresource.platform.sharing.repository;

import com.labresource.platform.sharing.entity.SharingListing;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SharingListingRepository extends JpaRepository<SharingListing, Long> {

    Optional<SharingListing> findByEquipmentId(Long equipmentId);

    List<SharingListing> findByOwnerInstitutionIdAndActiveTrue(Long ownerInstitutionId);

    List<SharingListing> findByActiveTrue();

    Page<SharingListing> findByActiveTrue(Pageable pageable);

    Page<SharingListing> findByActiveTrueOrderByUpdatedAtDesc(Pageable pageable);

    @Query("select s from SharingListing s join Equipment e on e.id = s.equipmentId " +
            "where s.active = true " +
            "and (:excludeInstitutionId is null or s.ownerInstitutionId != :excludeInstitutionId) " +
            "and (:institutionId is null or s.ownerInstitutionId = :institutionId) " +
            "and (:category is null or :category = '' or lower(e.category) like lower(concat('%', :category, '%'))) " +
            "and (:keyword is null or :keyword = '' or lower(e.name) like lower(concat('%', :keyword, '%')) " +
            "   or lower(e.assetTag) like lower(concat('%', :keyword, '%')) " +
            "   or lower(e.description) like lower(concat('%', :keyword, '%')))")
    Page<SharingListing> searchDiscoveryListings(
            @Param("excludeInstitutionId") Long excludeInstitutionId,
            @Param("institutionId") Long institutionId,
            @Param("category") String category,
            @Param("keyword") String keyword,
            Pageable pageable);

    @Query("select s from SharingListing s join Equipment e on e.id = s.equipmentId " +
            "where s.active = true " +
            "and (:institutionId is null or s.ownerInstitutionId = :institutionId) " +
            "and (:category is null or :category = '' or lower(e.category) like lower(concat('%', :category, '%'))) " +
            "and (:keyword is null or :keyword = '' or lower(e.name) like lower(concat('%', :keyword, '%')) " +
            "   or lower(e.assetTag) like lower(concat('%', :keyword, '%')) " +
            "   or lower(e.description) like lower(concat('%', :keyword, '%')))")
    Page<SharingListing> searchActiveListings(
            @Param("institutionId") Long institutionId,
            @Param("category") String category,
            @Param("keyword") String keyword,
            Pageable pageable);

    Optional<SharingListing> findByEquipmentIdAndActiveTrue(Long equipmentId);
}
