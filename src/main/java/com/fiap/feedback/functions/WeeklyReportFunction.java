package com.fiap.feedback.functions;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.fiap.feedback.model.FeedbackRecord;
import com.fiap.feedback.service.EmailService;
import com.fiap.feedback.service.StorageService;
import com.microsoft.azure.functions.ExecutionContext;
import com.microsoft.azure.functions.annotation.FunctionName;
import com.microsoft.azure.functions.annotation.TimerTrigger;

public class WeeklyReportFunction {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final StorageService storageService;
    private final EmailService emailService;
    private final int reportDays;

    public WeeklyReportFunction() {
        String storageConnection = envOrThrow("AzureWebJobsStorage");
        String emailConnection = envOrThrow("COMMUNICATION_SERVICES_CONNECTION_STRING");
        String senderEmail = envOrThrow("SENDER_EMAIL");
        String adminEmail = envOrThrow("ADMIN_EMAIL");
        this.storageService = new StorageService(storageConnection);
        this.emailService = new EmailService(emailConnection, senderEmail, adminEmail);
        this.reportDays = parseReportDays();
    }

    @FunctionName("WeeklyReport")
    public void run(
            @TimerTrigger(name = "weeklyReportTimer", schedule = "0 0 12 * * 1") String timerInfo,
            final ExecutionContext context) {
        List<FeedbackRecord> records = storageService.fetchLastDays(reportDays);
        if (records.isEmpty()) {
            emailService.sendWeeklyReport("Sem feedbacks registrados na janela dos ultimos " + reportDays + " dias.");
            return;
        }

        double media = records.stream().mapToInt(FeedbackRecord::nota).average().orElse(0);
        Map<LocalDate, Long> porDia = records.stream()
                .collect(Collectors.groupingBy(r -> r.createdAt().atZoneSameInstant(ZoneOffset.UTC).toLocalDate(), Collectors.counting()));
        Map<String, Long> porUrgencia = records.stream()
                .collect(Collectors.groupingBy(FeedbackRecord::urgencia, Collectors.counting()));

        StringBuilder body = new StringBuilder();
        body.append("Relatorio de ").append(reportDays).append(" dias\n");
        body.append("Media de notas: ").append(String.format("%.2f", media)).append("\n\n");
        body.append("Quantidade por dia:\n");
        porDia.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> body.append(entry.getKey().format(DATE)).append(": ").append(entry.getValue()).append("\n"));

        body.append("\nQuantidade por urgencia:\n");
        porUrgencia.forEach((urgencia, count) -> body.append(urgencia).append(": ").append(count).append("\n"));

        emailService.sendWeeklyReport(body.toString());
        context.getLogger().info("Relatorio semanal enviado: " + OffsetDateTime.now(ZoneOffset.UTC));
    }

    private int parseReportDays() {
        String value = System.getenv("REPORT_DAYS");
        try {
            int parsed = Integer.parseInt(value);
            return parsed > 0 ? parsed : 7;
        } catch (Exception ignored) {
            return 7;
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
