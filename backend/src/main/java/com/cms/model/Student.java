package com.cms.model;

import java.time.Instant;
import java.time.LocalDate;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import com.cms.model.enums.AdmissionCategory;
import com.cms.model.enums.BankAccountType;
import com.cms.model.enums.Gender;
import com.cms.model.enums.StudentStatus;
import com.cms.model.enums.StudentType;
import com.cms.model.Cohort;
import com.cms.model.TermInstance;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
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
@Table(name = "students")
@EntityListeners(AuditingEntityListener.class)
public class Student {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "roll_number", unique = true)
    private String rollNumber;

    @Column(name = "admission_number", unique = true, length = 20)
    private String admissionNumber;

    @Column(name = "university_registration_number", unique = true)
    private String universityRegistrationNumber;

    @Column(name = "umis_number", unique = true)
    private String umisNumber;

    @Column(name = "first_name", nullable = false)
    private String firstName;

    @Column(name = "last_name", nullable = false)
    private String lastName;

    @Column(nullable = false, unique = true)
    private String email;

    private String phone;

    @Column(name = "bio", length = 500)
    private String bio;

    @Column(name = "emergency_contact_name",         length = 100)
    private String emergencyContactName;
    @Column(name = "emergency_contact_relationship", length = 50)
    private String emergencyContactRelationship;
    @Column(name = "emergency_contact_phone",        length = 20)
    private String emergencyContactPhone;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "program_id", nullable = false)
    private Program program;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id")
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "speciality_id")
    private Speciality speciality;

    @Column(name = "year_of_study", nullable = false)
    private Integer semester;

    @Column(name = "admission_date", nullable = false)
    private LocalDate admissionDate;

    @Column(name = "leaving_date")
    private LocalDate leavingDate;

    @Column(name = "lab_batch")
    private String labBatch;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StudentStatus status;

    // Personal information
    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    private Gender gender;

    @Enumerated(EnumType.STRING)
    @Column(name = "admission_category", length = 40)
    private AdmissionCategory admissionCategory;

    @Enumerated(EnumType.STRING)
    @Column(name = "final_admission_category", length = 40)
    private AdmissionCategory finalAdmissionCategory;

    @Enumerated(EnumType.STRING)
    @Column(name = "student_type", length = 20)
    private StudentType studentType;

    @Column(name = "aadhar_number")
    private String aadharNumber;

    // Demographics
    private String nationality;

    private String religion;

    @Column(name = "community_category")
    private String communityCategory;

    private String caste;

    @Column(name = "blood_group")
    private String bloodGroup;

    @Column(name = "physical_disability", nullable = false)
    private boolean physicalDisability;

    // Family information
    @Column(name = "father_name")
    private String fatherName;

    @Column(name = "father_phone")
    private String fatherPhone;

    @Column(name = "father_email")
    private String fatherEmail;

    @Column(name = "mother_name")
    private String motherName;

    @Column(name = "mother_phone")
    private String motherPhone;

    @Column(name = "mother_email")
    private String motherEmail;

    @Column(name = "parent_mobile")
    private String parentMobile;

    @Column(name = "is_first_graduate", nullable = false)
    private boolean firstGraduate;

    @Column(name = "father_education")
    private String fatherEducation;

    @Column(name = "mother_education")
    private String motherEducation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cohort_id")
    private Cohort cohort;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "expected_graduation_term_instance_id")
    private TermInstance expectedGraduationTermInstance;

    // Address
    @Embedded
    private Address address;

    // Bank details — for OneBook payout (refunds, scholarships)
    @Column(name = "bank_account_holder", length = 200)
    private String bankAccountHolder;

    @Column(name = "bank_account_number", length = 30)
    private String bankAccountNumber;

    @Column(name = "bank_ifsc_code", length = 15)
    private String bankIfscCode;

    @Column(name = "bank_branch", length = 100)
    private String bankBranch;

    @Column(name = "bank_name", length = 100)
    private String bankName;

    @Enumerated(EnumType.STRING)
    @Column(name = "bank_account_type", length = 20)
    private BankAccountType bankAccountType;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Student() {
    }

    public Student(String rollNumber, String firstName, String lastName, String email,
                   Program program, Integer semester, LocalDate admissionDate, StudentStatus status) {
        this.rollNumber = rollNumber;
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.program = program;
        this.semester = semester;
        this.admissionDate = admissionDate;
        this.status = status;
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getRollNumber() {
        return rollNumber;
    }

    public void setRollNumber(String rollNumber) {
        this.rollNumber = rollNumber;
    }

    public String getAdmissionNumber() {
        return admissionNumber;
    }

    public void setAdmissionNumber(String admissionNumber) {
        this.admissionNumber = admissionNumber;
    }

    public String getUniversityRegistrationNumber() {
        return universityRegistrationNumber;
    }

    public void setUniversityRegistrationNumber(String universityRegistrationNumber) {
        this.universityRegistrationNumber = universityRegistrationNumber;
    }

    public String getUmisNumber() {
        return umisNumber;
    }

    public void setUmisNumber(String umisNumber) {
        this.umisNumber = umisNumber;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }

    public String getEmergencyContactName()         { return emergencyContactName; }
    public void setEmergencyContactName(String v)   { this.emergencyContactName = v; }
    public String getEmergencyContactRelationship() { return emergencyContactRelationship; }
    public void setEmergencyContactRelationship(String v) { this.emergencyContactRelationship = v; }
    public String getEmergencyContactPhone()        { return emergencyContactPhone; }
    public void setEmergencyContactPhone(String v)  { this.emergencyContactPhone = v; }

    public Program getProgram() {
        return program;
    }

    public void setProgram(Program program) {
        this.program = program;
    }

    public Course getCourse() {
        return course;
    }

    public void setCourse(Course course) {
        this.course = course;
    }

    public Speciality getSpeciality() {
        return speciality;
    }

    public void setSpeciality(Speciality speciality) {
        this.speciality = speciality;
    }

    public Integer getSemester() {
        return semester;
    }

    public Integer getYearOfStudy() {
        return semester;
    }

    public void setSemester(Integer yearOfStudy) {
        this.semester = yearOfStudy;
    }

    public void setYearOfStudy(Integer yearOfStudy) {
        this.semester = yearOfStudy;
    }

    public LocalDate getAdmissionDate() {
        return admissionDate;
    }

    public void setAdmissionDate(LocalDate admissionDate) {
        this.admissionDate = admissionDate;
    }

    public LocalDate getLeavingDate() {
        return leavingDate;
    }

    public void setLeavingDate(LocalDate leavingDate) {
        this.leavingDate = leavingDate;
    }

    public String getLabBatch() {
        return labBatch;
    }

    public void setLabBatch(String labBatch) {
        this.labBatch = labBatch;
    }

    public StudentStatus getStatus() {
        return status;
    }

    public void setStatus(StudentStatus status) {
        this.status = status;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public void setDateOfBirth(LocalDate dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
    }

    public Gender getGender() {
        return gender;
    }

    public void setGender(Gender gender) {
        this.gender = gender;
    }

    public AdmissionCategory getAdmissionCategory() {
        return admissionCategory;
    }

    public void setAdmissionCategory(AdmissionCategory admissionCategory) {
        this.admissionCategory = admissionCategory;
    }

    public AdmissionCategory getFinalAdmissionCategory() {
        return finalAdmissionCategory;
    }

    public void setFinalAdmissionCategory(AdmissionCategory finalAdmissionCategory) {
        this.finalAdmissionCategory = finalAdmissionCategory;
    }

    public StudentType getStudentType() {
        return studentType;
    }

    public void setStudentType(StudentType studentType) {
        this.studentType = studentType;
    }

    public String getAadharNumber() {
        return aadharNumber;
    }

    public void setAadharNumber(String aadharNumber) {
        this.aadharNumber = aadharNumber;
    }

    public String getNationality() {
        return nationality;
    }

    public void setNationality(String nationality) {
        this.nationality = nationality;
    }

    public String getReligion() {
        return religion;
    }

    public void setReligion(String religion) {
        this.religion = religion;
    }

    public String getCommunityCategory() {
        return communityCategory;
    }

    public void setCommunityCategory(String communityCategory) {
        this.communityCategory = communityCategory;
    }

    public String getCaste() {
        return caste;
    }

    public void setCaste(String caste) {
        this.caste = caste;
    }

    public String getBloodGroup() {
        return bloodGroup;
    }

    public void setBloodGroup(String bloodGroup) {
        this.bloodGroup = bloodGroup;
    }

    public boolean isPhysicalDisability() {
        return physicalDisability;
    }

    public void setPhysicalDisability(boolean physicalDisability) {
        this.physicalDisability = physicalDisability;
    }

    public String getFatherName() {
        return fatherName;
    }

    public void setFatherName(String fatherName) {
        this.fatherName = fatherName;
    }

    public String getFatherPhone() {
        return fatherPhone;
    }

    public void setFatherPhone(String fatherPhone) {
        this.fatherPhone = fatherPhone;
    }

    public String getFatherEmail() {
        return fatherEmail;
    }

    public void setFatherEmail(String fatherEmail) {
        this.fatherEmail = fatherEmail;
    }

    public String getMotherName() {
        return motherName;
    }

    public void setMotherName(String motherName) {
        this.motherName = motherName;
    }

    public String getMotherPhone() {
        return motherPhone;
    }

    public void setMotherPhone(String motherPhone) {
        this.motherPhone = motherPhone;
    }

    public String getMotherEmail() {
        return motherEmail;
    }

    public void setMotherEmail(String motherEmail) {
        this.motherEmail = motherEmail;
    }

    public String getParentMobile() {
        return parentMobile;
    }

    public void setParentMobile(String parentMobile) {
        this.parentMobile = parentMobile;
    }

    public boolean isFirstGraduate() {
        return firstGraduate;
    }

    public void setFirstGraduate(boolean firstGraduate) {
        this.firstGraduate = firstGraduate;
    }

    public String getFatherEducation() {
        return fatherEducation;
    }

    public void setFatherEducation(String fatherEducation) {
        this.fatherEducation = fatherEducation;
    }

    public String getMotherEducation() {
        return motherEducation;
    }

    public void setMotherEducation(String motherEducation) {
        this.motherEducation = motherEducation;
    }

    public Address getAddress() {
        return address;
    }

    public void setAddress(Address address) {
        this.address = address;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Cohort getCohort() {
        return cohort;
    }

    public void setCohort(Cohort cohort) {
        this.cohort = cohort;
    }

    public TermInstance getExpectedGraduationTermInstance() {
        return expectedGraduationTermInstance;
    }

    public void setExpectedGraduationTermInstance(TermInstance expectedGraduationTermInstance) {
        this.expectedGraduationTermInstance = expectedGraduationTermInstance;
    }

    public String getBankAccountHolder() { return bankAccountHolder; }
    public void setBankAccountHolder(String bankAccountHolder) { this.bankAccountHolder = bankAccountHolder; }
    public String getBankAccountNumber() { return bankAccountNumber; }
    public void setBankAccountNumber(String bankAccountNumber) { this.bankAccountNumber = bankAccountNumber; }
    public String getBankIfscCode() { return bankIfscCode; }
    public void setBankIfscCode(String bankIfscCode) { this.bankIfscCode = bankIfscCode; }
    public String getBankBranch() { return bankBranch; }
    public void setBankBranch(String bankBranch) { this.bankBranch = bankBranch; }
    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }
    public BankAccountType getBankAccountType() { return bankAccountType; }
    public void setBankAccountType(BankAccountType bankAccountType) { this.bankAccountType = bankAccountType; }
}
