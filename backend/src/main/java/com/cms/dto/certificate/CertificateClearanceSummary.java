package com.cms.dto.certificate;

import java.math.BigDecimal;
import java.util.List;

public record CertificateClearanceSummary(
    boolean cleared,
    BigDecimal semesterFeeUnpaid,
    BigDecimal unpaidPenalty,
    BigDecimal feeDemandOutstanding,
    BigDecimal pendingInstrumentAmount,
    long pendingInstrumentCount,
    long activeLibraryIssueCount,
    BigDecimal pendingLibraryFine,
    boolean activeHostelAllocation,
    long unreturnedOriginalDocumentCount,
    List<String> blockers,
    List<CertificateClearanceItem> items
) {
    public CertificateClearanceSummary {
        blockers = blockers == null ? List.of() : List.copyOf(blockers);
        items = items == null ? List.of() : List.copyOf(items);
    }

    public CertificateClearanceSummary(
            boolean cleared,
            BigDecimal semesterFeeUnpaid,
            BigDecimal unpaidPenalty,
            BigDecimal feeDemandOutstanding,
            BigDecimal pendingInstrumentAmount,
            long pendingInstrumentCount,
            long activeLibraryIssueCount,
            BigDecimal pendingLibraryFine,
            boolean activeHostelAllocation,
            long unreturnedOriginalDocumentCount,
            List<String> blockers) {
        this(
            cleared,
            semesterFeeUnpaid,
            unpaidPenalty,
            feeDemandOutstanding,
            pendingInstrumentAmount,
            pendingInstrumentCount,
            activeLibraryIssueCount,
            pendingLibraryFine,
            activeHostelAllocation,
            unreturnedOriginalDocumentCount,
            blockers,
            List.of()
        );
    }

    public BigDecimal totalFinancialDue() {
        BigDecimal maxFee = semesterFeeUnpaid.max(feeDemandOutstanding);
        return maxFee
            .add(unpaidPenalty)
            .add(pendingInstrumentAmount)
            .add(pendingLibraryFine);
    }

    public CertificateClearanceSummary withPrependedItem(CertificateClearanceItem item) {
        java.util.ArrayList<CertificateClearanceItem> next = new java.util.ArrayList<>(items.size() + 1);
        next.add(item);
        next.addAll(items);
        return new CertificateClearanceSummary(
            cleared,
            semesterFeeUnpaid,
            unpaidPenalty,
            feeDemandOutstanding,
            pendingInstrumentAmount,
            pendingInstrumentCount,
            activeLibraryIssueCount,
            pendingLibraryFine,
            activeHostelAllocation,
            unreturnedOriginalDocumentCount,
            blockers,
            next
        );
    }
}
