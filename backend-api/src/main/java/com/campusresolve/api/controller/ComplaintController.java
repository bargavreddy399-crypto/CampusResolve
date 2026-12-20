package com.campusresolve.api.controller;

import com.campusresolve.api.dto.ApiDtos.*;
import com.campusresolve.api.security.UserPrincipal;
import com.campusresolve.api.service.ComplaintWorkflowService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/complaints")
public class ComplaintController {

    private final ComplaintWorkflowService workflowService;

    public ComplaintController(ComplaintWorkflowService workflowService) {
        this.workflowService = workflowService;
    }

    @PostMapping
    public ResponseEntity<ComplaintDto> create(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateComplaintRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(workflowService.createComplaint(principal, req));
    }

    @GetMapping
    public List<ComplaintDto> list(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false, defaultValue = "") String q,
            @RequestParam(required = false, defaultValue = "All") String category,
            @RequestParam(required = false, defaultValue = "All") String priority,
            @RequestParam(required = false, defaultValue = "All") String status,
            @RequestParam(required = false, defaultValue = "false") boolean overdueOnly
    ) {
        return workflowService.listVisible(principal, q, category, priority, status, overdueOnly);
    }

    @GetMapping("/export.csv")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> exportCsv(@AuthenticationPrincipal UserPrincipal principal) {
        String csv = workflowService.exportCsv(principal);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=campusresolve-complaints.csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(csv);
    }

    @GetMapping("/{id}")
    public ComplaintDetailDto getDetail(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String id
    ) {
        return workflowService.getDetail(principal, id);
    }

    @PostMapping("/{id}/review")
    @PreAuthorize("hasRole('ADMIN')")
    public ComplaintDto review(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String id,
            @Valid @RequestBody ReviewComplaintRequest req
    ) {
        return workflowService.reviewComplaint(principal, id, req);
    }

    @PostMapping("/{id}/assign")
    @PreAuthorize("hasRole('ADMIN')")
    public ComplaintDto assign(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String id,
            @Valid @RequestBody AssignStaffRequest req
    ) {
        return workflowService.assignStaff(principal, id, req);
    }

    @PostMapping("/{id}/status")
    public ComplaintDto updateStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String id,
            @Valid @RequestBody UpdateStatusRequest req
    ) {
        return workflowService.updateStatus(principal, id, req);
    }

    @PostMapping("/{id}/confirm")
    public ComplaintDto confirm(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String id
    ) {
        return workflowService.confirmResolution(principal, id);
    }

    @PostMapping("/{id}/reopen")
    public ComplaintDto reopen(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String id,
            @Valid @RequestBody ReopenRequest req
    ) {
        return workflowService.reopenComplaint(principal, id, req);
    }
}
