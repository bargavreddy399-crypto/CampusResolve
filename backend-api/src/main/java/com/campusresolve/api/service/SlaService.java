package com.campusresolve.api.service;

import com.campusresolve.api.dto.ApiDtos.SlaConfigDto;
import com.campusresolve.api.model.ComplaintEntity;
import com.campusresolve.api.model.SlaConfigEntity;
import com.campusresolve.api.repo.SlaConfigJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Set;

/**
 * Configurable SLA deadline calculation and overdue complaint detection.
 */
@Service
public class SlaService {

    public static final DateTimeFormatter ISO_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final Set<String> TERMINAL_STATUSES = Set.of("Resolved", "Closed");

    private final SlaConfigJpaRepository slaRepo;

    public SlaService(SlaConfigJpaRepository slaRepo) {
        this.slaRepo = slaRepo;
    }

    public int getDeadlineHours(String priority) {
        String norm = normalizePriority(priority);
        return slaRepo.findById(norm)
                .map(SlaConfigEntity::getDeadlineHours)
                .orElseGet(() -> defaultHours(norm));
    }

    public String computeDueAt(String fromTimestamp, String priority) {
        LocalDateTime base;
        try {
            base = (fromTimestamp == null || fromTimestamp.isBlank())
                    ? LocalDateTime.now()
                    : LocalDateTime.parse(fromTimestamp);
        } catch (DateTimeParseException ex) {
            base = LocalDateTime.now();
        }
        return base.plusHours(getDeadlineHours(priority)).format(ISO_FMT);
    }

    public boolean isOverdue(ComplaintEntity complaint) {
        if (complaint == null || complaint.getDueAt() == null || complaint.getDueAt().isBlank()) {
            return false;
        }
        if (TERMINAL_STATUSES.contains(complaint.getStatus())) {
            return false;
        }
        try {
            LocalDateTime due = LocalDateTime.parse(complaint.getDueAt());
            return LocalDateTime.now().isAfter(due);
        } catch (DateTimeParseException ex) {
            return false;
        }
    }

    public SlaConfigDto getConfig() {
        return new SlaConfigDto(
                getDeadlineHours("High"),
                getDeadlineHours("Medium"),
                getDeadlineHours("Low")
        );
    }

    @Transactional
    public SlaConfigDto updateConfig(SlaConfigDto dto, String adminUserId) {
        String now = LocalDateTime.now().format(ISO_FMT);
        slaRepo.save(new SlaConfigEntity("High", dto.highHours(), now, adminUserId));
        slaRepo.save(new SlaConfigEntity("Medium", dto.mediumHours(), now, adminUserId));
        slaRepo.save(new SlaConfigEntity("Low", dto.lowHours(), now, adminUserId));
        return getConfig();
    }

    private String normalizePriority(String priority) {
        if ("High".equalsIgnoreCase(priority)) return "High";
        if ("Medium".equalsIgnoreCase(priority)) return "Medium";
        return "Low";
    }

    private int defaultHours(String priority) {
        return switch (priority) {
            case "High" -> 24;
            case "Medium" -> 72;
            default -> 168;
        };
    }
}
