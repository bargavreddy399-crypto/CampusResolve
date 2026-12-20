package com.campusresolve.api.controller;

import com.campusresolve.api.dto.ApiDtos.AnalyticsDto;
import com.campusresolve.api.dto.ApiDtos.SlaConfigDto;
import com.campusresolve.api.security.UserPrincipal;
import com.campusresolve.api.service.ComplaintWorkflowService;
import com.campusresolve.api.service.SlaService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AnalyticsController {

    private final ComplaintWorkflowService workflowService;
    private final SlaService slaService;

    public AnalyticsController(ComplaintWorkflowService workflowService, SlaService slaService) {
        this.workflowService = workflowService;
        this.slaService = slaService;
    }

    @GetMapping("/analytics/summary")
    @PreAuthorize("hasRole('ADMIN')")
    public AnalyticsDto summary(@AuthenticationPrincipal UserPrincipal principal) {
        return workflowService.computeAnalytics(principal);
    }

    @GetMapping("/settings/sla")
    public SlaConfigDto getSla() {
        return slaService.getConfig();
    }

    @PutMapping("/settings/sla")
    @PreAuthorize("hasRole('ADMIN')")
    public SlaConfigDto updateSla(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody SlaConfigDto dto
    ) {
        return slaService.updateConfig(dto, principal.userId());
    }
}
