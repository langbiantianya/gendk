package com.sensorsdata.analytics.sso.utils;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SsoLogUtilsTest {

    @Test
    void removesSensitiveUrlParts() {
        assertThat(SsoLogUtils.safeUri(
                "https://example.com/callback?code=secret&token=secret#fragment"))
                .isEqualTo("https://example.com/callback");
    }

    @Test
    void masksUsernames() {
        assertThat(SsoLogUtils.maskUsername("alice@example.com"))
                .isEqualTo("a***@example.com");
        assertThat(SsoLogUtils.maskUsername("zhangsan"))
                .isEqualTo("z***");
    }
}
