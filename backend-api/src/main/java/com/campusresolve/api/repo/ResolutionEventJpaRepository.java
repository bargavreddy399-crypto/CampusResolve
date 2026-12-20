package com.campusresolve.api.repo;

import com.campusresolve.api.model.ResolutionEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ResolutionEventJpaRepository extends JpaRepository<ResolutionEventEntity, Long> {
    List<ResolutionEventEntity> findByComplaintIdOrderByHistoryIdDesc(String complaintId);
}
