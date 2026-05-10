package com.rag;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Smoke test — verifies the Spring application context loads without errors.
 * Uses the dev profile (H2 in-memory, no external dependencies required).
 */
@SpringBootTest
@ActiveProfiles("dev")
class RagChatbotApplicationTests {

    @Test
    void contextLoads() {
        // If the context loads without throwing, the test passes.
    }
}
