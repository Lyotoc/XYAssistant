package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class OpportunityFeedRespDTO {
    private List<OpportunityDiscoveryItemDTO> list = new ArrayList<>();
    private String channelId;
    private boolean hasNextPage;
    private String fetchedAt;
    private boolean cached;
    private boolean stale;
    private Long accountIdUsed;
}
