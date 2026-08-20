package com.feijimiao.xianyuassistant.controller.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
public class OpportunitySuggestionRespDTO {
    private List<Suggestion> suggestions = new ArrayList<>();
    private String fetchedAt;
    private boolean cached;
    private Long accountIdUsed;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Suggestion {
        private String keyword;
        private String link;
        private String type;
    }
}
