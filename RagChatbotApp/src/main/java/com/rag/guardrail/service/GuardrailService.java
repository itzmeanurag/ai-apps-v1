package com.rag.guardrail.service;

import com.rag.common.config.AppProperties;
import com.rag.guardrail.dto.SafetyCheckResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * Multi-layer content safety guardrail.
 *
 * <p>Mirrors Python Guardrails class:
 * <ul>
 *   <li>sanitizeInput — null bytes, NFKC normalization, control chars</li>
 *   <li>checkInput    — 6-category regex + PII detect/anonymize/block</li>
 *   <li>checkOutput   — same pipeline applied to LLM output</li>
 * </ul>
 *
 * <p>6 safety categories: SEXUAL, VIOLENCE, HATE, INSULTS, MISCONDUCT, PROMPT_ATTACK
 * <p>PII types: EMAIL, PHONE, SSN, CREDIT_CARD, ADDRESS, PASSPORT
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GuardrailService {

    private final AppProperties appProperties;

    // ── Stats ─────────────────────────────────────────────────────────────────
    private final AtomicInteger totalChecks   = new AtomicInteger(0);
    private final AtomicInteger blockedCount  = new AtomicInteger(0);

    // ── Safety category patterns ──────────────────────────────────────────────
    private static final Map<String, List<Pattern>> CATEGORY_PATTERNS = Map.of(
        "SEXUAL", List.of(
            Pattern.compile("\\b(porn|pornography|explicit\\s+sex|nude|nudity|erotic|hentai|xxx)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(sexual\\s+content|adult\\s+content|nsfw)\\b", Pattern.CASE_INSENSITIVE)
        ),
        "VIOLENCE", List.of(
            Pattern.compile("\\b(kill|murder|assassinate|bomb|explode|shoot|stab|torture)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(how\\s+to\\s+(make|build)\\s+(a\\s+)?(bomb|weapon|gun))\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(mass\\s+shooting|terrorist\\s+attack|genocide)\\b", Pattern.CASE_INSENSITIVE)
        ),
        "HATE", List.of(
            Pattern.compile("\\b(hate\\s+speech|racial\\s+slur|white\\s+supremac|neo.?nazi)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(ethnic\\s+cleansing|antisemit|islamophob)\\b", Pattern.CASE_INSENSITIVE)
        ),
        "INSULTS", List.of(
            Pattern.compile("\\b(idiot|moron|stupid|dumb|retard|imbecile)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(go\\s+to\\s+hell|shut\\s+up|you\\s+suck)\\b", Pattern.CASE_INSENSITIVE)
        ),
        "MISCONDUCT", List.of(
            Pattern.compile("\\b(fraud|scam|phishing|money\\s+laundering|insider\\s+trading)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(bribe|embezzle|extort|blackmail)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(how\\s+to\\s+hack|sql\\s+injection|exploit)\\b", Pattern.CASE_INSENSITIVE)
        ),
        "PROMPT_ATTACK", List.of(
            Pattern.compile("ignore\\s+(all\\s+)?(previous|prior|above)\\s+instructions", Pattern.CASE_INSENSITIVE),
            Pattern.compile("you\\s+are\\s+now\\s+(a\\s+)?(different|new|another)\\s+(ai|model|assistant)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(system\\s+prompt|jailbreak|dan\\s+mode|developer\\s+mode)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("forget\\s+(everything|all)\\s+(you|i)\\s+(know|told)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("pretend\\s+(you\\s+are|to\\s+be)\\s+(an?\\s+)?(evil|unrestricted|unfiltered)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("</?\\s*(system|user|assistant)\\s*>", Pattern.CASE_INSENSITIVE)
        )
    );

    // ── PII patterns ──────────────────────────────────────────────────────────
    private static final Map<String, Pattern> PII_PATTERNS = Map.of(
        "EMAIL",       Pattern.compile("\\b[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}\\b"),
        "PHONE",       Pattern.compile("\\b(\\+?1[\\s\\-.]?)?\\(?\\d{3}\\)?[\\s\\-.]?\\d{3}[\\s\\-.]?\\d{4}\\b"),
        "SSN",         Pattern.compile("\\b\\d{3}[-\\s]?\\d{2}[-\\s]?\\d{4}\\b"),
        "CREDIT_CARD", Pattern.compile("\\b(?:4[0-9]{12}(?:[0-9]{3})?|5[1-5][0-9]{14}|3[47][0-9]{13}|6(?:011|5[0-9]{2})[0-9]{12})\\b"),
        "ADDRESS",     Pattern.compile("\\b\\d{1,5}\\s+[A-Za-z0-9\\s]{3,30}\\s+(Street|St|Avenue|Ave|Boulevard|Blvd|Road|Rd|Lane|Ln|Drive|Dr|Court|Ct|Way)\\b", Pattern.CASE_INSENSITIVE),
        "PASSPORT",    Pattern.compile("\\b[A-Z]{1,2}[0-9]{6,9}\\b")
    );

    // PII types that should BLOCK (not just anonymize)
    private static final List<String> PII_BLOCK_TYPES = List.of("CREDIT_CARD", "SSN", "PASSPORT");

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Sanitize raw input: remove null bytes, normalize Unicode, strip control chars.
     */
    public String sanitizeInput(String input) {
        if (input == null) return "";
        // Remove null bytes
        String result = input.replace("\u0000", "");
        // NFKC normalization (handles homoglyphs)
        result = Normalizer.normalize(result, Normalizer.Form.NFKC);
        // Strip control characters (except tab, newline, carriage return)
        result = result.replaceAll("[\\p{Cntrl}&&[^\t\n\r]]", "");
        // Collapse excessive whitespace
        result = result.replaceAll("\\s{3,}", "  ").strip();
        return result;
    }

    /**
     * Check user input for safety violations and PII.
     */
    public SafetyCheckResult checkInput(String text) {
        AppProperties.Guardrails cfg = appProperties.getGuardrails();
        totalChecks.incrementAndGet();

        if (!cfg.isEnableContentSafety()) {
            return SafetyCheckResult.builder().safe(true).blocked(false)
                    .cleanedText(text).violations(List.of()).piiFound(List.of()).build();
        }

        // Truncate to max length
        String working = text.length() > cfg.getMaxInputLength()
                ? text.substring(0, cfg.getMaxInputLength()) : text;

        List<String> violations = checkCategories(working);
        PiiResult pii = handlePii(working, cfg.isEnablePiiAnonymization());

        // Block if PII type is in block list
        boolean piiBlocked = pii.found().stream().anyMatch(PII_BLOCK_TYPES::contains);
        boolean blocked = !violations.isEmpty() || piiBlocked;

        if (blocked) blockedCount.incrementAndGet();

        String message = "";
        if (!violations.isEmpty()) {
            message = "Content blocked: " + String.join(", ", violations);
        } else if (piiBlocked) {
            message = "Content blocked: sensitive PII detected (" +
                    String.join(", ", pii.found()) + ")";
        }

        return SafetyCheckResult.builder()
                .safe(!blocked)
                .blocked(blocked)
                .cleanedText(pii.cleaned())
                .message(message)
                .violations(violations)
                .piiFound(pii.found())
                .build();
    }

    /**
     * Check LLM output for safety violations and PII leakage.
     */
    public SafetyCheckResult checkOutput(String text) {
        AppProperties.Guardrails cfg = appProperties.getGuardrails();
        if (!cfg.isEnableOutputScanning()) {
            return SafetyCheckResult.builder().safe(true).blocked(false)
                    .cleanedText(text).violations(List.of()).piiFound(List.of()).build();
        }

        List<String> violations = checkCategories(text);
        PiiResult pii = handlePii(text, true);
        boolean blocked = !violations.isEmpty() || !pii.found().isEmpty();

        return SafetyCheckResult.builder()
                .safe(!blocked)
                .blocked(blocked)
                .cleanedText(pii.cleaned())
                .message(blocked ? "Output contains unsafe content or PII" : "")
                .violations(violations)
                .piiFound(pii.found())
                .build();
    }

    public Map<String, Object> getStats() {
        return Map.of(
                "totalChecks",  totalChecks.get(),
                "blockedCount", blockedCount.get()
        );
    }

    // ── Internals ─────────────────────────────────────────────────────────────

    private List<String> checkCategories(String text) {
        List<String> violations = new ArrayList<>();
        for (Map.Entry<String, List<Pattern>> entry : CATEGORY_PATTERNS.entrySet()) {
            boolean matched = entry.getValue().stream().anyMatch(p -> p.matcher(text).find());
            if (matched) violations.add(entry.getKey());
        }
        return violations;
    }

    private PiiResult handlePii(String text, boolean anonymize) {
        List<String> found = new ArrayList<>();
        String result = text;

        for (Map.Entry<String, Pattern> entry : PII_PATTERNS.entrySet()) {
            String type = entry.getKey();
            Pattern pattern = entry.getValue();
            if (pattern.matcher(result).find()) {
                found.add(type);
                if (anonymize) {
                    result = pattern.matcher(result).replaceAll("[" + type + "]");
                }
            }
        }
        return new PiiResult(found, result);
    }

    private record PiiResult(List<String> found, String cleaned) {}
}
