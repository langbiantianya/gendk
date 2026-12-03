package com.sensorsdata.analytics.sso.service.impl;

import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.map.IMap;
import com.sensorsdata.analytics.sso.config.ApiConfig;
import com.sensorsdata.analytics.sso.exceptions.NoProjectAccessPermissionException;
import com.sensorsdata.analytics.sso.model.CheckPasswordResult;
import com.sensorsdata.analytics.sso.model.CheckTokenResult;
import com.sensorsdata.analytics.sso.model.LoginRequest;
import com.sensorsdata.analytics.sso.model.LoginResult;
import com.sensorsdata.analytics.sso.model.api.Project;
import com.sensorsdata.analytics.sso.model.api.ProjectsInfo;
import com.sensorsdata.analytics.sso.service.ApiService;
import com.sensorsdata.analytics.sso.utils.Constants;
import com.sensorsdata.analytics.sso.utils.HttpUtils;
import com.sensorsdata.analytics.sso.utils.SsoLogUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;

@Service
@Slf4j
@RequiredArgsConstructor
public class ApiServiceImp
implements ApiService {
    private final ApiConfig apiConfig;
    private final HazelcastInstance hazelcastInstance;
    private static final Random RD = new Random();

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    @Override
    public ResponseEntity<LoginResult> loginApi(CheckTokenResult userInfo) {
        IMap userMap = this.hazelcastInstance.getMap("sso_user");
        String url = this.getLoginApiUrl(userInfo.getProjectName());
        LoginRequest loginRequest = this.getLoginRequest(userInfo);
        log.info("SSO_PLATFORM_LOGIN_API_START account={}, project={}, target={}",
                SsoLogUtils.maskUsername(loginRequest.getAccountName()),
                userInfo.getProjectName(),
                SsoLogUtils.safeUri(url));
        userMap.put(loginRequest.getAccountName(), userInfo);
        ResponseEntity<LoginResult> httpResponse = null;
        try {
            httpResponse = HttpUtils.post(url, loginRequest, LoginResult.class, this.apiConfig.getRetry(), this.apiConfig.getRetryInterval());
        }
        catch (HttpClientErrorException e) {
            log.warn("SSO_PLATFORM_LOGIN_API_HTTP_ERROR status={}", e.getStatusCode());
            ResponseEntity responseEntity = new ResponseEntity(e.getStatusCode());
            return responseEntity;
        }
        catch (InterruptedException e) {
            log.error("SSO_PLATFORM_LOGIN_API_INTERRUPTED", (Throwable)e);
            Thread.currentThread().interrupt();
        }
        catch (Exception e) {
            log.error("SSO_PLATFORM_LOGIN_API_ERROR errorType={}",
                    e.getClass().getSimpleName());
            ResponseEntity<LoginResult> responseEntity = null;
            return responseEntity;
        }
        finally {
            userMap.remove(loginRequest.getAccountName());
        }
        log.info("SSO_PLATFORM_LOGIN_API_END status={}",
                httpResponse == null ? "none" : httpResponse.getStatusCode());
        return httpResponse;
    }

    @Override
    public List<String> getProjectList(LoginResult loginResult) {
        String url = this.apiConfig.getUrl();
        if (url == null || url.isEmpty()) {
            url = "http://" + Constants.IP + ":8107";
        }
        int userId = loginResult.getAccountId();
        String token = loginResult.getSessionId();
        log.info("SSO_PLATFORM_PROJECT_LIST_START accountId={}", userId);
        ProjectsInfo[] body;
        try {
            body = HttpUtils.getForBody(url = url + "/api/v2/accounts/" + userId + "/products?sensorsdata-token=" + token, ProjectsInfo[].class, -1, 1000L);
        } catch (InterruptedException e) {
            log.error("SSO_PLATFORM_PROJECT_LIST_INTERRUPTED accountId={}", userId, e);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("get project list interrupted", e);
        }
        if (body != null) {
            for (ProjectsInfo projectsInfo : body) {
                if (!projectsInfo.getProductName().equals("SA")) continue;
                ArrayList<String> projectNameSet = new ArrayList<String>();
                for (Project p : projectsInfo.getProjects()) {
                    projectNameSet.add(p.getName());
                }
                log.info("SSO_PLATFORM_PROJECT_LIST_SUCCESS projects={}",
                        projectNameSet.size());
                return projectNameSet;
            }
        }
        log.warn("SSO_PLATFORM_PROJECT_LIST_EMPTY accountId={}", userId);
        return Collections.emptyList();
    }

    @Override
    public String getProject(LoginResult loginResult, String projectName) throws NoProjectAccessPermissionException {
        if (!this.apiConfig.isGlobal()) {
            log.info("SSO_PROJECT_SELECT_LOCAL project={}", projectName);
            return projectName;
        }
        List<String> projectList = this.getProjectList(loginResult);
        if (projectList.isEmpty()) {
            throw new NoProjectAccessPermissionException();
        }
        if (projectName == null || projectName.isEmpty()) {
            log.info("SSO_PROJECT_SELECT_DEFAULT project={}", projectList.get(0));
            return projectList.get(0);
        }
        if (projectList.contains(projectName)) {
            log.info("SSO_PROJECT_SELECT_CONFIGURED project={}", projectName);
            return projectName;
        }
        if (!this.apiConfig.isProjectSensitive()) {
            return projectList.get(0);
        }
        throw new NoProjectAccessPermissionException(projectName);
    }

    @Override
    public boolean checkPasswordPrefix(String password) {
        return password.startsWith(this.apiConfig.getPasswordPrefix());
    }

    @Override
    public CheckPasswordResult checkPassword(String userKey, String password) {
        String substring = password.substring(this.apiConfig.getPasswordPrefix().length());
        log.info("SSO_PASSWORD_COMPATIBILITY_CHECK_START username={}",
                SsoLogUtils.maskUsername(userKey));
        int passwordCode = Integer.parseInt(substring);
        IMap userMap = this.hazelcastInstance.getMap("sso_user");
        if (userMap.containsKey(userKey)) {
            log.info("SSO_PASSWORD_COMPATIBILITY_USER_MAP_HIT username={}",
                    SsoLogUtils.maskUsername(userKey));
            CheckPasswordResult user = (CheckPasswordResult)userMap.get(userKey);
            userMap.remove(userKey);
            if (passwordCode == user.hashCode()) {
                log.info("SSO_PASSWORD_COMPATIBILITY_CHECK_SUCCESS username={}",
                        SsoLogUtils.maskUsername(userKey));
                return user;
            }
        }
        log.warn("SSO_PASSWORD_COMPATIBILITY_CHECK_FAILED username={}",
                SsoLogUtils.maskUsername(userKey));
        return null;
    }

    private String getLoginApiUrl(String projectName) {
        String url = this.apiConfig.getUrl();
        if (url == null || url.isEmpty()) {
            url = "http://" + Constants.IP + ":8107";
        }
        if (!this.apiConfig.isGlobal()) {
            if (projectName == null || projectName.isEmpty()) {
                projectName = this.apiConfig.getProjectName();
            }
            url = url + "/api/v2/auth/login?project=" + projectName + "&is_global=false";
        } else {
            url = url + "/api/v2/auth/login?is_global=true";
            if (!this.apiConfig.isNotSetProjectName() && projectName != null && !projectName.isEmpty()) {
                url = url + "&project=" + projectName;
            }
        }
        return url;
    }

    private LoginRequest getLoginRequest(CheckTokenResult userInfo) {
        String userKey = this.getUserKey(userInfo);
        String password = this.getPassword(userInfo);
        long expiredInterval = userInfo.getExpiredInterval();
        if (expiredInterval == 0L) {
            return new LoginRequest(userKey, password, null);
        }
        return new LoginRequest(userKey, password, expiredInterval);
    }

    public String getUserKey(CheckTokenResult userInfo) {
        String username = userInfo.getUsername();
        String time = String.valueOf(System.currentTimeMillis()).substring(11);
        int random = RD.nextInt(1000);
        String userKey = username + time + random;
        log.debug("SSO_PLATFORM_ACCOUNT_KEY_CREATED username={}",
                SsoLogUtils.maskUsername(username));
        return userKey;
    }

    public String getPassword(CheckTokenResult userInfo) {
        return this.apiConfig.getPasswordPrefix() + userInfo.hashCode();
    }
}
