package com.sensorsdata.analytics.sso.api.sso;

import java.io.Serializable;

/**
 * 不同身份提供商和协议统一后的用户信息。
 */
public record SsoUserProfile(
        String subject,
        String username,
        String displayName,
        String email) implements Serializable {
}
