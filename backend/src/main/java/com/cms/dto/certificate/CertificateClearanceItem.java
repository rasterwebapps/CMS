package com.cms.dto.certificate;

import java.util.List;

public record CertificateClearanceItem(
    String categoryKey,
    String categoryLabel,
    String department,
    String status,
    boolean blocking,
    String summary,
    List<String> details
) {
    public CertificateClearanceItem {
        details = details == null ? List.of() : List.copyOf(details);
    }
}
