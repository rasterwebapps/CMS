package com.cms.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.cms.model.CertificateApprovalRequest;
import com.cms.model.enums.CertificateApprovalRequestType;
import com.cms.model.enums.CertificateApprovalStatus;
import com.cms.model.enums.CertificateType;

public interface CertificateApprovalRequestRepository
        extends JpaRepository<CertificateApprovalRequest, Long>, JpaSpecificationExecutor<CertificateApprovalRequest> {

    @Override
    @EntityGraph(attributePaths = {"student", "student.course", "student.cohort", "targetCertificate", "resultingCertificate"})
    Page<CertificateApprovalRequest> findAll(Specification<CertificateApprovalRequest> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"student", "student.course", "student.program", "student.cohort", "targetCertificate"})
    Optional<CertificateApprovalRequest> findWithDetailsById(Long id);

    boolean existsByStudentIdAndCertificateTypeAndRequestTypeAndStatus(
        Long studentId,
        CertificateType certificateType,
        CertificateApprovalRequestType requestType,
        CertificateApprovalStatus status);

    List<CertificateApprovalRequest> findByStudentIdAndStatus(Long studentId, CertificateApprovalStatus status);

    long countByStatus(CertificateApprovalStatus status);
}
