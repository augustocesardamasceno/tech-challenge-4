package com.fiap.feedback.model;

import java.time.OffsetDateTime;

public record FeedbackRecord(OffsetDateTime createdAt, String urgencia, int nota) {
}
