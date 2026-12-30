package prod.tint_wym.novora_backend.suiteauth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

@Service
public class SuiteJwtService {

    public static final String TYPE_ACCESS = "access";

    private final SuiteJwtProperties properties;
    private final SecretKey accessKey;

    public SuiteJwtService(SuiteJwtProperties properties) {
        this.properties = properties;
        if (properties.isEnabled()) {
            this.accessKey = Keys.hmacShaKeyFor(properties.accessSecret().getBytes(StandardCharsets.UTF_8));
        } else {
            this.accessKey = null;
        }
    }

    public boolean isEnabled() {
        return properties.isEnabled() && accessKey != null;
    }

    public Claims parseAccess(String token) {
        if (!isEnabled()) {
            throw new IllegalStateException("Suite JWT dual-auth is not configured");
        }
        return Jwts.parser().verifyWith(accessKey).build().parseSignedClaims(token).getPayload();
    }
}
