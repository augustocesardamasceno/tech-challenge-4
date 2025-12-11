package com.fiap.feedback.functions;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fiap.feedback.model.FeedbackRecord;
import com.fiap.feedback.model.FeedbackRequest;
import com.fiap.feedback.service.EmailService;
import com.fiap.feedback.service.StorageService;
import com.microsoft.azure.functions.*;
import com.microsoft.azure.functions.annotation.AuthorizationLevel;
import com.microsoft.azure.functions.annotation.FunctionName;
import com.microsoft.azure.functions.annotation.HttpTrigger;

import java.util.Optional;

public class FeedbackFunction {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final StorageService storageService;
    private final EmailService emailService;

    public FeedbackFunction() {
        String storageConnection = envOrThrow("AzureWebJobsStorage");
        String emailConnection = envOrThrow("COMMUNICATION_SERVICES_CONNECTION_STRING");
        String senderEmail = envOrThrow("SENDER_EMAIL");
        String adminEmail = envOrThrow("ADMIN_EMAIL");
        this.storageService = new StorageService(storageConnection);
        this.emailService = new EmailService(emailConnection, senderEmail, adminEmail);
    }

    @FunctionName("SubmitFeedback")
    public HttpResponseMessage run(
            @HttpTrigger(name = "req", methods = {HttpMethod.POST}, authLevel = AuthorizationLevel.ANONYMOUS, route = "avaliacao") HttpRequestMessage<Optional<String>> request,
            final ExecutionContext context) {
        try {
            String body = request.getBody().orElseThrow(() -> new IllegalArgumentException("corpo obrigatorio"));
            FeedbackRequest feedback = MAPPER.readValue(body, FeedbackRequest.class);
            feedback.validate();

            FeedbackRecord record = storageService.save(feedback);
            if ("CRITICO".equalsIgnoreCase(record.urgencia())) {
                emailService.sendCriticalAlert(feedback.descricao(), feedback.nota(), record.createdAt());
            }

            return request.createResponseBuilder(HttpStatus.CREATED)
                    .body("{\"status\":\"ok\"}")
                    .header("Content-Type", "application/json")
                    .build();
        } catch (IllegalArgumentException ex) {
            return request.createResponseBuilder(HttpStatus.BAD_REQUEST)
                    .body(ex.getMessage())
                    .build();
        } catch (Exception ex) {
            context.getLogger().severe("Erro ao processar feedback: " + ex.getMessage());
            return request.createResponseBuilder(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("erro ao processar solicitacao")
                    .build();
        }
    }

    private String envOrThrow(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(key + " nao configurado");
        }
        return value;
    }
}
