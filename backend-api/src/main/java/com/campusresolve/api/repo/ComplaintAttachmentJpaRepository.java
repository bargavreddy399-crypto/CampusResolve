package com.campusresolve.api.repo;

import com.campusresolve.api.model.ComplaintAttachmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ComplaintAttachmentJpaRepository extends JpaRepository<ComplaintAttachmentEntity, String> {
    List<ComplaintAttachmentEntity> findByComplaintIdOrderByUploadedAtDesc(String complaintId);
}
