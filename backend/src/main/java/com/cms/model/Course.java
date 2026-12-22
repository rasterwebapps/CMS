package com.cms.model;

import java.time.Instant;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "courses")
@EntityListeners(AuditingEntityListener.class)
public class Course {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String code;

    @Column(name = "specialization")
    private String specialization;

    @Column(name = "roll_number_code", nullable = false, length = 2)
    private String rollNumberCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "program_id", nullable = false)
    private Program program;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "certificate_full_name", length = 200)
    private String certificateFullName;

    @Column(name = "certificate_short_name", length = 100)
    private String certificateShortName;

    @Column(name = "certificate_code", length = 30)
    private String certificateCode;

    @Column(name = "certificate_duration_years")
    private Integer certificateDurationYears;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Course() {
    }

    public Course(String name, String code, String specialization, Program program) {
        this.name = name;
        this.code = code;
        this.specialization = specialization;
        this.program = program;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getSpecialization() {
        return specialization;
    }

    public void setSpecialization(String specialization) {
        this.specialization = specialization;
    }

    public Program getProgram() {
        return program;
    }

    public void setProgram(Program program) {
        this.program = program;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }

    public String getRollNumberCode() {
        return rollNumberCode;
    }

    public void setRollNumberCode(String rollNumberCode) {
        this.rollNumberCode = rollNumberCode;
    }

    public String getCertificateFullName() {
        return certificateFullName;
    }

    public void setCertificateFullName(String certificateFullName) {
        this.certificateFullName = certificateFullName;
    }

    public String getCertificateShortName() {
        return certificateShortName;
    }

    public void setCertificateShortName(String certificateShortName) {
        this.certificateShortName = certificateShortName;
    }

    public String getCertificateCode() {
        return certificateCode;
    }

    public void setCertificateCode(String certificateCode) {
        this.certificateCode = certificateCode;
    }

    public Integer getCertificateDurationYears() {
        return certificateDurationYears;
    }

    public void setCertificateDurationYears(Integer certificateDurationYears) {
        this.certificateDurationYears = certificateDurationYears;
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
}
