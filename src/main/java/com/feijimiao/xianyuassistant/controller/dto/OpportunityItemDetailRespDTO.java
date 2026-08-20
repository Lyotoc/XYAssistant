package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 商机线索按需加载的商品详情。
 */
@Data
public class OpportunityItemDetailRespDTO {
    private String itemId;
    private String sellerId;
    private String sellerNick;
    /** 商品详情 itemDO.browseCnt。 */
    private Integer viewCount;
    /** 商品详情 itemDO.soldCnt。 */
    private Integer soldCount;
    /** 卖家 sellerDO.hasSoldNumInteger。 */
    private Integer sellerSoldCount;
    /** 卖家 sellerDO.itemCount。 */
    private Integer sellerItemCount;
    private List<String> imageUrls = new ArrayList<>();
}
