package com.cms.model;

import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import com.cms.model.enums.CertificateStatus;
import com.cms.model.enums.CertificateType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "student_certificates")
@EntityListeners(AuditingEntityListener.class)
public class StudentCertificate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @Enumerated(EnumType.STRING)
    @Column(name = "certificate_type", nullable = false, length = 40)
    private CertificateType certificateType;

    @Column(name = "certificate_number", nullable = false, length = 100)
    private String certificateNumber;

    @Column(nullable = false)
    private Integer version = 1;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CertificateStatus status = CertificateStatus.ISSUED;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "previous_certificate_id")
    private StudentCertificate previousCertificate;

    @Column(name = "course_start_date", nullable = false)
    private LocalDate courseStartDate;

    @Column(name = "course_start_date_source", length = 40)
    private String courseStartDateSource;

    @Column(name = "date_of_leaving", nullable = false)
    private LocalDate dateOfLeaving;

    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;

    @Column(name = "conduct_and_character", nullable = false, length = 30)
    private String conductAndCharacter;

    @Column(name = "reason_for_leaving", length = 150)
    private String reasonForLeaving;

    @Column(name = "promotion_qualification", length = 150)
    private String promotionQualification;

    @Column(name = "storage_key", nullable = false, length = 500)
    private String storageKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "snapshot_json", nullable = false, columnDefinition = "jsonb")
    private String snapshotJson;

    @Column(name = "date_overridden", nullable = false)
    private boolean dateOverridden;

    @Column(name = "date_override_reason", columnDefinition = "TEXT")
    private String dateOverrideReason;

    @Column(name = "date_overridden_by", length = 100)
    private String dateOverriddenBy;

    @Column(name = "clearance_passed", nullable = false)
    private boolean clearancePassed = true;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "clearance_summary_json", columnDefinition = "jsonb")
    private String clearanceSummaryJson;

    @Column(name = "clearance_override_reason", columnDefinition = "TEXT")
    private String clearanceOverrideReason;

    @Column(name = "clearance_requested_by", length = 100)
    private String clearanceRequestedBy;

    @Column(name = "clearance_approved_by", length = 100)
    private String clearanceApprovedBy;

    @Column(name = "reissue_reason", columnDefinition = "TEXT")
    private String reissueReason;

    @Column(name = "reissue_requested_by", length = 100)
    private String reissueRequestedBy;

    @Column(name = "reissue_approved_by", length = 100)
    private String reissueApprovedBy;

    @Column(name = "approval_request_id")
    private Long approvalRequestId;

    @Column(name = "first_printed_by", length = 100)
    private String firstPrintedBy;

    @Column(name = "first_printed_at")
    private Instant firstPrintedAt;

    @Column(name = "reprint_count", nullable = false)
    private Integer reprintCount = 0;

    @Column(name = "last_reprinted_by", length = 100)
    private String lastReprintedBy;

    @Column(name = "last_reprinted_at")
    private Instant lastReprintedAt;

    @Column(name = "issued_by", nullable = false, length = 100)
    private String issuedBy;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "superseded_by", length = 100)
    private String supersededBy;

    @Column(name = "superseded_at")
    private Instant supersededAt;

    @Column(name = "cancelled_by", length = 100)
    private String cancelledBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason", columnDefinition = "TEXT")
    private String cancellationReason;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Student getStudent() { return student; }
    public void setStudent(Student student) { this.student = student; }
    public CertificateType getCertificateType() { return certificateType; }
    public void setCertificateType(CertificateType certificateType) { this.certificateType = certificateType; }
    public String getCertificateNumber() { return certificateNumber; }
    public void setCertificateNumber(String certificateNumber) { this.certificateNumber = certificateNumber; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
    public CertificateStatus getStatus() { return status; }
    public void setStatus(CertificateStatus status) { this.status = status; }
    public StudentCertificate getPreviousCertificate() { return previousCertificate; }
    public void setPreviousCertificate(StudentCertificate previousCertificate) { this.previousCertificate = previousCertificate; }
    public LocalDate getCourseStartDate() { return courseStartDate; }
    public void setCourseStartDate(LocalDate courseStartDate) { this.courseStartDate = courseStartDate; }
    public String getCourseStartDateSource() { return courseStartDateSource; }
    public void setCourseStartDateSource(String courseStartDateSource) { this.courseStartDateSource = courseStartDateSource; }
    public LocalDate getDateOfLeaving() { return dateOfLeaving; }
    public void setDateOfLeaving(LocalDate dateOfLeaving) { this.dateOfLeaving = dateOfLeaving; }
    public LocalDate getIssueDate() { return issueDate; }
    public void setIssueDate(LocalDate issueDate) { this.issueDate = issueDate; }
    public String getConductAndCharacter() { return conductAndCharacter; }
    public void setConductAndCharacter(String conductAndCharacter) { this.conductAndCharacter = conductAndCharacter; }
    public String getReasonForLeaving() { return reasonForLeaving; }
    public void setReasonForLeaving(String reasonForLeaving) { this.reasonForLeaving = reasonForLeaving; }
    public String getPromotionQualification() { return promotionQualification; }
    public void setPromotionQualification(String promotionQualification) { this.promotionQualification = promotionQualification; }
    public String getStorageKey() { return storageKey; }
    public void setStorageKey(String storageKey) { this.storageKey = storageKey; }
    public String getSnapshotJson() { return snapshotJson; }
    public void setSnapshotJson(String snapshotJson) { this.snapshotJson = snapshotJson; }
    public boolean isDateOverridden() { return dateOverridden; }
    public void setDateOverridden(boolean dateOverridden) { this.dateOverridden = dateOverridden; }
    public String getDateOverrideReason() { return dateOverrideReason; }
    public void setDateOverrideReason(String dateOverrideReason) { this.dateOverrideReason = dateOverrideReason; }
    public String getDateOverriddenBy() { return dateOverriddenBy; }
    public void setDateOverriddenBy(String dateOverriddenBy) { this.dateOverriddenBy = dateOverriddenBy; }
    public boolean isClearancePassed() { return clearancePassed; }
    public void setClearancePassed(boolean clearancePassed) { this.clearancePassed = clearancePassed; }
    public String getClearanceSummaryJson() { return clearanceSummaryJson; }
    public void setClearanceSummaryJson(String clearanceSummaryJson) { this.clearanceSummaryJson = clearanceSummaryJson; }
    public String getClearanceOverrideReason() { return clearanceOverrideReason; }
    public void setClearanceOverrideReason(String clearanceOverrideReason) { this.clearanceOverrideReason = clearanceOverrideReason; }
    public String getClearanceRequestedBy() { return clearanceRequestedBy; }
    public void setClearanceRequestedBy(String clearanceRequestedBy) { this.clearanceRequestedBy = clearanceRequestedBy; }
    public String getClearanceApprovedBy() { return clearanceApprovedBy; }
    public void setClearanceApprovedBy(String clearanceApprovedBy) { this.clearanceApprovedBy = clearanceApprovedBy; }
    public String getReissueReason() { return reissueReason; }
    public void setReissueReason(String reissueReason) { this.reissueReason = reissueReason; }
    public String getReissueRequestedBy() { return reissueRequestedBy; }
    public void setReissueRequestedBy(String reissueRequestedBy) { this.reissueRequestedBy = reissueRequestedBy; }
    public String getReissueApprovedBy() { return reissueApprovedBy; }
    public void setReissueApprovedBy(String reissueApprovedBy) { this.reissueApprovedBy = reissueApprovedBy; }
    public Long getApprovalRequestId() { return approvalRequestId; }
    public void setApprovalRequestId(Long approvalRequestId) { this.approvalRequestId = approvalRequestId; }
    public String getFirstPrintedBy() { return firstPrintedBy; }
    public void setFirstPrintedBy(String firstPrintedBy) { this.firstPrintedBy = firstPrintedBy; }
    public Instant getFirstPrintedAt() { return firstPrintedAt; }
    public void setFirstPrintedAt(Instant firstPrintedAt) { this.firstPrintedAt = firstPrintedAt; }
    public Integer getReprintCount() { return reprintCount; }
    public void setReprintCount(Integer reprintCount) { this.reprintCount = reprintCount; }
    public String getLastReprintedBy() { return lastReprintedBy; }
    public void setLastReprintedBy(String lastReprintedBy) { this.lastReprintedBy = lastReprintedBy; }
    public Instant getLastReprintedAt() { return lastReprintedAt; }
    public void setLastReprintedAt(Instant lastReprintedAt) { this.lastReprintedAt = lastReprintedAt; }
    public String getIssuedBy() { return issuedBy; }
    public void setIssuedBy(String issuedBy) { this.issuedBy = issuedBy; }
    public Instant getIssuedAt() { return issuedAt; }
    public void setIssuedAt(Instant issuedAt) { this.issuedAt = issuedAt; }
    public String getSupersededBy() { return supersededBy; }
    public void setSupersededBy(String supersededBy) { this.supersededBy = supersededBy; }
    public Instant getSupersededAt() { return supersededAt; }
    public void setSupersededAt(Instant supersededAt) { this.supersededAt = supersededAt; }
    public String getCancelledBy() { return cancelledBy; }
    public void setCancelledBy(String cancelledBy) { this.cancelledBy = cancelledBy; }
    public Instant getCancelledAt() { return cancelledAt; }
    public void setCancelledAt(Instant cancelledAt) { this.cancelledAt = cancelledAt; }
    public String getCancellationReason() { return cancellationReason; }
    public void setCancellationReason(String cancellationReason) { this.cancellationReason = cancellationReason; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
