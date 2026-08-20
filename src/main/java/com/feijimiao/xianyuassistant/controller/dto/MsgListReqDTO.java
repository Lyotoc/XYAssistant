package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 消息列表查询请求DTO
 */
@Data
public class MsgListReqDTO {
    
    /**
     * 闲鱼账号ID（必选）
     */
    private Long xianyuAccountId;
    
    /**
     * 闲鱼商品ID（可选）
     */
    private String xyGoodsId;

    /**
     * 会话ID（可选）。与商品ID同时提供时只返回该会话内该商品的消息。
     */
    private String conversationId;
    
    /**
     * 页码，从1开始
     * 默认1
     */
    private Integer pageNum = 1;
    
    /**
     * 每页数量
     * 默认20
     */
    private Integer pageSize = 20;
    
    /**
     * 是否过滤当前账号的消息
     * true: 不显示当前账号发送的消息
     * false: 显示所有消息（默认）
     */
    private Boolean filterCurrentAccount = false;
}
