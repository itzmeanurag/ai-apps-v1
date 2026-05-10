package com.rag.admin.entity;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class FeedbackEntity {

    private String  id;
    private String  userId;
    private String  sessionId;
    private String  question;
    private String  answer;
    private int     rating;     // 1-5
    private String  comment;
    private Instant timestamp;
}
