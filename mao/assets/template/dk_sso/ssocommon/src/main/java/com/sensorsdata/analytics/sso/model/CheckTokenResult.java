package com.sensorsdata.analytics.sso.model;

import com.sensorsdata.analytics.sso.service.AfterLoginSuccess;
import java.util.Map;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.springframework.http.ResponseEntity;

@Data
@NoArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
public class CheckTokenResult extends CheckPasswordResult {
    private static final long serialVersionUID = 1535721202629502657L;

    private String redirectUri = null;
    private String projectName = null;
    private long expiredInterval = 0L;
    private String errorRedirectUri = null;
    private Map<String, Object> userAttributes;

    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private transient ResponseEntity<String> response = null;

    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private transient AfterLoginSuccess afterLoginSuccess = null;

    public CheckTokenResult(String username) {
        super(username);
    }

    public CheckTokenResult(String username, String role) {
        super(username, role);
    }
}
