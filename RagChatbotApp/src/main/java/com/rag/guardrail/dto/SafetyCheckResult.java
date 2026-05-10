package com.rag.guardrail.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * Result of a guardrail safety check.
 * Mirrors the Python Guardrails.check_input() return dict.
 */
@Data
@Builder
public class SafetyCheckResult {

    private boolean safe;
    private boolean blocked;
    private String  cleanedText;     // PII-anonymized version of the input
    private String  message;         // Human-readable reason if blocked
    private List<String> violations; // Category names that triggered
    private List<String> piiFound;   // PII types detected
}
