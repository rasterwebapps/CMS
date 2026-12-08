package com.cms.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.cms.model.enums.LateFeeType;

public record PenaltyResponse(
    Long studentId,
    String studentName,
    String rollNumber,
    BigDecimal totalPenalty,
    List<PenaltyDetail> penalties
) {
    public record PenaltyDetail(
        Long id,
        Long installmentFeeId,
        String installmentLabel,
        Integer yearNumber,
        BigDecimal dailyRate,
        LocalDate penaltyStartDate,
        LocalDate penaltyEndDate,
        long overdueDays,
        BigDecimal totalPenalty,
        Boolean isPaid,
        Boolean isWaived,
        String waivedBy,
        Instant waivedAt,
        String waiveReason,
        LateFeeType lateFeeType,
        Integer graceDays,
        LocalDate effectiveDueDate,
        String receiptNumber,
        LocalDate paymentDate,
        String paymentMode,
        String collectedBy,
        Boolean isFrozen
    ) {
        public PenaltyDetail(
            Long id, Long installmentFeeId, String installmentLabel, Integer yearNumber,
            BigDecimal dailyRate, LocalDate penaltyStartDate, LocalDate penaltyEndDate,
            long overdueDays, BigDecimal totalPenalty, Boolean isPaid
        ) {
            this(id, installmentFeeId, installmentLabel, yearNumber, dailyRate,
                penaltyStartDate, penaltyEndDate, overdueDays, totalPenalty, isPaid,
                false, null, null, null,
                LateFeeType.PER_DAY, 0, penaltyStartDate,
                null, null, null, null, false);
        }

        public PenaltyDetail(
            Long id, Long installmentFeeId, String installmentLabel, Integer yearNumber,
            BigDecimal dailyRate, LocalDate penaltyStartDate, LocalDate penaltyEndDate,
            long overdueDays, BigDecimal totalPenalty, Boolean isPaid,
            Boolean isWaived, String waivedBy, Instant waivedAt, String waiveReason
        ) {
            this(id, installmentFeeId, installmentLabel, yearNumber, dailyRate,
                penaltyStartDate, penaltyEndDate, overdueDays, totalPenalty, isPaid,
                isWaived, waivedBy, waivedAt, waiveReason,
                LateFeeType.PER_DAY, 0, penaltyStartDate,
                null, null, null, null, false);
        }
    }
}
