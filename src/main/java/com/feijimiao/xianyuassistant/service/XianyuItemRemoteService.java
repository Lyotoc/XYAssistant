package com.feijimiao.xianyuassistant.service;

/**
 * 使用指定闲鱼账号会话操作远端商品。
 */
public interface XianyuItemRemoteService {

    RemoteItemOperationResult offShelf(String xyGoodsId, String cookie);

    RemoteItemOperationResult delete(String xyGoodsId, String cookie);

    record RemoteItemOperationResult(boolean success, String message) {
        public static RemoteItemOperationResult succeeded() {
            return new RemoteItemOperationResult(true, "调用成功");
        }

        public static RemoteItemOperationResult failed(String message) {
            return new RemoteItemOperationResult(false, message);
        }
    }
}
