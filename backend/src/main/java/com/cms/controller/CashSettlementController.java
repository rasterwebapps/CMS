package com.cms.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cms.dto.CashSettlementDtos.*;
import com.cms.service.CashSettlementService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/finance/cash-settlements")
public class CashSettlementController {

    private final CashSettlementService cashSettlementService;

    public CashSettlementController(CashSettlementService cashSettlementService) {
        this.cashSettlementService = cashSettlementService;
    }

    @GetMapping("/my-status")
    @PreAuthorize("@perm.hasAny('CASH_SETTLEMENT_VIEW','CASH_SETTLEMENT_CREATE','FEE_COLLECT','STUDENT_FEE_MANAGE')")
    public ResponseEntity<CollectorStatusResponse> getMyStatus() {
        return ResponseEntity.ok(cashSettlementService.getMyStatus());
    }

    @GetMapping("/collectors/unsettled")
    @PreAuthorize("@perm.hasAny('CASH_SETTLEMENT_ACKNOWLEDGE','CASH_SETTLEMENT_OVERRIDE')")
    public ResponseEntity<List<CollectorUnsettledSummaryDto>> getUnsettledCollectors() {
        return ResponseEntity.ok(cashSettlementService.getUnsettledCollectorsSummary());
    }

    @GetMapping("/batches")
    @PreAuthorize("@perm.hasAny('CASH_SETTLEMENT_VIEW','CASH_SETTLEMENT_CREATE','CASH_SETTLEMENT_ACKNOWLEDGE','CASH_SETTLEMENT_BANK_DEPOSIT')")
    public ResponseEntity<List<SettlementBatchSummaryDto>> listBatches(
            @RequestParam(defaultValue = "false") boolean mineOnly,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(cashSettlementService.listBatches(mineOnly, status));
    }

    @GetMapping("/batches/{id}")
    @PreAuthorize("@perm.hasAny('CASH_SETTLEMENT_VIEW','CASH_SETTLEMENT_CREATE','CASH_SETTLEMENT_ACKNOWLEDGE','CASH_SETTLEMENT_BANK_DEPOSIT')")
    public ResponseEntity<SettlementBatchDetailDto> getBatchDetail(@PathVariable Long id) {
        return ResponseEntity.ok(cashSettlementService.getBatchDetail(id));
    }

    @PostMapping("/batches")
    @PreAuthorize("@perm.has('CASH_SETTLEMENT_CREATE')")
    public ResponseEntity<SettlementBatchDetailDto> createBatch(@Valid @RequestBody CreateSettlementBatchRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cashSettlementService.createSettlementBatch(request));
    }

    @PostMapping("/batches/{id}/courier-pickup")
    @PreAuthorize("@perm.has('CASH_SETTLEMENT_CREATE')")
    public ResponseEntity<SettlementBatchDetailDto> recordCourierPickup(
            @PathVariable Long id,
            @Valid @RequestBody CourierPickupRequest request) {
        return ResponseEntity.ok(cashSettlementService.recordCourierPickup(id, request));
    }

    @PostMapping("/batches/{id}/acknowledge")
    @PreAuthorize("@perm.has('CASH_SETTLEMENT_ACKNOWLEDGE')")
    public ResponseEntity<SettlementBatchDetailDto> acknowledgeBatch(
            @PathVariable Long id,
            @RequestBody(required = false) AcknowledgeSettlementRequest request) {
        return ResponseEntity.ok(cashSettlementService.acknowledgeBatch(
            id, request != null ? request : new AcknowledgeSettlementRequest(null, null)));
    }

    @PostMapping("/batches/{id}/reject")
    @PreAuthorize("@perm.has('CASH_SETTLEMENT_ACKNOWLEDGE')")
    public ResponseEntity<SettlementBatchDetailDto> rejectBatch(
            @PathVariable Long id,
            @Valid @RequestBody RejectSettlementRequest request) {
        return ResponseEntity.ok(cashSettlementService.rejectBatch(id, request));
    }

    @GetMapping("/bank-deposits")
    @PreAuthorize("@perm.hasAny('CASH_SETTLEMENT_VIEW','CASH_SETTLEMENT_BANK_DEPOSIT','CASH_SETTLEMENT_ACKNOWLEDGE')")
    public ResponseEntity<List<BankDepositSummaryDto>> listBankDeposits() {
        return ResponseEntity.ok(cashSettlementService.listBankDeposits());
    }

    @PostMapping("/bank-deposits")
    @PreAuthorize("@perm.has('CASH_SETTLEMENT_BANK_DEPOSIT')")
    public ResponseEntity<BankDepositSummaryDto> recordBankDeposit(@Valid @RequestBody CreateBankDepositRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cashSettlementService.recordBankDeposit(request));
    }

    @PostMapping("/bank-deposits/instruments")
    @PreAuthorize("@perm.has('CASH_SETTLEMENT_BANK_DEPOSIT')")
    public ResponseEntity<BankDepositSummaryDto> recordInstrumentBankDeposit(
            @Valid @RequestBody CreateInstrumentBankDepositRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cashSettlementService.recordInstrumentBankDeposit(request));
    }

    @GetMapping("/instruments")
    @PreAuthorize("@perm.hasAny('CASH_SETTLEMENT_VIEW','CASH_SETTLEMENT_CREATE','CASH_SETTLEMENT_ACKNOWLEDGE','CASH_SETTLEMENT_BANK_DEPOSIT')")
    public ResponseEntity<List<InstrumentDto>> searchInstruments(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "false") boolean mineOnly) {
        return ResponseEntity.ok(cashSettlementService.searchInstruments(search, status, mineOnly));
    }

    @PostMapping("/instruments/{id}/clear")
    @PreAuthorize("@perm.has('CASH_SETTLEMENT_BANK_DEPOSIT')")
    public ResponseEntity<InstrumentDto> markInstrumentCleared(
            @PathVariable Long id,
            @Valid @RequestBody ClearInstrumentRequest request) {
        return ResponseEntity.ok(cashSettlementService.markInstrumentCleared(id, request));
    }

    @PostMapping("/instruments/{id}/bounce")
    @PreAuthorize("@perm.hasAny('CASH_SETTLEMENT_BANK_DEPOSIT','FEE_REFUND_APPROVE')")
    public ResponseEntity<InstrumentDto> markInstrumentBounced(
            @PathVariable Long id,
            @Valid @RequestBody BounceInstrumentRequest request) {
        return ResponseEntity.ok(cashSettlementService.markInstrumentBounced(id, request));
    }

    @GetMapping("/handovers/eligible-receivers")
    @PreAuthorize("@perm.has('CASH_SETTLEMENT_CREATE')")
    public ResponseEntity<List<EligibleReceiverDto>> getEligibleReceivers() {
        return ResponseEntity.ok(cashSettlementService.getEligibleHandoverReceivers());
    }

    @GetMapping("/handovers/mine")
    @PreAuthorize("@perm.hasAny('CASH_SETTLEMENT_VIEW','CASH_SETTLEMENT_CREATE')")
    public ResponseEntity<List<DrawerHandoverDto>> getMyHandovers() {
        return ResponseEntity.ok(cashSettlementService.getMyHandovers());
    }

    @PostMapping("/handovers")
    @PreAuthorize("@perm.has('CASH_SETTLEMENT_CREATE')")
    public ResponseEntity<DrawerHandoverDto> initiateHandover(@Valid @RequestBody CreateDrawerHandoverRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cashSettlementService.initiateDrawerHandover(request));
    }

    @PostMapping("/handovers/{id}/accept")
    @PreAuthorize("@perm.hasAny('CASH_SETTLEMENT_CREATE','CASH_SETTLEMENT_OVERRIDE')")
    public ResponseEntity<DrawerHandoverDto> acceptHandover(
            @PathVariable Long id,
            @RequestBody(required = false) RespondDrawerHandoverRequest request) {
        return ResponseEntity.ok(cashSettlementService.acceptDrawerHandover(id, request));
    }

    @PostMapping("/handovers/{id}/reject")
    @PreAuthorize("@perm.hasAny('CASH_SETTLEMENT_CREATE','CASH_SETTLEMENT_OVERRIDE')")
    public ResponseEntity<DrawerHandoverDto> rejectHandover(
            @PathVariable Long id,
            @RequestBody(required = false) RespondDrawerHandoverRequest request) {
        return ResponseEntity.ok(cashSettlementService.rejectOrCancelDrawerHandover(id, false, request));
    }

    @PostMapping("/handovers/{id}/cancel")
    @PreAuthorize("@perm.has('CASH_SETTLEMENT_CREATE')")
    public ResponseEntity<DrawerHandoverDto> cancelHandover(
            @PathVariable Long id,
            @RequestBody(required = false) RespondDrawerHandoverRequest request) {
        return ResponseEntity.ok(cashSettlementService.rejectOrCancelDrawerHandover(id, true, request));
    }

    @GetMapping("/override-config")
    @PreAuthorize("@perm.hasAny('CASH_SETTLEMENT_OVERRIDE','CASH_SETTLEMENT_ACKNOWLEDGE')")
    public ResponseEntity<OverrideConfigDto> getOverrideConfig() {
        return ResponseEntity.ok(cashSettlementService.getOverrideConfig());
    }

    @GetMapping("/overrides")
    @PreAuthorize("@perm.hasAny('CASH_SETTLEMENT_OVERRIDE','CASH_SETTLEMENT_ACKNOWLEDGE')")
    public ResponseEntity<List<ActiveOverrideInfo>> listOverrides() {
        return ResponseEntity.ok(cashSettlementService.listOverrides());
    }

    @PostMapping("/overrides")
    @PreAuthorize("@perm.has('CASH_SETTLEMENT_OVERRIDE')")
    public ResponseEntity<ActiveOverrideInfo> grantOverride(@Valid @RequestBody GrantOverrideRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cashSettlementService.grantOverride(request));
    }

    @PostMapping("/overrides/{id}/revoke")
    @PreAuthorize("@perm.has('CASH_SETTLEMENT_OVERRIDE')")
    public ResponseEntity<ActiveOverrideInfo> revokeOverride(
            @PathVariable Long id,
            @Valid @RequestBody RevokeOverrideRequest request) {
        return ResponseEntity.ok(cashSettlementService.revokeOverride(id, request));
    }
}
