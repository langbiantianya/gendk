package com.sensorsdata.analytics.sso.logging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SsoRequestLoggingFilterTest {

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void propagatesRequestIdAndClearsMdc() throws Exception {
        SsoRequestLoggingFilter filter = new SsoRequestLoggingFilter();
        MockHttpServletRequest request =
                new MockHttpServletRequest("GET", "/sso/authorize");
        request.addHeader(SsoRequestLoggingFilter.REQUEST_ID_HEADER, "request-123");
        request.addParameter("redirect_uri", "https://platform.example.com/callback");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader(SsoRequestLoggingFilter.REQUEST_ID_HEADER))
                .isEqualTo("request-123");
        assertThat(MDC.get(SsoRequestLoggingFilter.REQUEST_ID_MDC_KEY)).isNull();
    }
}
