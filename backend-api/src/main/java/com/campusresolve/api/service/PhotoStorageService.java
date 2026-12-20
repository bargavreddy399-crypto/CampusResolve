package com.campusresolve.api.service;

import com.campusresolve.api.dto.ApiDtos.StorageStatusDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Pluggable optional photo evidence storage with strict validation:
 * - Supports modes: disabled | local | supabase
 * - Works cleanly WITHOUT Supabase credentials (falls back gracefully to disabled or local).
 * - Validates extension allowlist, size limit (<= 3 MB), and magic-byte image headers (JPEG/PNG/WebP).
 * - Stores files under random UUID keys (prevents path traversal & filename collisions).
 */
@Service
public class PhotoStorageService {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");

    private final String configuredMode;
    private final Path localDir;
    private final long maxBytes;
    private final String supabaseUrl;
    private final String supabaseServiceKey;
    private final String supabaseBucket;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public PhotoStorageService(
            @Value("${campusresolve.storage.mode:local}") String configuredMode,
            @Value("${campusresolve.storage.local-dir:./data/uploads}") String localDir,
            @Value("${campusresolve.storage.max-bytes:3145728}") long maxBytes,
            @Value("${campusresolve.storage.supabase.url:}") String supabaseUrl,
            @Value("${campusresolve.storage.supabase.service-key:}") String supabaseServiceKey,
            @Value("${campusresolve.storage.supabase.bucket:campusresolve-evidence}") String supabaseBucket
    ) {
        this.configuredMode = configuredMode == null ? "disabled" : configuredMode.trim().toLowerCase(Locale.ROOT);
        this.localDir = Path.of(localDir).toAbsolutePath().normalize();
        this.maxBytes = Math.max(100_000L, maxBytes);
        this.supabaseUrl = supabaseUrl == null ? "" : supabaseUrl.trim().replaceAll("/+$", "");
        this.supabaseServiceKey = supabaseServiceKey == null ? "" : supabaseServiceKey.trim();
        this.supabaseBucket = supabaseBucket == null ? "campusresolve-evidence" : supabaseBucket.trim();
    }

    public String activeProvider() {
        if ("supabase".equals(configuredMode)) {
            return (!supabaseUrl.isEmpty() && !supabaseServiceKey.isEmpty()) ? "supabase" : "disabled";
        }
        if ("local".equals(configuredMode)) {
            return "local";
        }
        return "disabled";
    }

    public StorageStatusDto getStatus() {
        String provider = activeProvider();
        return new StorageStatusDto(!"disabled".equals(provider), provider, maxBytes);
    }

    public record ValidatedUpload(String storageProvider, String storageKey, String sanitizedFilename, String contentType) {}

    public ValidatedUpload store(String complaintId, String originalFilename, byte[] bytes) throws IOException {
        String provider = activeProvider();
        if ("disabled".equals(provider)) {
            throw new IllegalStateException("Photo evidence storage is disabled (no storage configured).");
        }
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Uploaded file is empty.");
        }
        if (bytes.length > maxBytes) {
            throw new IllegalArgumentException("File exceeds maximum allowed size of " + (maxBytes / (1024 * 1024)) + " MB.");
        }

        String safeName = sanitizeFilename(originalFilename);
        String ext = extractExtension(safeName);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new IllegalArgumentException("Only JPG, JPEG, PNG, and WebP images are allowed.");
        }

        String detectedMime = detectImageMimeByMagicBytes(bytes);
        if (detectedMime == null) {
            throw new IllegalArgumentException("File content does not match a valid JPEG, PNG, or WebP image.");
        }

        String key = complaintId + "/" + UUID.randomUUID() + "." + ext;
        if ("supabase".equals(provider)) {
            uploadToSupabase(key, detectedMime, bytes);
        } else {
            Path target = resolveSafeLocalPath(key);
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
        }
        return new ValidatedUpload(provider, key, safeName, detectedMime);
    }

    public byte[] load(String storageProvider, String storageKey) throws IOException {
        if ("supabase".equals(storageProvider)) {
            return downloadFromSupabase(storageKey);
        }
        Path target = resolveSafeLocalPath(storageKey);
        if (!Files.exists(target)) {
            throw new IOException("Attachment file not found.");
        }
        return Files.readAllBytes(target);
    }

    private Path resolveSafeLocalPath(String storageKey) {
        Path resolved = localDir.resolve(storageKey).normalize();
        if (!resolved.startsWith(localDir)) {
            throw new SecurityException("Invalid storage key path.");
        }
        return resolved;
    }

    private void uploadToSupabase(String key, String contentType, byte[] bytes) throws IOException {
        String url = supabaseUrl + "/storage/v1/object/" + supabaseBucket + "/" + key;
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + supabaseServiceKey)
                .header("apikey", supabaseServiceKey)
                .header("Content-Type", contentType)
                .header("x-upsert", "false")
                .POST(HttpRequest.BodyPublishers.ofByteArray(bytes))
                .build();
        try {
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new IOException("Supabase storage upload failed (HTTP " + resp.statusCode() + ").");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException("Supabase upload interrupted.", ex);
        }
    }

    private byte[] downloadFromSupabase(String key) throws IOException {
        String url = supabaseUrl + "/storage/v1/object/authenticated/" + supabaseBucket + "/" + key;
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + supabaseServiceKey)
                .header("apikey", supabaseServiceKey)
                .GET()
                .build();
        try {
            HttpResponse<byte[]> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new IOException("Supabase storage download failed (HTTP " + resp.statusCode() + ").");
            }
            return resp.body();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException("Supabase download interrupted.", ex);
        }
    }

    private String sanitizeFilename(String raw) {
        if (raw == null || raw.isBlank()) return "evidence.jpg";
        String base = raw.replace('\\', '/');
        int slash = base.lastIndexOf('/');
        if (slash >= 0) base = base.substring(slash + 1);
        return base.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private String extractExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) return "";
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * Checks real file header magic bytes rather than trusting the client-supplied Content-Type header.
     */
    public static String detectImageMimeByMagicBytes(byte[] data) {
        if (data.length >= 3
                && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xFF) == 0xD8
                && (data[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (data.length >= 8
                && (data[0] & 0xFF) == 0x89
                && data[1] == 0x50
                && data[2] == 0x4E
                && data[3] == 0x47
                && data[4] == 0x0D
                && data[5] == 0x0A
                && data[6] == 0x1A
                && data[7] == 0x0A) {
            return "image/png";
        }
        if (data.length >= 12
                && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') {
            return "image/webp";
        }
        return null;
    }
}
