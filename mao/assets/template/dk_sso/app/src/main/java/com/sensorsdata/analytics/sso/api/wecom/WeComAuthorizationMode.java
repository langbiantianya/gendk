package com.sensorsdata.analytics.sso.api.wecom;

/**
 * 企业微信授权入口类型。
 */
public enum WeComAuthorizationMode {
    /**
     * 企业微信内置浏览器或微信浏览器中的网页授权。
     */
    WEB,

    /**
     * 在普通浏览器中展示企业微信扫码登录页。
     */
    QR
}
