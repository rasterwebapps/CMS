package com.cms.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cms.dto.CashSettlementDtos.BankDepositSummaryDto;
import com.cms.dto.PaymentInstrumentDtos.BounceInstrumentRequest;
import com.cms.dto.PaymentInstrumentDtos.CancelInstrumentRequest;
import com.cms.dto.PaymentInstrumentDtos.ClearInstrumentRequest;
import com.cms.dto.PaymentInstrumentDtos.ClearInstrumentResponse;
import com.cms.dto.PaymentInstrumentDtos.InstrumentKpiSummaryDto;
import com.cms.dto.PaymentInstrumentDtos.PaymentInstrumentSummaryDto;
import com.cms.dto.PaymentInstrumentDtos.RecordInstrumentDepositRequest;
import com.cms.service.PaymentInstrumentService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/finance/instruments")
public class PaymentInstrumentController {

    private final PaymentInstrumentService instrumentService;

    public PaymentInstrumentController(PaymentInstrumentService instrumentService) {
        this.instrumentService = instrumentService;
    }

    @GetMapping
    @PreAuthorize("@perm.hasAny('CASH_SETTLEMENT_VIEW', 'CASH_SETTLEMENT_CREATE', 'CASH_SETTLEMENT_ACKNOWLEDGE', 'CASH_SETTLEMENT_BANK_DEPOSIT')")
    public ResponseEntity<Page<PaymentInstrumentSummaryDto>> listInstruments(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String instrumentType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "false") boolean mineOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        return ResponseEntity.ok(instrumentService.listInstruments(
            search, status, instrumentType, fromDate, toDate, mineOnly, pageable));
    }

    @GetMapping("/kpis")
    @PreAuthorize("@perm.hasAny('CASH_SETTLEMENT_VIEW', 'CASH_SETTLEMENT_CREATE', 'CASH_SETTLEMENT_ACKNOWLEDGE', 'CASH_SETTLEMENT_BANK_DEPOSIT')")
    public ResponseEntity<InstrumentKpiSummaryDto> getKpis() {
        return ResponseEntity.ok(instrumentService.getKpiSummary());
    }

    @GetMapping("/{id}")
    @PreAuthorize("@perm.hasAny('CASH_SETTLEMENT_VIEW', 'CASH_SETTLEMENT_CREATE', 'CASH_SETTLEMENT_ACKNOWLEDGE', 'CASH_SETTLEMENT_BANK_DEPOSIT', 'STUDENT_FEE_VIEW')")
    public ResponseEntity<PaymentInstrumentSummaryDto> getById(@PathVariable Long id) {
        return ResponseEntity.ok(instrumentService.getInstrumentById(id));
    }

    @GetMapping("/student/{studentId}")
    @PreAuthorize("@perm.hasAny('STUDENT_FEE_VIEW', 'STUDENT_FEE_MANAGE', 'FEE_COLLECT', 'CASH_SETTLEMENT_VIEW', 'CASH_SETTLEMENT_BANK_DEPOSIT')")
    public ResponseEntity<List<PaymentInstrumentSummaryDto>> getStudentInstruments(@PathVariable Long studentId) {
        return ResponseEntity.ok(instrumentService.getStudentInstruments(studentId));
    }

    @PostMapping("/bank-deposits")
    @PreAuthorize("@perm.has('CASH_SETTLEMENT_BANK_DEPOSIT')")
    public ResponseEntity<BankDepositSummaryDto> recordInstrumentDeposit(
            @Valid @RequestBody RecordInstrumentDepositRequest request) {
        return ResponseEntity.ok(instrumentService.recordInstrumentDeposit(request));
    }

    @PostMapping("/{id}/clear")
    @PreAuthorize("@perm.has('CASH_SETTLEMENT_BANK_DEPOSIT')")
    public ResponseEntity<ClearInstrumentResponse> clearInstrument(
            @PathVariable Long id,
            @Valid @RequestBody ClearInstrumentRequest request) {
        return ResponseEntity.ok(instrumentService.clearInstrument(id, request));
    }

    @PostMapping("/{id}/bounce")
    @PreAuthorize("@perm.has('CASH_SETTLEMENT_BANK_DEPOSIT')")
    public ResponseEntity<PaymentInstrumentSummaryDto> bounceInstrument(
            @PathVariable Long id,
            @Valid @RequestBody BounceInstrumentRequest request) {
        return ResponseEntity.ok(instrumentService.bounceInstrument(id, request));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("@perm.hasAny('FEE_COLLECT', 'CASH_SETTLEMENT_CREATE', 'CASH_SETTLEMENT_BANK_DEPOSIT', 'CASH_SETTLEMENT_OVERRIDE')")
    public ResponseEntity<PaymentInstrumentSummaryDto> cancelInstrument(
            @PathVariable Long id,
            @Valid @RequestBody CancelInstrumentRequest request) {
        return ResponseEntity.ok(instrumentService.cancelOrReturnInstrument(id, request));
    }
}
