package com.cms.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cms.model.SemesterFee;

public interface SemesterFeeRepository extends JpaRepository<SemesterFee, Long> {

    List<SemesterFee> findByAllocationIdOrderByYearNumberAscSemesterSequenceAsc(Long allocationId);

    List<SemesterFee> findByAllocationIdInOrderByYearNumberAscSemesterSequenceAsc(Collection<Long> allocationIds);

    @Query("SELECT sf FROM SemesterFee sf WHERE sf.allocation.student.id = :studentId " +
           "ORDER BY sf.yearNumber ASC, sf.semesterSequence ASC")
    List<SemesterFee> findByStudentIdOrderByYearNumberAndSemesterSequence(@Param("studentId") Long studentId);

    Optional<SemesterFee> findByAllocationIdAndYearNumberAndSemesterSequence(
            Long allocationId, Integer yearNumber, Integer semesterSequence);
}
