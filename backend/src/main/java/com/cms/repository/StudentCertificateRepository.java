package com.cms.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cms.model.StudentCertificate;
import com.cms.model.enums.CertificateStatus;
import com.cms.model.enums.CertificateType;

public interface StudentCertificateRepository
        extends JpaRepository<StudentCertificate, Long>, JpaSpecificationExecutor<StudentCertificate> {

    @Override
    @EntityGraph(attributePaths = {"student", "student.course", "student.program", "student.cohort"})
    Page<StudentCertificate> findAll(Specification<StudentCertificate> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"student", "student.course", "student.program", "student.cohort"})
    Optional<StudentCertificate> findWithStudentById(Long id);

    boolean existsByStudentIdAndStatus(Long studentId, CertificateStatus status);

    boolean existsByStudentIdAndCertificateTypeAndStatus(
        Long studentId, CertificateType certificateType, CertificateStatus status);

    Optional<StudentCertificate> findByStudentIdAndCertificateTypeAndStatus(
        Long studentId, CertificateType certificateType, CertificateStatus status);

    List<StudentCertificate> findByStudentIdAndCertificateTypeOrderByVersionDesc(
        Long studentId, CertificateType certificateType);

    List<StudentCertificate> findByStudentIdOrderByIssuedAtDesc(Long studentId);

    @Query("SELECT COALESCE(MAX(c.version), 0) FROM StudentCertificate c "
         + "WHERE c.student.id = :studentId AND c.certificateType = :type")
    int findMaxVersionByStudentIdAndType(
        @Param("studentId") Long studentId,
        @Param("type") CertificateType type);

    @Query("SELECT c FROM StudentCertificate c "
         + "WHERE c.student.id IN :studentIds AND c.certificateType = :type AND c.status = :status")
    List<StudentCertificate> findByStudentIdInAndTypeAndStatus(
        @Param("studentIds") Collection<Long> studentIds,
        @Param("type") CertificateType type,
        @Param("status") CertificateStatus status);

    long countByStatusAndCertificateType(CertificateStatus status, CertificateType certificateType);

    long countByStatusIn(Collection<CertificateStatus> statuses);
}
