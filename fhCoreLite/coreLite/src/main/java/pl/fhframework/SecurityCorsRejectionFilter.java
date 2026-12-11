package pl.fhframework;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;
import pl.fhframework.core.security.SecurityEventLogger;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * Logs {@code SEC_CORS_REJECTED} when a cross-origin request is refused.
 *
 * Spring rejects a foreign {@code Origin} with 403 and no log entry, both in the security filter
 * chain and in MVC. This filter runs before the security chain, so it sees the final status and
 * reports the rejection - but only when the origin is indeed not allowed by the CORS configuration,
 * to avoid logging ordinary 403 responses.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecurityCorsRejectionFilter extends OncePerRequestFilter {

    private final CorsConfigurationSource corsConfigurationSource;

    public SecurityCorsRejectionFilter(@Qualifier("corsConfigurationSource") CorsConfigurationSource corsConfigurationSource) {
        this.corsConfigurationSource = corsConfigurationSource;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        filterChain.doFilter(request, response);

        if (response.getStatus() != HttpServletResponse.SC_FORBIDDEN) {
            return;
        }
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin == null) {
            return;
        }

        CorsConfiguration configuration = corsConfigurationSource.getCorsConfiguration(request);
        if (configuration == null || configuration.checkOrigin(origin) != null) {
            return;
        }

        SecurityEventLogger.warn(SecurityEventLogger.CORS_REJECTED,
                "origin=" + origin,
                "method=" + request.getMethod(),
                "path=" + request.getRequestURI(),
                "ip=" + request.getRemoteAddr());
    }
}
