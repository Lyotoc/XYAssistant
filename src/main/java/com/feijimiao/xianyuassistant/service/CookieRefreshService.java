package com.feijimiao.xianyuassistant.service;

/**
 * Cookie刷新服务接口
 * 参考Python代码的Cookie刷新逻辑
 */
public interface CookieRefreshService {
    
    /**
     * 检查登录状态（记录操作日志）
     * 参考Python: hasLogin方法
     * 用于定时任务的主动Cookie保活
     * 
     * @param accountId 账号ID
     * @return 是否登录有效
     */
    boolean checkLoginStatus(Long accountId);
    
    /**
     * 检查登录状态（静默模式，不记录操作日志）
     * 参考Python: hasLogin方法
     * 用于Token刷新、WebSocket重连等场景的被动检查
     * 
     * @param accountId 账号ID
     * @return 是否登录有效
     */
    boolean checkLoginStatusQuietly(Long accountId);
    
    /**
     * 刷新Cookie
     * 参考Python: 通过hasLogin刷新Cookie
     * 
     * @param accountId 账号ID
     * @return 是否刷新成功
     */
    boolean refreshCookie(Long accountId);

    /**
     * 通过真实业务API续活会话（对齐Python的refresh_token方法）
     *
     * 调用 mtop.taobao.idlemessage.pc.loginuser.get（IM模块的登录用户信息查询），
     * 服务端会在响应中返回Set-Cookie来延长会话过期时间。
     * 这是Python参考项目(goofish_live.py user_alive -> xianyu.refresh_token)
     * 的主要保活手段，每10分钟左右调一次。
     *
     * 相比hasLogin.do（passport会话状态被动检查接口），该接口是真实业务API，
     * 闲鱼服务端响应时会通过Set-Cookie刷新_m_h5_tk/cookie2等会话凭证过期时间，
     * 从而真正延长Cookie寿命，而不是仅检查当前状态。
     *
     * @param accountId 账号ID
     * @return 是否保活成功（响应解析正常且Cookie已更新）
     */
    boolean refreshTokenKeepAlive(Long accountId);

    /**
     * 清理重复Cookie
     * 参考Python: clear_duplicate_cookies
     * 
     * @param cookieStr Cookie字符串
     * @return 去重后的Cookie字符串
     */
    String clearDuplicateCookies(String cookieStr);
}
