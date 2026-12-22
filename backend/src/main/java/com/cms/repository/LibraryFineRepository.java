package com.cms.repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cms.model.LibraryFine;
import com.cms.model.enums.FineStatus;

public interface LibraryFineRepository extends JpaRepository<LibraryFine, Long>, JpaSpecificationExecutor<LibraryFine> {

    Optional<LibraryFine> findByIssueId(Long issueId);

    List<LibraryFine> findByIssueIdIn(List<Long> issueIds);

    boolean existsByIssueId(Long issueId);

    List<LibraryFine> findByStatus(FineStatus status);

    @Query("SELECT COALESCE(SUM(f.totalFine), 0) FROM LibraryFine f "
         + "WHERE f.issue.student.id = :studentId AND f.status = com.cms.model.enums.FineStatus.PENDING")
    BigDecimal sumPendingFineByStudentId(@Param("studentId") Long studentId);

    @Query("SELECT f.issue.student.id, COALESCE(SUM(f.totalFine), 0) FROM LibraryFine f "
         + "WHERE f.issue.student.id IN :studentIds AND f.status = com.cms.model.enums.FineStatus.PENDING "
         + "GROUP BY f.issue.student.id")
    List<Object[]> sumPendingFineGroupedByStudentIds(@Param("studentIds") Collection<Long> studentIds);
}
