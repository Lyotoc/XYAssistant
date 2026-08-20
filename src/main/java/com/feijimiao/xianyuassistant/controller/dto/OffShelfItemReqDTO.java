package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 下架闲鱼商品请求。
 */
@Data
public class OffShelfItemReqDTO {
    private Long xianyuAccountId;
    private String xyGoodsId;
}
