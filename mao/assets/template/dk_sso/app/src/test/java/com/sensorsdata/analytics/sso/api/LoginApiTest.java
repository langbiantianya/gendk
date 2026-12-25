package com.sensorsdata.analytics.sso.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sensorsdata.analytics.sso.model.LoginServerUserInfo;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LoginApiTest {
    private HttpServer server;
    private String baseUrl;
    private final AtomicReference<String> requestMethod = new AtomicReference<>();
    private final AtomicReference<String> requestUri = new AtomicReference<>();
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private final AtomicReference<Integer> responseStatus = new AtomicReference<>(200);

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requestMethod.set(exchange.getRequestMethod());
            requestUri.set(exchange.getRequestURI().toString());
            requestBody.set(new String(
                    exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8));
            if (responseStatus.get() == 200) {
                byte[] response = ("""
                        {
                          "username": "alice@example.com",
                          "user_cname": "Alice",
                          "email": "alice@example.com"
                        }
                        """).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add(
                        "Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            } else {
                exchange.sendResponseHeaders(responseStatus.get(), -1);
            }
            exchange.close();
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void postsCredentialsToPlatformSimpleLoginApi() throws Exception {
        LoginApi api = new LoginApi();
        LoginServerUserInfo credentials = new LoginServerUserInfo();
        credentials.setUsername("alice@example.com");
        credentials.setPassword("secret");

        LoginApiResponse response = api.postApi(
                credentials, "default", true, baseUrl);

        assertThat(requestMethod.get()).isEqualTo("POST");
        assertThat(requestUri.get())
                .isEqualTo("/api/v2/sbp/auth/login/simple?is_global=true");
        assertThat(requestBody.get())
                .contains("\"account_name\":\"alice@example.com\"")
                .contains("\"password\":\"secret\"");
        assertThat(response.getUsername()).isEqualTo("alice@example.com");
        assertThat(response.getUserCname()).isEqualTo("Alice");
    }

    @Test
    void returnsNullWhenPlatformRejectsCredentials() throws Exception {
        responseStatus.set(401);
        LoginApi api = new LoginApi();
        LoginServerUserInfo credentials = new LoginServerUserInfo();
        credentials.setUsername("alice@example.com");
        credentials.setPassword("wrong-password");

        LoginApiResponse response = api.postApi(
                credentials, "default", true, baseUrl);

        assertThat(response).isNull();
    }

    @Test
    void throwsWhenPlatformLoginApiFails() {
        responseStatus.set(500);
        LoginApi api = new LoginApi();
        LoginServerUserInfo credentials = new LoginServerUserInfo();
        credentials.setUsername("alice@example.com");
        credentials.setPassword("secret");

        assertThatThrownBy(() -> api.postApi(
                credentials, "default", true, baseUrl))
                .isInstanceOf(LoginApiException.class);
    }

    @Test
    void appendsProjectWhenUsingNonGlobalAccount() {
        assertThat(LoginApi.getLoginApiUri(
                "analytics a/b", false, "http://127.0.0.1:8107/"))
                .isEqualTo("http://127.0.0.1:8107/api/v2/sbp/auth/login/simple"
                        + "?is_global=false&project=analytics+a%2Fb");
    }
}
