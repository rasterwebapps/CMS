package com.cms.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cms.model.StudentTermEnrollment;
import com.cms.model.enums.EnrollmentStatus;

public interface StudentTermEnrollmentRepository extends JpaRepository<StudentTermEnrollment, Long> {
    List<StudentTermEnrollment> findByTermInstanceId(Long termInstanceId);
    List<StudentTermEnrollment> findByTermInstanceIdAndStatus(Long termInstanceId, EnrollmentStatus status);
    List<StudentTermEnrollment> findByStudentId(Long studentId);
    List<StudentTermEnrollment> findByStudentIdIn(Collection<Long> studentIds);
    boolean existsByStudentIdAndSemesterNumberGreaterThan(Long studentId, Integer semesterNumber);

    @Query("select distinct e.student.id from StudentTermEnrollment e "
        + "where e.student.id in :studentIds and e.semesterNumber > 1")
    Set<Long> findStudentIdsWithTermGreaterThanOne(@Param("studentIds") Collection<Long> studentIds);

    /** A student can legitimately hold more than one ENROLLED row at once -- an earlier term's
     *  enrollment is only marked COMPLETED when an actual promotion decision runs, so it can
     *  still be ENROLLED after the student has already started a later term. Callers wanting
     *  "the current term" should pick the highest semesterNumber from this list, not assume
     *  a single result. */
    List<StudentTermEnrollment> findByStudentIdAndStatus(Long studentId, EnrollmentStatus status);

    /** Batch counterpart of {@link #findByStudentIdAndStatus} for explorer pages so we resolve
     *  every row's current term in one indexed IN-clause query instead of N+1. */
    @Query("SELECT e FROM StudentTermEnrollment e WHERE e.student.id IN :studentIds AND e.status = :status")
    List<StudentTermEnrollment> findByStudentIdInAndStatus(
        @Param("studentIds") Collection<Long> studentIds,
        @Param("status") EnrollmentStatus status);
    List<StudentTermEnrollment> findByTermInstanceIdAndCohortId(Long termInstanceId, Long cohortId);
    Optional<StudentTermEnrollment> findByStudentIdAndTermInstanceId(Long studentId, Long termInstanceId);
    List<StudentTermEnrollment> findByTermInstanceIdAndSemesterNumber(Long termInstanceId, Integer termNumber);

    /** Scoped by the elective group's own course (every CurriculumVersion is mandatorily
     *  course-scoped) so it never mixes in another program/course's students who happen to share
     *  the same termInstance+semesterNumber -- see CourseOfferingServiceImpl's
     *  resolveActiveCurriculumVersion for the same course-scoping rationale. */
    List<StudentTermEnrollment> findByTermInstanceIdAndSemesterNumberAndCohortCourseIdAndStatus(
        Long termInstanceId, Integer semesterNumber, Long courseId, EnrollmentStatus status);

    List<StudentTermEnrollment> findByCohortIdAndStatus(Long cohortId, EnrollmentStatus status);

    long countByTermInstanceIdAndCohortIdAndStatus(Long termInstanceId, Long cohortId, EnrollmentStatus status);

    Optional<StudentTermEnrollment> findFirstByTermInstanceIdAndCohortIdAndStatus(
        Long termInstanceId, Long cohortId, EnrollmentStatus status);

    /** Every cohort with at least one ENROLLED student in this term -- the "which cohorts are
     *  actually active here" source for the Global Auto-Scheduler's cross-cohort loop. */
    @Query("select distinct e.cohort.id from StudentTermEnrollment e "
        + "where e.termInstance.id = :termInstanceId and e.status = :status")
    Set<Long> findDistinctCohortIdsByTermInstanceId(@Param("termInstanceId") Long termInstanceId, @Param("status") EnrollmentStatus status);

    /** Paginated counterpart of {@link #findDistinctCohortIdsByTermInstanceId} for Timetable
     *  Builder's "All cohorts" summary table (OC-262) -- ordered by cohort name so paging is
     *  stable/alphabetical, and optionally narrowed to one cohort so the single-cohort filter goes
     *  through the same paginated path rather than a separate client-side-filtered fetch.
     *
     *  <p>{@code group by} rather than {@code select distinct} -- Postgres refuses {@code order by}
     *  on a column not in the select list under {@code SELECT DISTINCT} ("ORDER BY expressions must
     *  appear in select list"), but that restriction doesn't apply to {@code GROUP BY}, which still
     *  collapses to one row per cohort here since every enrollment for the same cohort shares the
     *  same {@code cohort.displayName}. */
    @Query(value = "select e.cohort.id from StudentTermEnrollment e "
            + "where e.termInstance.id = :termInstanceId and e.status = :status "
            + "and (:cohortId is null or e.cohort.id = :cohortId) "
            + "group by e.cohort.id, e.cohort.displayName "
            + "order by e.cohort.displayName",
        countQuery = "select count(distinct e.cohort.id) from StudentTermEnrollment e "
            + "where e.termInstance.id = :termInstanceId and e.status = :status "
            + "and (:cohortId is null or e.cohort.id = :cohortId)")
    Page<Long> findDistinctCohortIdsByTermInstanceIdPaged(@Param("termInstanceId") Long termInstanceId,
        @Param("status") EnrollmentStatus status, @Param("cohortId") Long cohortId, Pageable pageable);
}
