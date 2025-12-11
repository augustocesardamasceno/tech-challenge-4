package com.fiap.feedback.service;

import com.azure.data.tables.TableClient;
import com.azure.data.tables.TableServiceClient;
import com.azure.data.tables.TableServiceClientBuilder;
import com.azure.data.tables.models.ListEntitiesOptions;
import com.azure.data.tables.models.TableEntity;
import com.fiap.feedback.model.FeedbackRecord;
import com.fiap.feedback.model.FeedbackRequest;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class StorageService {
    private static final String TABLE_NAME = "feedbacks";
    private static final DateTimeFormatter ODATA_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    private final TableClient tableClient;

    public StorageService(String connectionString) {
        TableServiceClient serviceClient = new TableServiceClientBuilder()
                .connectionString(connectionString)
                .buildClient();
        serviceClient.createTableIfNotExists(TABLE_NAME);
        this.tableClient = serviceClient.getTableClient(TABLE_NAME);
    }

    public FeedbackRecord save(FeedbackRequest request) {
        request.validate();
        String urgencia = request.nota() <= 3 ? "CRITICO" : "NORMAL";
        OffsetDateTime createdAt = OffsetDateTime.now(ZoneOffset.UTC);

        TableEntity entity = new TableEntity("feedback", UUID.randomUUID().toString());
        entity.addProperty("descricao", request.descricao());
        entity.addProperty("nota", request.nota());
        entity.addProperty("urgencia", urgencia);
        entity.addProperty("createdAt", createdAt.toString());

        tableClient.createEntity(entity);
        return new FeedbackRecord(createdAt, urgencia, request.nota());
    }

    public List<FeedbackRecord> fetchLastDays(int days) {
        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).minusDays(days);
        String filter = String.format("Timestamp ge datetime'%s'", start.format(ODATA_TIME));
        List<FeedbackRecord> records = new ArrayList<>();

        tableClient.listEntities(new ListEntitiesOptions().setFilter(filter), null, null)
                .forEach(entity -> toRecord(entity).ifPresent(records::add));
        return records;
    }

    private java.util.Optional<FeedbackRecord> toRecord(TableEntity entity) {
        try {
            Object createdValue = entity.getProperty("createdAt");
            OffsetDateTime createdAt;
            if (createdValue instanceof String str) {
                createdAt = OffsetDateTime.parse(str);
            } else if (entity.getTimestamp() != null) {
                createdAt = entity.getTimestamp();
            } else {
                return java.util.Optional.empty();
            }

            Object notaObj = entity.getProperty("nota");
            Integer nota = notaObj instanceof Number num ? num.intValue() : null;
            String urgencia = entity.getProperty("urgencia") != null ? entity.getProperty("urgencia").toString() : null;
            if (nota == null || urgencia == null) {
                return java.util.Optional.empty();
            }
            return java.util.Optional.of(new FeedbackRecord(createdAt, urgencia, nota));
        } catch (Exception ignored) {
            return java.util.Optional.empty();
        }
    }
}
