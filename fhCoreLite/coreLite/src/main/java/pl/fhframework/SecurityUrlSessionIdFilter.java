package pl.fhframework;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import pl.fhframework.core.security.SecurityEventLogger;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * Reports requests carrying a session identifier in the URL ({@code ;jsessionid=...}).
 *
 * The framework does not honour URL rewriting for sessions, so nothing is blocked - the attempt is
 * only made visible as {@code SEC_URL_SESSION_ID}.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SecurityUrlSessionIdFilter extends OncePerRequestFilter {

    private static final String URL_SESSION_ID = ";jsessionid=";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String requestUri = request.getRequestURI();
        if (requestUri != null && requestUri.toLowerCase().contains(URL_SESSION_ID)) {
            SecurityEventLogger.warn(SecurityEventLogger.URL_SESSION_ID,
                    "path=" + requestUri,
                    "method=" + request.getMethod(),
                    "ip=" + request.getRemoteAddr());
        }
        filterChain.doFilter(request, response);
    }
}
