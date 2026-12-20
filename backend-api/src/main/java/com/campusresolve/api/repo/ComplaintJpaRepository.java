package com.campusresolve.api.repo;

import com.campusresolve.api.model.ComplaintEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ComplaintJpaRepository extends JpaRepository<ComplaintEntity, String> {
    List<ComplaintEntity> findAllByOrderBySubmittedAtDescIdDesc();
    List<ComplaintEntity> findBySubmittedByUserIdOrderBySubmittedAtDescIdDesc(String userId);
    List<ComplaintEntity> findByAssignedToUserIdOrderBySubmittedAtDescIdDesc(String userId);
}
