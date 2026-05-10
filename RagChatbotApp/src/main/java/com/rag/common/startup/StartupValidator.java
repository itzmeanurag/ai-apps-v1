package com.rag.common.startup;

import com.rag.common.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Startup validator — runs after the application context is fully started.
 * Warns on insecure defaults that must be changed in production.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StartupValidator {

    private static final String DEFAULT_SECRET = "change-me-in-production-must-be-32-chars-minimum";
    private static final String DEV_SECRET     = "dev-secret-key-not-for-production-32ch";

    private final AppProperties appProperties;

    @EventListener(ApplicationReadyEvent.class)
    public void validate() {
        String secret = appProperties.getJwt().getSecret();

        if (DEFAULT_SECRET.equals(secret) || DEV_SECRET.equals(secret)) {
            log.warn("╔══════════════════════════════════════════════════════════════╗");
            log.warn("║  ⚠  SECURITY WARNING: Default JWT secret is in use!         ║");
            log.warn("║  Set JWT_SECRET_KEY env var to a random 32+ char secret.    ║");
            log.warn("║  This MUST be changed before deploying to production.       ║");
            log.warn("╚══════════════════════════════════════════════════════════════╝");
        }

        if (secret.length() < 32) {
            log.warn("⚠ JWT secret is shorter than 32 characters — increase entropy.");
        }

        log.info("✅ StartupValidator: configuration check complete");
    }
}
