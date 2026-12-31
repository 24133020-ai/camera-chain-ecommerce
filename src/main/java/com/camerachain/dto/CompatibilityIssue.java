package com.camerachain.dto;

public record CompatibilityIssue(
        String level, // OK, WARNING, ERROR
        String category,
        String message,
        Long suggestedProductId,
        String suggestedProductName
) {
    public CompatibilityIssue(String level, String category, String message) {
        this(level, category, message, null, null);
    }
}
