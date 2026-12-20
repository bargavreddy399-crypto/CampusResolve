package com.campusresolve.api.repo;

import com.campusresolve.api.model.MaintenanceAssignmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MaintenanceAssignmentJpaRepository extends JpaRepository<MaintenanceAssignmentEntity, Long> {
    List<MaintenanceAssignmentEntity> findByComplaintIdOrderByAssignmentIdDesc(String complaintId);
}
