package com.feijimiao.xianyuassistant.common;

/**
 * 统一返回结果封装类
 * @param <T> 返回数据的类型
 */
public class ResultObject<T> {
    /**
     * 状态码
     */
    private Integer code;
    
    /**
     * 消息
     */
    private String msg;
    
    /**
     * 数据
     */
    private T data;

    /**
     * 事件信息（可选）：HTTP 请求中后端检测到事件时填充，告知前端拦截器勿重复弹 Toast，由 SSE 推送统一弹
     */
    private EventInfo event;

    public ResultObject() {}

    public ResultObject(Integer code, String msg, T data) {
        this.code = code;
        this.msg = msg;
        this.data = data;
    }

    /**
     * 成功返回结果
     * @param data 获取的数据
     * @param <T> 数据类型
     * @return ResultObject
     */
    public static <T> ResultObject<T> success(T data) {
        return new ResultObject<T>(200, "操作成功", data);
    }

    /**
     * 成功返回结果
     * @param data 获取的数据
     * @param message 提示信息
     * @param <T> 数据类型
     * @return ResultObject
     */
    public static <T> ResultObject<T> success(T data, String message) {
        return new ResultObject<T>(200, message, data);
    }

    /**
     * 失败返回结果
     * @param message 提示信息
     * @param <T> 数据类型
     * @return ResultObject
     */
    public static <T> ResultObject<T> failed(String message) {
        return new ResultObject<T>(500, message, null);
    }

    /**
     * 失败返回结果
     * @param code 错误码
     * @param message 提示信息
     * @param <T> 数据类型
     * @return ResultObject
     */
    public static <T> ResultObject<T> failed(Integer code, String message) {
        return new ResultObject<T>(code, message, null);
    }

    /**
     * 参数验证失败返回结果
     * @param message 提示信息
     * @param <T> 数据类型
     * @return ResultObject
     */
    public static <T> ResultObject<T> validateFailed(String message) {
        return new ResultObject<T>(404, message, null);
    }

    /**
     * 未登录返回结果
     * @param data 获取的数据
     * @param <T> 数据类型
     * @return ResultObject
     */
    public static <T> ResultObject<T> unauthorized(T data) {
        return new ResultObject<T>(401, "暂未登录或token已经过期", data);
    }

    /**
     * 未授权返回结果
     * @param data 获取的数据
     * @param <T> 数据类型
     * @return ResultObject
     */
    public static <T> ResultObject<T> forbidden(T data) {
        return new ResultObject<T>(403, "没有相关权限", data);
    }

    /**
     * 失败返回结果 + 事件标记（用于 HTTP 请求中后端检测到事件的场景）
     * <p>后端既调用 NotificationService.emitEvent（写日志+分发渠道+SSE 推送），
     * 又通过本方法返回带 event 标记的失败响应，告知前端拦截器勿重复弹 Toast（由 SSE 推送统一弹）。</p>
     * @param message    提示信息
     * @param eventType  事件类型 (cookie_expire / ws_disconnect / ...)
     * @param contextKey 去重上下文键 (如 "accountId:123")
     * @param <T>        数据类型
     * @return ResultObject
     */
    public static <T> ResultObject<T> failedWithEvent(String message, String eventType, String contextKey) {
        ResultObject<T> r = new ResultObject<T>(500, message, null);
        r.event = new EventInfo(eventType, contextKey);
        return r;
    }

    /**
     * 事件信息（用于 HTTP 请求中后端检测到事件时，告知前端拦截器勿重复弹 Toast）
     */
    @lombok.Data
    @lombok.AllArgsConstructor
    public static class EventInfo {
        /** 事件类型 */
        private String type;
        /** 去重上下文键 */
        private String contextKey;
    }

    public Integer getCode() {
        return code;
    }

    public void setCode(Integer code) {
        this.code = code;
    }

    public String getMsg() {
        return msg;
    }

    public void setMsg(String msg) {
        this.msg = msg;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }

    public EventInfo getEvent() {
        return event;
    }

    public void setEvent(EventInfo event) {
        this.event = event;
    }

    @Override
    public String toString() {
        return "ResultObject{" +
                "code=" + code +
                ", msg='" + msg + '\'' +
                ", data=" + data +
                '}';
    }
}