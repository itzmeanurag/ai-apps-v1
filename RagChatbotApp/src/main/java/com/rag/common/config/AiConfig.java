package com.rag.common.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring AI beans — ChatClient with default system prompt.
 * VectorStore and EmbeddingModel are auto-configured by Spring AI starters.
 */
@Configuration
public class AiConfig {

    @Bean
    public ChatClient chatClient(ChatModel chatModel) {
        return ChatClient.builder(chatModel)
                .defaultSystem("You are a helpful AI assistant for ACME Corporation. " +
                               "Be concise, accurate, and professional.")
                .build();
    }
}
