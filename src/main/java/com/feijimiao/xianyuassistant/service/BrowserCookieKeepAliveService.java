package com.feijimiao.xianyuassistant.service;

/**
 * Uses a real browser session to keep an account active and synchronize cookies.
 */
public interface BrowserCookieKeepAliveService {

    /**
     * @return true when the browser visit completed and the resulting cookies were persisted
     */
    boolean keepAlive(Long accountId);
}
