package com.fiap.feedback.model;

public record FeedbackRequest(String descricao, Integer nota) {

    public void validate() {
        if (descricao == null || descricao.isBlank()) {
            throw new IllegalArgumentException("descricao obrigatoria");
        }
        if (nota == null) {
            throw new IllegalArgumentException("nota obrigatoria");
        }
        if (nota < 0 || nota > 10) {
            throw new IllegalArgumentException("nota deve estar entre 0 e 10");
        }
    }
}
