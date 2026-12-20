package com.campusresolve.model;

/**
 * Result of testing the Python analysis engine connection from Settings.
 */
public record PythonHealthStatus(
        boolean available,
        String pythonExecutable,
        String pythonVersion,
        boolean sklearnAvailable,
        String sklearnVersion,
        String message
) {}
