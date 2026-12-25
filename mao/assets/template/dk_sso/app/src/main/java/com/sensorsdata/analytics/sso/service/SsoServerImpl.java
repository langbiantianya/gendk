package com.sensorsdata.analytics.sso.service;

import com.sensorsdata.analytics.sso.api.LoginApi;
import com.sensorsdata.analytics.sso.api.LoginApiException;
import com.sensorsdata.analytics.sso.api.LoginApiResponse;
import com.sensorsdata.analytics.sso.api.sso.OAuthTokenResponse;
import com.sensorsdata.analytics.sso.api.sso.SsoUserProfile;
import com.sensorsdata.analytics.sso.api.sso.SsoProvider;
import com.sensorsdata.analytics.sso.api.sso.SsoProviderRegistry;
import com.sensorsdata.analytics.sso.config.ApiConfig;
import com.sensorsdata.analytics.sso.metrics.SsoBizMetrics;
import com.sensorsdata.analytics.sso.model.CheckPasswordResult;
import com.sensorsdata.analytics.sso.model.CheckTokenResult;
import com.sensorsdata.analytics.sso.model.LoginServerUserInfo;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 将外部 SSO 协议接入 ssocommon 的 {@link SsoVerifier} 登录契约。
 */
@Service
@Slf4j
public class SsoServerImpl implements SsoVerifier {
    private final SsoProviderRegistry providerRegistry;
    private final SsoBizMetrics bizMetrics;
    private final ApiConfig apiConfig;
    private final LoginApi loginApi;

    public SsoServerImpl(
            SsoProviderRegistry providerRegistry,
            SsoBizMetrics bizMetrics,
            ApiConfig apiConfig,
            LoginApi loginApi) {
        this.providerRegistry = providerRegistry;
        this.bizMetrics = bizMetrics;
        this.apiConfig = apiConfig;
        this.loginApi = loginApi;
    }

    @Override
    public CheckTokenResult startAuthorization(
            HttpServletRequest request, HttpServletResponse response) {
        SsoProvider provider = providerRegistry.current();
        log.info("SSO_AUTHORIZE_START provider={}, protocol={}, responseType={}, redirectUriPresent={}",
                provider.identityProvider(),
                provider.protocol(),
                request.getParameter("response_type"),
                StringUtils.isNotBlank(request.getParameter("redirect_uri")));
        try {
            CheckTokenResult result = authorizationRedirect(provider, request);
            log.info("SSO_AUTHORIZE_SUCCESS provider={}, protocol={}",
                    provider.identityProvider(), provider.protocol());
            return result;
        } catch (RuntimeException e) {
            log.error("SSO_AUTHORIZE_FAILED provider={}, protocol={}",
                    provider.identityProvider(), provider.protocol(), e);
            throw e;
        }
    }

    @Override
    public CheckTokenResult getUserInformation(
            HttpServletRequest request, HttpServletResponse response) {
        SsoProvider provider = providerRegistry.current();
        log.info("SSO_USER_INFORMATION_START provider={}, protocol={}, parameterNames={}",
                provider.identityProvider(),
                provider.protocol(),
                request.getParameterMap().keySet());

        if (StringUtils.isNotBlank(request.getParameter("SAMLResponse"))
                || (StringUtils.isNotBlank(request.getParameter("code"))
                && StringUtils.isNotBlank(request.getParameter("state")))) {
            return callbackAuthentication(provider, request);
        }

        String accessToken = resolveAccessToken(request);
        log.info("SSO_USER_INFORMATION_TOKEN_LOOKUP provider={}, protocol={}, tokenPresent={}",
                provider.identityProvider(), provider.protocol(),
                StringUtils.isNotBlank(accessToken));
        if (StringUtils.isBlank(accessToken)) {
            accessToken = exchangeCode(provider, request);
        }
        if (StringUtils.isBlank(accessToken)) {
            throw new IllegalArgumentException("SSO access token or authorization code is required");
        }

        long start = System.nanoTime();
        CheckTokenResult result;
        try {
            result = userResult(provider.loadUserInfo(accessToken));
            bizMetrics.upstream("userinfo", start, 200);
        } catch (RuntimeException e) {
            bizMetrics.upstream("userinfo", start, 0);
            throw e;
        }
        log.info("SSO_USER_INFORMATION_SUCCESS provider={}, protocol={}, username={}",
                provider.identityProvider(), provider.protocol(),
                SsoLogUtils.maskUsername(result.getUsername()));
        result.setProjectName(request.getParameter("project"));
        result.setRedirectUri(request.getParameter("redirect_uri"));
        return result;
    }

    @Override
    public CheckPasswordResult checkPassword(LoginServerUserInfo userInfo, String project) {
        log.info("SSO_PASSWORD_CHECK_START project={}, username={}",
                project, SsoLogUtils.maskUsername(
                        userInfo == null ? null : userInfo.getUsername()));
        if (userInfo == null
                || StringUtils.isBlank(userInfo.getUsername())
                || StringUtils.isBlank(userInfo.getPassword())) {
            log.info("SSO_PASSWORD_CHECK_FAILED project={}, reason=missing_credentials",
                    project);
            return null;
        }
        LoginApiResponse response;
        try {
            response = loginApi.postApi(
                    userInfo,
                    project,
                    apiConfig.isGlobal(),
                    apiConfig.getUrl());
        } catch (LoginApiException e) {
            log.error("SSO_PASSWORD_CHECK_API_FAILED project={}, username={}",
                    project,
                    SsoLogUtils.maskUsername(userInfo.getUsername()),
                    e);
            CheckPasswordResult result = new CheckPasswordResult();
            result.setErrorMessage("校验用户时出现服务端异常!");
            return result;
        }
        if (response == null || StringUtils.isBlank(response.getUsername())) {
            log.info("SSO_PASSWORD_CHECK_FAILED project={}, username={}",
                    project,
                    SsoLogUtils.maskUsername(userInfo.getUsername()));
            return null;
        }
        CheckPasswordResult result = new CheckPasswordResult();
        result.setUsername(response.getUsername());
        result.setUserCname(response.getUserCname());
        log.info("SSO_PASSWORD_CHECK_SUCCESS project={}, username={}",
                project,
                SsoLogUtils.maskUsername(result.getUsername()));
        return result;
    }

    private CheckTokenResult authorizationRedirect(
            SsoProvider provider, HttpServletRequest request) {
        SsoProvider.AuthorizationRedirect redirect = provider.createAuthorizationRequest(
                request.getParameter("redirect_uri"),
                request.getParameter("response_type"));
        String target = buildRedirectUrl(redirect);
        log.info("SSO_AUTHORIZE_REDIRECT provider={}, target={}",
                provider.identityProvider(), SsoLogUtils.safeUri(target));
        return redirectResult(target);
    }

    private CheckTokenResult callbackAuthentication(
            SsoProvider provider, HttpServletRequest request) {
        log.info("SSO_CALLBACK_START provider={}, protocol={}, hasCode={}, hasState={}, hasSamlResponse={}, hasRelayState={}",
                provider.identityProvider(),
                provider.protocol(),
                StringUtils.isNotBlank(request.getParameter("code")),
                StringUtils.isNotBlank(request.getParameter("state")),
                StringUtils.isNotBlank(request.getParameter("SAMLResponse")),
                StringUtils.isNotBlank(request.getParameter("RelayState")));
        long start = System.nanoTime();
        try {
            SsoProvider.AuthenticationResult authentication = provider.authenticateCallback(
                    new SsoProvider.CallbackRequest(
                            request.getParameter("code"),
                            request.getParameter("state"),
                            request.getParameter("error"),
                            request.getParameter("error_description"),
                            request.getParameter("SAMLResponse"),
                            request.getParameter("RelayState")));
            bizMetrics.upstream("idp_callback", start, 200);
            CheckTokenResult result = userResult(authentication.profile());
            result.setProjectName(request.getParameter("project"));
            result.setRedirectUri(authentication.redirectUri());
            log.info("SSO_CALLBACK_SUCCESS provider={}, protocol={}, username={}",
                    provider.identityProvider(),
                    provider.protocol(),
                    SsoLogUtils.maskUsername(result.getUsername()));
            return result;
        } catch (RuntimeException e) {
            bizMetrics.upstream("idp_callback", start, 0);
            log.error("SSO_CALLBACK_FAILED provider={}, protocol={}",
                    provider.identityProvider(), provider.protocol(), e);
            throw e;
        }
    }

    private String exchangeCode(SsoProvider provider, HttpServletRequest request) {
        String code = request.getParameter("code");
        if (StringUtils.isBlank(code)) {
            return null;
        }
        log.info("SSO_CODE_EXCHANGE_START provider={}, protocol={}",
                provider.identityProvider(), provider.protocol());
        long start = System.nanoTime();
        OAuthTokenResponse token;
        try {
            token = provider.exchangeCode(new SsoProvider.TokenExchangeRequest(
                    request.getParameter("grant_type"),
                    code,
                    request.getParameter("client_id"),
                    request.getParameter("client_secret"),
                    request.getParameter("redirect_uri"),
                    request.getParameter("scope")));
            bizMetrics.upstream("token", start, 200);
        } catch (RuntimeException e) {
            bizMetrics.upstream("token", start, 0);
            throw e;
        }
        log.info("SSO_CODE_EXCHANGE_SUCCESS provider={}, protocol={}, tokenPresent={}",
                provider.identityProvider(), provider.protocol(),
                token != null && StringUtils.isNotBlank(token.getAccessToken()));
        return token == null ? null : token.getAccessToken();
    }

    private static CheckTokenResult redirectResult(String redirectUrl) {
        CheckTokenResult result = new CheckTokenResult();
        result.setResponse(ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(redirectUrl))
                .build());
        return result;
    }

    private static CheckTokenResult userResult(Map<String, Object> user) {
        SsoUserProfile profile = new SsoUserProfile(
                value(user, "sub"),
                firstNonBlank(value(user, "username"), value(user, "preferred_username")),
                value(user, "user_cname"),
                value(user, "email"));
        return userResult(profile);
    }

    private static CheckTokenResult userResult(SsoUserProfile profile) {
        CheckTokenResult result = new CheckTokenResult();
        result.setUsername(profile.username());
        result.setUserCname(profile.displayName());
        Map<String, Object> attributes = new java.util.LinkedHashMap<>();
        attributes.put("sub", profile.subject());
        attributes.put("username", profile.username());
        attributes.put("preferred_username", profile.username());
        attributes.put("user_cname", profile.displayName());
        attributes.put("email", profile.email());
        result.setUserAttributes(attributes);
        return result;
    }

    private static String buildRedirectUrl(SsoProvider.AuthorizationRedirect redirect) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(redirect.url());
        redirect.parameters().forEach(builder::queryParam);
        return builder.build().encode().toUriString();
    }

    private static String resolveAccessToken(HttpServletRequest request) {
        String token = firstNonBlank(
                request.getParameter("access_token"),
                request.getParameter("token"));
        if (StringUtils.isBlank(token)) {
            String authorization = request.getHeader("Authorization");
            if (StringUtils.isNotBlank(authorization)
                    && authorization.regionMatches(
                            true, 0, "Bearer ", 0, "Bearer ".length())) {
                token = authorization.substring("Bearer ".length()).trim();
            }
        }
        return token;
    }

    private static String value(Map<String, Object> profile, String key) {
        Object value = profile.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.isNotBlank(value)) {
                return value;
            }
        }
        return null;
    }
}
