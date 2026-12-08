package com.cms.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cms.dto.FeeDemandDto;
import com.cms.model.enums.DemandStatus;
import com.cms.service.FeeDemandService;

@RestController
@RequestMapping("/fee-demands")
public class FeeDemandController {

    private final FeeDemandService feeDemandService;

    public FeeDemandController(FeeDemandService feeDemandService) {
        this.feeDemandService = feeDemandService;
    }

    @GetMapping
    @PreAuthorize("@perm.hasAny('STUDENT_FEE_VIEW', 'STUDENT_FEE_MANAGE', 'FEE_COLLECT')")
    public ResponseEntity<List<FeeDemandDto>> getDemands(
            @RequestParam(required = false) Long termInstanceId,
            @RequestParam(required = false) Long enrollmentId,
            @RequestParam(required = false) DemandStatus status) {
        if (enrollmentId != null) {
            return ResponseEntity.ok(List.of(feeDemandService.getDemandByEnrollment(enrollmentId)));
        }
        if (termInstanceId != null) {
            if (status != null) {
                return ResponseEntity.ok(
                    feeDemandService.getDemandsByTermInstanceAndStatus(termInstanceId, status));
            }
            return ResponseEntity.ok(feeDemandService.getDemandsByTermInstance(termInstanceId));
        }
        return ResponseEntity.badRequest().build();
    }

    @GetMapping("/{id}")
    @PreAuthorize("@perm.hasAny('STUDENT_FEE_VIEW', 'STUDENT_FEE_MANAGE', 'FEE_COLLECT')")
    public ResponseEntity<FeeDemandDto> getById(@PathVariable Long id) {
        return ResponseEntity.ok(feeDemandService.getById(id));
    }

    @PostMapping("/generate")
    @PreAuthorize("@perm.has('STUDENT_FEE_MANAGE')")
    public ResponseEntity<GenerateDemandsResponse> generateDemands(
            @RequestParam Long termInstanceId) {
        FeeDemandService.GenerateResult result =
            feeDemandService.generateDemandsForTermInstance(termInstanceId);
        return ResponseEntity.status(HttpStatus.OK).body(
            new GenerateDemandsResponse(result.demandsCreated(), result.yearlySkipped()));
    }

    /** Response wrapper including count of yearly-pattern students skipped on EVEN terms. */
    public record GenerateDemandsResponse(int demandsCreated, int yearlySkipped) {}
}
