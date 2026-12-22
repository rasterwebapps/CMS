package com.cms.model.enums;

public enum CertificateType {
    TRANSFER_CERTIFICATE("TC", "Transfer Certificate"),
    COURSE_COMPLETION_CERTIFICATE("CC", "Course Completion Certificate");

    private final String codeSegment;
    private final String displayName;

    CertificateType(String codeSegment, String displayName) {
        this.codeSegment = codeSegment;
        this.displayName = displayName;
    }

    public String getCodeSegment() {
        return codeSegment;
    }

    public String getDisplayName() {
        return displayName;
    }
}
