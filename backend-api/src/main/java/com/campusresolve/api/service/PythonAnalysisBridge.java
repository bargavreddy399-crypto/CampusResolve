package com.campusresolve.api.service;

import com.campusresolve.api.model.ComplaintEntity;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Reuses the existing Python analyzer (`python/cli.py` + `python/analyzer.py`)
 * over UTF-8 JSON stdin/stdout with timeout and safe fallback.
 */
@Service
public class PythonAnalysisBridge {

    private static final Logger log = LoggerFactory.getLogger(PythonAnalysisBridge.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final String pythonExe;
    private final String cliPathConfig;
    private final int timeoutSeconds;
    private final double similarityThreshold;

    public PythonAnalysisBridge(
            @Value("${campusresolve.python.executable:python}") String pythonExe,
            @Value("${campusresolve.python.cli-path:../python/cli.py}") String cliPathConfig,
            @Value("${campusresolve.python.timeout-seconds:20}") int timeoutSeconds,
            @Value("${campusresolve.similarity.threshold:0.45}") double similarityThreshold
    ) {
        this.pythonExe = pythonExe;
        this.cliPathConfig = cliPathConfig;
        this.timeoutSeconds = Math.max(5, timeoutSeconds);
        this.similarityThreshold = similarityThreshold;
    }

    public record AnalysisSummary(
            String category,
            String suggestedPriority,
            String priorityReason,
            String duplicateIds,
            double maxSimilarity,
            String engine
    ) {}

    public AnalysisSummary analyze(String title, String description, String building, String location,
                                   List<ComplaintEntity> existing) {
        Path cliPath = resolveCliPath();
        if (cliPath == null) {
            log.warn("python/cli.py not found (configured: {}); using safe manual-review fallback.", cliPathConfig);
            return fallback("Python analyzer script not found; flagged for mandatory admin review.");
        }

        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("title", title == null ? "" : title);
            payload.put("description", description == null ? "" : description);
            payload.put("building", building == null ? "" : building);
            payload.put("location", location == null ? "" : location);
            payload.put("similarity_threshold", similarityThreshold);

            List<Map<String, Object>> candidates = new ArrayList<>();
            for (ComplaintEntity c : existing) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", c.getId());
                m.put("title", c.getTitle());
                m.put("description", c.getDescription());
                m.put("building", c.getBuilding());
                m.put("location", c.getLocation());
                m.put("category", c.getCategory());
                m.put("status", c.getStatus());
                candidates.add(m);
            }
            payload.put("existing_complaints", candidates);

            ProcessBuilder pb = new ProcessBuilder(pythonExe, cliPath.toString(), "--action", "analyze");
            pb.environment().put("PYTHONIOENCODING", "utf-8");
            Process proc = pb.start();

            try (BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(proc.getOutputStream(), StandardCharsets.UTF_8))) {
                bw.write(mapper.writeValueAsString(payload));
                bw.flush();
            } catch (IOException ignored) {
                // child exited early
            }

            StringBuilder out = new StringBuilder();
            StringBuilder err = new StringBuilder();
            Thread tOut = new Thread(() -> drain(proc.getInputStream(), out));
            Thread tErr = new Thread(() -> drain(proc.getErrorStream(), err));
            tOut.start();
            tErr.start();

            boolean ok = proc.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            if (!ok) {
                proc.destroyForcibly();
                tOut.join(1000);
                tErr.join(1000);
                return fallback("Python analysis timed out; flagged for mandatory admin review.");
            }
            tOut.join(2000);
            tErr.join(2000);

            if (out.isEmpty()) {
                log.warn("Python returned empty stdout; stderr={}", err);
                return fallback("Python analyzer returned empty output; admin review required.");
            }

            JsonNode root = mapper.readTree(out.toString());
            if (!root.path("ok").asBoolean(false)) {
                return fallback("Python analyzer error: " + root.path("error").asText("unknown"));
            }
            JsonNode res = root.path("result");
            String cat = res.path("predicted_category").asText("Other");
            String prio = res.path("suggested_priority").asText("Low");
            String reason = res.path("priority_reason").asText("Human review required.");
            String engine = res.path("engine").asText("python");

            List<String> dupList = new ArrayList<>();
            double maxSim = 0.0;
            for (JsonNode d : res.path("potential_duplicates")) {
                dupList.add(d.path("complaint_id").asText());
                maxSim = Math.max(maxSim, d.path("combined_score").asDouble(0.0));
            }
            return new AnalysisSummary(cat, prio, reason, String.join(", ", dupList), Math.round(maxSim * 100.0) / 100.0, engine);
        } catch (Exception ex) {
            log.warn("Python analysis failed: {}", ex.getMessage());
            return fallback("Automated analysis unavailable; flagged for mandatory admin review.");
        }
    }

    private Path resolveCliPath() {
        List<Path> candidates = List.of(
                Path.of(cliPathConfig),
                Path.of("python", "cli.py"),
                Path.of("..", "python", "cli.py")
        );
        for (Path p : candidates) {
            if (Files.exists(p)) {
                return p.toAbsolutePath().normalize();
            }
        }
        return null;
    }

    private AnalysisSummary fallback(String reason) {
        return new AnalysisSummary("Other", "Medium", reason, "", 0.0, "fallback");
    }

    private static void drain(InputStream in, StringBuilder target) {
        try {
            target.append(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // closed
        }
    }
}
