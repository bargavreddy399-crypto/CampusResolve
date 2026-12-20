package com.campusresolve.api.controller;

import com.campusresolve.api.dto.ApiDtos.AttachmentDto;
import com.campusresolve.api.dto.ApiDtos.StorageStatusDto;
import com.campusresolve.api.model.ComplaintAttachmentEntity;
import com.campusresolve.api.repo.ComplaintAttachmentJpaRepository;
import com.campusresolve.api.security.UserPrincipal;
import com.campusresolve.api.service.ComplaintWorkflowService;
import com.campusresolve.api.service.PhotoStorageService;
import com.campusresolve.api.service.SlaService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.NoSuchElementException;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class PhotoController {

    private final PhotoStorageService storageService;
    private final ComplaintWorkflowService workflowService;
    private final ComplaintAttachmentJpaRepository attachmentRepo;

    public PhotoController(
            PhotoStorageService storageService,
            ComplaintWorkflowService workflowService,
            ComplaintAttachmentJpaRepository attachmentRepo
    ) {
        this.storageService = storageService;
        this.workflowService = workflowService;
        this.attachmentRepo = attachmentRepo;
    }

    @GetMapping("/storage/status")
    public StorageStatusDto storageStatus() {
        return storageService.getStatus();
    }

    @PostMapping("/complaints/{id}/photos")
    public ResponseEntity<AttachmentDto> uploadPhoto(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String id,
            @RequestParam("file") MultipartFile file
    ) throws IOException {
        workflowService.requireReadable(principal, id);
        var stored = storageService.store(id, file.getOriginalFilename(), file.getBytes());

        ComplaintAttachmentEntity entity = new ComplaintAttachmentEntity();
        entity.setAttachmentId(UUID.randomUUID().toString());
        entity.setComplaintId(id);
        entity.setStorageProvider(stored.storageProvider());
        entity.setStorageKey(stored.storageKey());
        entity.setOriginalFilename(stored.sanitizedFilename());
        entity.setContentType(stored.contentType());
        entity.setSizeBytes(file.getSize());
        entity.setUploadedByUserId(principal.userId());
        entity.setUploadedAt(LocalDateTime.now().format(SlaService.ISO_FMT));
        attachmentRepo.save(entity);

        return ResponseEntity.status(HttpStatus.CREATED).body(new AttachmentDto(
                entity.getAttachmentId(), entity.getComplaintId(), entity.getOriginalFilename(),
                entity.getContentType(), entity.getSizeBytes(), entity.getStorageProvider(),
                entity.getUploadedByUserId(), entity.getUploadedAt()
        ));
    }

    @GetMapping("/complaints/{id}/photos/{attachmentId}")
    public ResponseEntity<byte[]> downloadPhoto(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String id,
            @PathVariable String attachmentId
    ) throws IOException {
        workflowService.requireReadable(principal, id);
        ComplaintAttachmentEntity att = attachmentRepo.findById(attachmentId)
                .filter(a -> a.getComplaintId().equals(id))
                .orElseThrow(() -> new NoSuchElementException("Attachment not found."));
        byte[] bytes = storageService.load(att.getStorageProvider(), att.getStorageKey());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(att.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + att.getOriginalFilename() + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(bytes);
    }
}
