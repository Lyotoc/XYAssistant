package com.feijimiao.xianyuassistant.service;

/**
 * 小红花服务接口
 */
public interface RedFlowerService {
    
    /**
     * 发送求小红花消息
     *
     * @param accountId 闲鱼账号ID
     * @param buyerUserId 买家用户ID
     * @param sId 会话ID
     * @return 是否成功
     */
    boolean sendRedFlowerRequest(Long accountId, String buyerUserId, String sId);
    
    /**
     * 执行小红花任务
     */
    void executeRedFlowerTask();
}