package com.cms.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cms.model.Student;
import com.cms.model.enums.AdmissionCategory;
import com.cms.model.enums.Gender;
import com.cms.model.enums.StudentStatus;

public interface StudentRepository extends JpaRepository<Student, Long>, JpaSpecificationExecutor<Student> {

    @Query("SELECT s FROM Student s " +
           "LEFT JOIN FETCH s.program " +
           "LEFT JOIN FETCH s.course " +
           "LEFT JOIN FETCH s.speciality " +
           "LEFT JOIN FETCH s.cohort c " +
           "LEFT JOIN FETCH c.admissionAcademicYear " +
           "LEFT JOIN FETCH s.address " +
           "WHERE s.id IN :ids")
    List<Student> findByIdInWithRelations(@Param("ids") Collection<Long> ids);

    Optional<Student> findByRollNumber(String rollNumber);

    Optional<Student> findByAdmissionNumber(String admissionNumber);

    Optional<Student> findByEmail(String email);

    boolean existsByRollNumber(String rollNumber);

    boolean existsByAdmissionNumber(String admissionNumber);

    boolean existsByUniversityRegistrationNumber(String universityRegistrationNumber);

    boolean existsByUmisNumber(String umisNumber);

    boolean existsByEmail(String email);

    List<Student> findByProgramId(Long programId);

    List<Student> findByStatus(StudentStatus status);

    List<Student> findByProgramIdAndSemester(Long programId, Integer semester);

    List<Student> findByLabBatch(String labBatch);

    List<Student> findByRollNumberIsNull();

    List<Student> findByCourseIdAndRollNumberIsNull(Long courseId);

    List<Student> findByProgramIdAndRollNumberIsNull(Long programId);

    List<Student> findByRollNumberContainingIgnoreCase(String rollNumber);

    List<Student> findByAdmissionNumberContainingIgnoreCase(String admissionNumber);

    List<Student> findByCohortIdAndStatus(Long cohortId, StudentStatus status);

    List<Student> findByCohortId(Long cohortId);

    boolean existsByCohortId(Long cohortId);

    List<Student> findByCohortAdmissionAcademicYearId(Long academicYearId);

    List<Student> findByProgramIdAndStatus(Long programId, StudentStatus status);

    long countByGender(Gender gender);

    long countByAdmissionCategory(AdmissionCategory admissionCategory);
    long countByCohortIdAndAdmissionCategory(Long cohortId, AdmissionCategory admissionCategory);
    long countByCohortAdmissionAcademicYearIdAndAdmissionCategory(Long academicYearId, AdmissionCategory admissionCategory);
    long countByCohortAdmissionAcademicYearId(Long academicYearId);

    @Query("SELECT s.status, COUNT(s) FROM Student s GROUP BY s.status")
    List<Object[]> countByStatusGrouped();

    @Query("SELECT DISTINCT COALESCE(c.name, p.name) FROM Student s " +
           "LEFT JOIN s.course c LEFT JOIN s.program p " +
           "WHERE COALESCE(c.name, p.name) IS NOT NULL")
    List<String> findDistinctEffectiveProgramNames();

    @Query("SELECT DISTINCT COALESCE(c.name, p.name) FROM Student s " +
           "LEFT JOIN s.course c LEFT JOIN s.program p " +
           "WHERE s.status IN :statuses AND COALESCE(c.name, p.name) IS NOT NULL")
    List<String> findDistinctEffectiveProgramNamesByStatusIn(@Param("statuses") Collection<StudentStatus> statuses);

    @Query("SELECT DISTINCT s.semester FROM Student s WHERE s.semester IS NOT NULL")
    List<Integer> findDistinctYearsOfStudy();

    @Query("SELECT DISTINCT s.semester FROM Student s WHERE s.status IN :statuses AND s.semester IS NOT NULL")
    List<Integer> findDistinctYearsOfStudyByStatusIn(@Param("statuses") Collection<StudentStatus> statuses);

    @Query("SELECT DISTINCT ay.name FROM Student s JOIN s.cohort co JOIN co.admissionAcademicYear ay WHERE ay.name IS NOT NULL")
    List<String> findDistinctCohortAcademicYears();

    @Query("SELECT DISTINCT ay.name FROM Student s JOIN s.cohort co JOIN co.admissionAcademicYear ay WHERE s.status IN :statuses AND ay.name IS NOT NULL")
    List<String> findDistinctCohortAcademicYearsByStatusIn(@Param("statuses") Collection<StudentStatus> statuses);

    @Query(value = "SELECT EXTRACT(YEAR FROM admission_date)::int, EXTRACT(MONTH FROM admission_date)::int, COUNT(*) FROM students WHERE admission_date BETWEEN :from AND :to GROUP BY 1, 2", nativeQuery = true)
    List<Object[]> countAdmissionsByYearMonth(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
