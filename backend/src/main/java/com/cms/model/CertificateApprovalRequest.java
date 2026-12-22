package com.cms.model;

import java.time.Instant;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import com.cms.model.enums.CertificateApprovalRequestType;
import com.cms.model.enums.CertificateApprovalStatus;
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
@Table(name = "certificate_approval_requests")
@EntityListeners(AuditingEntityListener.class)
public class CertificateApprovalRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false, length = 30)
    private CertificateApprovalRequestType requestType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CertificateApprovalStatus status = CertificateApprovalStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @Enumerated(EnumType.STRING)
    @Column(name = "certificate_type", nullable = false, length = 40)
    private CertificateType certificateType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_certificate_id")
    private StudentCertificate targetCertificate;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "proposed_payload_json", nullable = false, columnDefinition = "jsonb")
    private String proposedPayloadJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "clearance_snapshot_json", columnDefinition = "jsonb")
    private String clearanceSnapshotJson;

    @Column(name = "request_reason", nullable = false, columnDefinition = "TEXT")
    private String requestReason;

    @Column(name = "requested_by", nullable = false, length = 100)
    private String requestedBy;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "reviewed_by", length = 100)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "review_remarks", columnDefinition = "TEXT")
    private String reviewRemarks;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resulting_certificate_id")
    private StudentCertificate resultingCertificate;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public CertificateApprovalRequestType getRequestType() { return requestType; }
    public void setRequestType(CertificateApprovalRequestType requestType) { this.requestType = requestType; }
    public CertificateApprovalStatus getStatus() { return status; }
    public void setStatus(CertificateApprovalStatus status) { this.status = status; }
    public Student getStudent() { return student; }
    public void setStudent(Student student) { this.student = student; }
    public CertificateType getCertificateType() { return certificateType; }
    public void setCertificateType(CertificateType certificateType) { this.certificateType = certificateType; }
    public StudentCertificate getTargetCertificate() { return targetCertificate; }
    public void setTargetCertificate(StudentCertificate targetCertificate) { this.targetCertificate = targetCertificate; }
    public String getProposedPayloadJson() { return proposedPayloadJson; }
    public void setProposedPayloadJson(String proposedPayloadJson) { this.proposedPayloadJson = proposedPayloadJson; }
    public String getClearanceSnapshotJson() { return clearanceSnapshotJson; }
    public void setClearanceSnapshotJson(String clearanceSnapshotJson) { this.clearanceSnapshotJson = clearanceSnapshotJson; }
    public String getRequestReason() { return requestReason; }
    public void setRequestReason(String requestReason) { this.requestReason = requestReason; }
    public String getRequestedBy() { return requestedBy; }
    public void setRequestedBy(String requestedBy) { this.requestedBy = requestedBy; }
    public Instant getRequestedAt() { return requestedAt; }
    public void setRequestedAt(Instant requestedAt) { this.requestedAt = requestedAt; }
    public String getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(String reviewedBy) { this.reviewedBy = reviewedBy; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
    public String getReviewRemarks() { return reviewRemarks; }
    public void setReviewRemarks(String reviewRemarks) { this.reviewRemarks = reviewRemarks; }
    public StudentCertificate getResultingCertificate() { return resultingCertificate; }
    public void setResultingCertificate(StudentCertificate resultingCertificate) { this.resultingCertificate = resultingCertificate; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
