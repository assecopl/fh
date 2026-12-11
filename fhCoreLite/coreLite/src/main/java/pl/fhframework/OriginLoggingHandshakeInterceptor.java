package pl.fhframework;

import org.springframework.http.HttpHeaders;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import pl.fhframework.core.security.SecurityEventLogger;

import java.util.List;
import java.util.Map;

/**
 * Makes WebSocket handshake decisions visible: a rejected {@code Origin} and a handshake without
 * {@code Origin} are logged as {@code SEC_WS_ORIGIN_REJECTED} / {@code SEC_WS_NO_ORIGIN}.
 *
 * A handshake without {@code Origin} is still accepted (non-browser clients rely on it); the aim is
 * detection. When no allowed origins are configured, the decision is left to Spring's default
 * same-origin policy.
 */
public class OriginLoggingHandshakeInterceptor implements HandshakeInterceptor {

    private final List<String> allowedOrigins;

    public OriginLoggingHandshakeInterceptor(List<String> allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        String origin = request.getHeaders().getOrigin();
        String ip = request.getRemoteAddress() == null ? null : request.getRemoteAddress().toString();

        if (origin == null) {
            SecurityEventLogger.warn(SecurityEventLogger.WS_NO_ORIGIN,
                    "ip=" + ip,
                    "userAgent=" + request.getHeaders().getFirst(HttpHeaders.USER_AGENT));
            return true;
        }
        if (isAllowed(origin)) {
            return true;
        }

        SecurityEventLogger.warn(SecurityEventLogger.WS_ORIGIN_REJECTED,
                "origin=" + origin,
                "ip=" + ip);
        return false;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
    }

    private boolean isAllowed(String origin) {
        if (allowedOrigins == null || allowedOrigins.isEmpty()) {
            return true;
        }
        for (String allowedOrigin : allowedOrigins) {
            if ("*".equals(allowedOrigin) || allowedOrigin.equalsIgnoreCase(origin)) {
                return true;
            }
        }
        return false;
    }
}
