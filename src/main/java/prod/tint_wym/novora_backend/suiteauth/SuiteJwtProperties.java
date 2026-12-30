package prod.tint_wym.novora_backend.suiteauth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Shared HMAC secret with {@code novora_suite} ({@code SUITE_JWT_ACCESS_SECRET}).
 * When blank or shorter than 32 chars, Suite JWT dual-auth is disabled.
 */
@Component
public class SuiteJwtProperties {

    private final boolean enabled;
    private final String accessSecret;

    public SuiteJwtProperties(
            @Value("${app.suite.jwt.enabled:true}") boolean enabled,
            @Value("${app.suite.jwt.access-secret:}") String accessSecret) {
        this.accessSecret = accessSecret == null ? "" : accessSecret.trim();
        this.enabled = enabled && this.accessSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length >= 32;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String accessSecret() {
        return accessSecret;
    }
}
