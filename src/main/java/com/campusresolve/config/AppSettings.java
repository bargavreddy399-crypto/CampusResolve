package com.campusresolve.config;

/**
 * User-configurable application settings stored in the database app_settings table.
 */
public class AppSettings {

    public static final String KEY_PYTHON_PATH = "python_executable";
    public static final String KEY_SIMILARITY_THRESHOLD = "similarity_threshold";
    public static final String KEY_TIMEOUT_SECONDS = "analysis_timeout_seconds";

    private String pythonExecutable;
    private double similarityThreshold;
    private int analysisTimeoutSeconds;

    public AppSettings() {
        this.pythonExecutable = detectDefaultPython();
        this.similarityThreshold = 0.45;
        this.analysisTimeoutSeconds = 20;
    }

    public AppSettings(String pythonExecutable, double similarityThreshold, int analysisTimeoutSeconds) {
        this.pythonExecutable = (pythonExecutable == null || pythonExecutable.isBlank())
                ? detectDefaultPython()
                : pythonExecutable.trim();
        this.similarityThreshold = clampThreshold(similarityThreshold);
        this.analysisTimeoutSeconds = Math.max(5, Math.min(120, analysisTimeoutSeconds));
    }

    public static String detectDefaultPython() {
        String envPython = System.getenv("CAMPUSRESOLVE_PYTHON_PATH");
        if (envPython != null && !envPython.isBlank()) {
            return envPython.trim();
        }
        return "python";
    }

    public static double clampThreshold(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return 0.45;
        }
        return Math.max(0.05, Math.min(0.99, value));
    }

    public String getPythonExecutable() {
        return pythonExecutable;
    }

    public void setPythonExecutable(String pythonExecutable) {
        this.pythonExecutable = (pythonExecutable == null || pythonExecutable.isBlank())
                ? detectDefaultPython()
                : pythonExecutable.trim();
    }

    public double getSimilarityThreshold() {
        return similarityThreshold;
    }

    public void setSimilarityThreshold(double similarityThreshold) {
        this.similarityThreshold = clampThreshold(similarityThreshold);
    }

    public int getAnalysisTimeoutSeconds() {
        return analysisTimeoutSeconds;
    }

    public void setAnalysisTimeoutSeconds(int analysisTimeoutSeconds) {
        this.analysisTimeoutSeconds = Math.max(5, Math.min(120, analysisTimeoutSeconds));
    }
}
