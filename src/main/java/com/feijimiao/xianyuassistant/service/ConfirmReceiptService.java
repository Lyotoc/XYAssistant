package com.feijimiao.xianyuassistant.service;

/**
 * 确认收货服务接口
 */
public interface ConfirmReceiptService {
    
    /**
     * 发送确认收货提醒
     *
     * @param accountId 闲鱼账号ID
     * @param buyerUserId 买家用户ID
     * @param sId 会话ID
     * @return 是否成功
     */
    boolean sendConfirmReceiptReminder(Long accountId, String buyerUserId, String sId);
    
    /**
     * 执行确认收货提醒任务
     */
    void executeConfirmReceiptTask();
}