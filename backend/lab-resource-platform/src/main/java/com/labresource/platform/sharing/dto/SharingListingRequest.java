package com.labresource.platform.sharing.dto;

import java.math.BigDecimal;

public class SharingListingRequest {
    private Long equipmentId;
    private BigDecimal feePerHour;
    private BigDecimal externalSharePercentage;
    private Integer minimumNoticeHours;
    private Integer maximumBookingHours;
    private String sharingTerms;
    private boolean active = true;

    public SharingListingRequest() {}

    public Long getEquipmentId() { return equipmentId; }
    public void setEquipmentId(Long equipmentId) { this.equipmentId = equipmentId; }
    public BigDecimal getFeePerHour() { return feePerHour; }
    public void setFeePerHour(BigDecimal feePerHour) { this.feePerHour = feePerHour; }
    public BigDecimal getExternalSharePercentage() { return externalSharePercentage; }
    public void setExternalSharePercentage(BigDecimal externalSharePercentage) { this.externalSharePercentage = externalSharePercentage; }
    public Integer getMinimumNoticeHours() { return minimumNoticeHours; }
    public void setMinimumNoticeHours(Integer minimumNoticeHours) { this.minimumNoticeHours = minimumNoticeHours; }
    public Integer getMaximumBookingHours() { return maximumBookingHours; }
    public void setMaximumBookingHours(Integer maximumBookingHours) { this.maximumBookingHours = maximumBookingHours; }
    public String getSharingTerms() { return sharingTerms; }
    public void setSharingTerms(String sharingTerms) { this.sharingTerms = sharingTerms; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
