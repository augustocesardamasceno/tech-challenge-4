package com.fiap.feedback.service;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;

import com.azure.communication.email.EmailClient;
import com.azure.communication.email.EmailClientBuilder;
import com.azure.communication.email.models.EmailAddress;
import com.azure.communication.email.models.EmailMessage;
import com.azure.communication.email.models.EmailSendResult;
import com.azure.core.util.polling.SyncPoller;

public class EmailService {
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'");

    private final EmailClient emailClient;
    private final String senderEmail;
    private final String adminEmail;

    public EmailService(String connectionString, String senderEmail, String adminEmail) {
        this.emailClient = new EmailClientBuilder().connectionString(connectionString).buildClient();
        this.senderEmail = senderEmail;
        this.adminEmail = adminEmail;
    }

    public void sendCriticalAlert(String descricao, int nota, OffsetDateTime createdAt) {
        String subject = "[Feedback] Urgencia detectada";
        String body = """
                Descricao: %s
                Urgencia: CRITICO
                Nota: %d
                Data de envio: %s
                """.formatted(descricao, nota, createdAt.format(DATE_TIME));
        sendEmail(subject, body);
    }

    public void sendWeeklyReport(String body) {
        sendEmail("[Feedback] Relatorio semanal", body);
    }

    private void sendEmail(String subject, String body) {
        EmailMessage message = new EmailMessage()
                .setSenderAddress(senderEmail)
                .setSubject(subject)
                .setBodyPlainText(body)
                .setToRecipients(new EmailAddress(adminEmail));

        SyncPoller<EmailSendResult, EmailSendResult> poller = emailClient.beginSend(message);
        poller.waitForCompletion();
    }
}
