package com.campusresolve.service;

import com.campusresolve.model.AnalysisResult;
import com.campusresolve.model.Complaint;
import com.campusresolve.model.PythonHealthStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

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
 * Documented subprocess JSON bridge between Java desktop UI and python/cli.py.
 * Validates inputs/outputs, handles missing Python, timeouts, and non-zero exits cleanly.
 */
public class PythonAnalyzerService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final Path cliScriptPath;

    public PythonAnalyzerService() {
        this(resolveDefaultCliPath());
    }

    public PythonAnalyzerService(Path cliScriptPath) {
        this.cliScriptPath = cliScriptPath;
    }

    private static Path resolveDefaultCliPath() {
        Path direct = Path.of("python", "cli.py");
        if (Files.exists(direct)) {
            return direct.toAbsolutePath();
        }
        return Path.of(System.getProperty("user.dir"), "python", "cli.py").toAbsolutePath();
    }

    public Path getCliScriptPath() {
        return cliScriptPath;
    }

    public PythonHealthStatus checkHealth(String pythonExecutable, int timeoutSeconds) {
        String exe = sanitizeExecutable(pythonExecutable);
        if (!Files.exists(cliScriptPath)) {
            return new PythonHealthStatus(
                    false, exe, null, false, null,
                    "Python analyzer script not found at: " + cliScriptPath
            );
        }

        List<String> command = List.of(exe, cliScriptPath.toString(), "--action", "health");
        try {
            ProcessResponse resp = execute(command, null, Math.max(5, timeoutSeconds));
            if (resp.timedOut) {
                return new PythonHealthStatus(false, exe, null, false, null,
                        "Python health check timed out after " + timeoutSeconds + " seconds.");
            }
            if (resp.stdout.isBlank()) {
                return new PythonHealthStatus(false, exe, null, false, null,
                        "Python returned empty output. stderr: " + resp.stderr.trim());
            }
            JsonNode root = MAPPER.readTree(resp.stdout);
            if (!root.path("ok").asBoolean(false)) {
                return new PythonHealthStatus(false, exe, null, false, null,
                        root.path("error").asText("Python health check returned an error."));
            }
            String pyVer = root.path("python_version").asText("unknown");
            boolean skAvail = root.path("sklearn_available").asBoolean(false);
            String skVer = root.path("sklearn_version").isNull() ? "not installed" : root.path("sklearn_version").asText("unknown");
            String msg = skAvail
                    ? "Connected! Python " + pyVer + " + scikit-learn " + skVer + " ready."
                    : "Python " + pyVer + " connected (built-in pure-Python TF-IDF fallback active; scikit-learn unavailable or blocked by OS policy).";
            return new PythonHealthStatus(true, exe, pyVer, skAvail, skVer, msg);
        } catch (IOException ex) {
            return new PythonHealthStatus(false, exe, null, false, null,
                    "Could not start Python ('" + exe + "'): " + ex.getMessage());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new PythonHealthStatus(false, exe, null, false, null, "Python health check was interrupted.");
        }
    }

    public AnalysisResult analyze(
            String pythonExecutable,
            int timeoutSeconds,
            String title,
            String description,
            String building,
            String location,
            double similarityThreshold,
            String excludeId,
            List<Complaint> existingComplaints
    ) throws AnalysisException {
        String exe = sanitizeExecutable(pythonExecutable);
        if (!Files.exists(cliScriptPath)) {
            throw new AnalysisException("Python analyzer script not found: " + cliScriptPath);
        }

        double clampedThreshold = Math.max(0.05, Math.min(0.99, similarityThreshold));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", title == null ? "" : title.trim());
        payload.put("description", description == null ? "" : description.trim());
        payload.put("building", building == null ? "" : building.trim());
        payload.put("location", location == null ? "" : location.trim());
        payload.put("similarity_threshold", clampedThreshold);
        if (excludeId != null && !excludeId.isBlank()) {
            payload.put("exclude_id", excludeId.trim());
        }

        List<Map<String, Object>> serializedExisting = new ArrayList<>();
        if (existingComplaints != null) {
            for (Complaint c : existingComplaints) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", c.getId());
                item.put("title", c.getTitle());
                item.put("description", c.getDescription());
                item.put("building", c.getBuilding());
                item.put("location", c.getLocation());
                item.put("category", c.getCategory());
                item.put("status", c.getStatus());
                serializedExisting.add(item);
            }
        }
        payload.put("existing_complaints", serializedExisting);

        String requestJson;
        try {
            requestJson = MAPPER.writeValueAsString(payload);
        } catch (IOException ex) {
            throw new AnalysisException("Failed to serialize analysis request JSON.", ex);
        }

        List<String> command = List.of(exe, cliScriptPath.toString(), "--action", "analyze");
        ProcessResponse resp;
        try {
            resp = execute(command, requestJson, Math.max(5, timeoutSeconds));
        } catch (IOException ex) {
            throw new AnalysisException("Could not execute Python ('" + exe + "'). Check Settings → Python executable path.", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AnalysisException("Analysis was interrupted.", ex);
        }

        if (resp.timedOut) {
            throw new AnalysisException("Python analysis timed out after " + timeoutSeconds + " seconds.");
        }

        if (resp.stdout.isBlank()) {
            String errDetail = resp.stderr.isBlank() ? "exit code " + resp.exitCode : resp.stderr.trim();
            throw new AnalysisException("Python analyzer returned empty output (" + errDetail + ").");
        }

        try {
            JsonNode root = MAPPER.readTree(resp.stdout);
            if (!root.path("ok").asBoolean(false)) {
                String errorMsg = root.path("error").asText("Unknown Python analysis error.");
                throw new AnalysisException("Analysis error: " + errorMsg);
            }
            JsonNode resultNode = root.get("result");
            if (resultNode == null || !resultNode.isObject()) {
                throw new AnalysisException("Malformed Python response: missing 'result' object.");
            }

            AnalysisResult parsed = MAPPER.treeToValue(resultNode, AnalysisResult.class);
            validateResult(parsed);
            return parsed;
        } catch (IOException ex) {
            throw new AnalysisException("Invalid JSON received from Python analyzer: " + ex.getMessage(), ex);
        }
    }

    private void validateResult(AnalysisResult result) throws AnalysisException {
        if (result == null) {
            throw new AnalysisException("Analyzer returned null result.");
        }
        if (result.getPredictedCategory() == null || !Complaint.CATEGORIES.contains(result.getPredictedCategory())) {
            result.setPredictedCategory("Other");
        }
        String prio = result.getSuggestedPriority();
        if (prio == null || (!prio.equals("High") && !prio.equals("Medium") && !prio.equals("Low"))) {
            result.setSuggestedPriority("Low");
        }
        result.setRequiresHumanReview(true);
    }

    private ProcessResponse execute(List<String> command, String stdinData, int timeoutSeconds)
            throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.environment().put("PYTHONIOENCODING", "utf-8");
        Process process = pb.start();

        if (stdinData != null) {
            try (BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8))) {
                writer.write(stdinData);
                writer.flush();
            } catch (IOException ignored) {
                // Process may have exited early; stderr will explain why.
            }
        } else {
            process.getOutputStream().close();
        }

        StringBuilder stdoutBuf = new StringBuilder();
        StringBuilder stderrBuf = new StringBuilder();
        Thread outThread = new Thread(() -> readStream(process.getInputStream(), stdoutBuf), "py-stdout");
        Thread errThread = new Thread(() -> readStream(process.getErrorStream(), stderrBuf), "py-stderr");
        outThread.start();
        errThread.start();

        boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            outThread.join(1000);
            errThread.join(1000);
            return new ProcessResponse(-1, true, stdoutBuf.toString(), stderrBuf.toString());
        }

        outThread.join(2000);
        errThread.join(2000);
        return new ProcessResponse(process.exitValue(), false, stdoutBuf.toString(), stderrBuf.toString());
    }

    private static void readStream(InputStream stream, StringBuilder target) {
        try {
            target.append(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // Stream closed
        }
    }

    private static String sanitizeExecutable(String raw) {
        return (raw == null || raw.isBlank()) ? "python" : raw.trim();
    }

    private record ProcessResponse(int exitCode, boolean timedOut, String stdout, String stderr) {}

    public static class AnalysisException extends Exception {
        public AnalysisException(String message) {
            super(message);
        }

        public AnalysisException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
