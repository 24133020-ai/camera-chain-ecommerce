package com.camerachain.dto;

import java.math.BigDecimal;
import java.util.List;

public record GearCompatibilityResult(
        String overallStatus, // OK, WARNING, ERROR
        int score,
        BigDecimal totalPrice,
        int totalWeightGram,
        List<CompatibilityIssue> issues,
        List<String> recommendations,
        String purposeSummary
) {
}
