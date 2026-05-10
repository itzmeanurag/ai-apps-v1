package com.rag.chat.controller;

import com.rag.chat.dto.ChatResponse;
import com.rag.chat.dto.QuestionRequest;
import com.rag.chat.dto.SessionResponse;
import com.rag.chat.service.ChatService;
import com.rag.chat.service.MemoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Chat endpoints.
 *
 * <ul>
 *   <li>POST   /api/chat/ask          — ask a question (full RAG pipeline)</li>
 *   <li>GET    /api/chat/sessions     — list all sessions for current user</li>
 *   <li>DELETE /api/chat/sessions/{id} — delete a session</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;
    private final MemoryService memoryService;

    @PostMapping("/ask")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR_ADMIN', 'ADMIN')")
    public ResponseEntity<ChatResponse> ask(
            @Valid @RequestBody QuestionRequest request,
            @AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(chatService.ask(request, user.getUsername()));
    }

    @GetMapping("/sessions")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR_ADMIN', 'ADMIN')")
    public ResponseEntity<List<String>> listSessions() {
        return ResponseEntity.ok(memoryService.listSessions());
    }

    @GetMapping("/sessions/{sessionId}")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, Object>> getSession(@PathVariable String sessionId) {
        return ResponseEntity.ok(memoryService.getSessionStats(sessionId));
    }

    @DeleteMapping("/sessions/{sessionId}")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> deleteSession(@PathVariable String sessionId) {
        memoryService.deleteSession(sessionId);
        return ResponseEntity.ok(Map.of("status", "deleted", "sessionId", sessionId));
    }
}
