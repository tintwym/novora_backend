package prod.tint_wym.novora_backend.suiteauth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.filter.OncePerRequestFilter;
import prod.tint_wym.novora_backend.config.AppUserDetailsService;
import prod.tint_wym.novora_backend.entity.AppUser;
import prod.tint_wym.novora_backend.repository.AppUserRepository;

/**
 * Accepts {@code Authorization: Bearer <suite access JWT>} alongside cookie sessions.
 * Identity is the claim {@code email}; optional {@code organizationId} UUID must match the user org.
 */
public class SuiteJwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(SuiteJwtAuthenticationFilter.class);
    private static final String BEARER = "Bearer ";

    private final SuiteJwtService suiteJwtService;
    private final AppUserDetailsService userDetailsService;
    private final AppUserRepository appUserRepository;

    public SuiteJwtAuthenticationFilter(
            SuiteJwtService suiteJwtService,
            AppUserDetailsService userDetailsService,
            AppUserRepository appUserRepository) {
        this.suiteJwtService = suiteJwtService;
        this.userDetailsService = userDetailsService;
        this.appUserRepository = appUserRepository;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!suiteJwtService.isEnabled()) {
            return true;
        }
        if (SecurityContextHolder.getContext().getAuthentication() != null
                && SecurityContextHolder.getContext().getAuthentication().isAuthenticated()
                && !"anonymousUser".equals(String.valueOf(
                        SecurityContextHolder.getContext().getAuthentication().getPrincipal()))) {
            return true;
        }
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        return header == null || !header.startsWith(BEARER) || header.length() <= BEARER.length();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = request.getHeader(HttpHeaders.AUTHORIZATION).substring(BEARER.length()).trim();
        if (token.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }
        try {
            Claims claims = suiteJwtService.parseAccess(token);
            String type = claims.get("type", String.class);
            if (type != null && !SuiteJwtService.TYPE_ACCESS.equalsIgnoreCase(type)) {
                writeUnauthorized(response, "Suite refresh tokens cannot call HRMS APIs");
                return;
            }
            String email = normalize(claims.get("email", String.class));
            if (email == null) {
                writeUnauthorized(response, "Suite token missing email claim");
                return;
            }

            AppUser user = appUserRepository.findByEmail(email).orElse(null);
            if (user == null || !user.isActive()) {
                writeUnauthorized(response, "No active HRMS user for suite email");
                return;
            }

            String orgClaim = claims.get("organizationId", String.class);
            if (orgClaim != null && !orgClaim.isBlank() && looksLikeUuid(orgClaim)) {
                try {
                    UUID claimedOrg = UUID.fromString(orgClaim.trim());
                    if (user.getOrganizationId() != null && !user.getOrganizationId().equals(claimedOrg)) {
                        writeUnauthorized(response, "Suite organization does not match HRMS user");
                        return;
                    }
                } catch (IllegalArgumentException ignored) {
                    // non-UUID demo ids (e.g. org-demo-novora) — email match only
                }
            }

            UserDetails details = userDetailsService.loadUserByUsername(email);
            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    details, null, details.getAuthorities());
            SecurityContextHolder.getContext().setAuthentication(auth);
            chain.doFilter(request, response);
        } catch (JwtException | IllegalArgumentException | UsernameNotFoundException ex) {
            LOG.debug("Suite JWT rejected: {}", ex.getMessage());
            writeUnauthorized(response, "Invalid or expired Suite token");
        }
    }

    private static String normalize(String email) {
        if (email == null || email.isBlank()) return null;
        return email.trim().toLowerCase();
    }

    private static boolean looksLikeUuid(String value) {
        return value != null && value.length() >= 32 && value.indexOf('-') > 0;
    }

    private static void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"message\":\"" + message.replace("\"", "'") + "\"}");
    }
}
