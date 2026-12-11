package pl.fhframework;

import org.junit.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.security.Principal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Handshake decision of the Origin interceptor: a foreign origin is rejected, a missing origin is
 * accepted (detection only) and an unconfigured list leaves the decision to Spring.
 */
public class OriginLoggingHandshakeInterceptorTest {

    private static final String ALLOWED_ORIGIN = "https://portal.example";

    @Test
    public void acceptsConfiguredOrigin() throws Exception {
        assertTrue(intercept(origins(ALLOWED_ORIGIN), ALLOWED_ORIGIN));
    }

    @Test
    public void rejectsForeignOrigin() throws Exception {
        assertFalse(intercept(origins(ALLOWED_ORIGIN), "https://evil.example"));
    }

    @Test
    public void acceptsHandshakeWithoutOrigin() throws Exception {
        assertTrue(intercept(origins(ALLOWED_ORIGIN), null));
    }

    @Test
    public void acceptsWildcardConfiguration() throws Exception {
        assertTrue(intercept(origins("*"), "https://any.example"));
    }

    @Test
    public void leavesDecisionToSpringWhenNoOriginsConfigured() throws Exception {
        assertTrue(intercept(Collections.emptyList(), "https://any.example"));
    }

    private boolean intercept(List<String> allowedOrigins, String origin) throws Exception {
        HandshakeInterceptor interceptor = new OriginLoggingHandshakeInterceptor(allowedOrigins);
        return interceptor.beforeHandshake(
                new StubServerHttpRequest(origin),
                null,
                new org.springframework.web.socket.handler.TextWebSocketHandler(),
                new HashMap<>());
    }

    private static List<String> origins(String... values) {
        return Arrays.asList(values);
    }

    private static final class StubServerHttpRequest implements ServerHttpRequest {

        private final HttpHeaders headers = new HttpHeaders();

        private StubServerHttpRequest(String origin) {
            if (origin != null) {
                headers.set(HttpHeaders.ORIGIN, origin);
                headers.set(HttpHeaders.USER_AGENT, "junit");
            }
        }

        @Override
        public String getMethodValue() {
            return "GET";
        }

        @Override
        public URI getURI() {
            return URI.create("https://portal.example/socketForms");
        }

        @Override
        public HttpHeaders getHeaders() {
            return headers;
        }

        @Override
        public InputStream getBody() {
            return new ByteArrayInputStream(new byte[0]);
        }

        @Override
        public Principal getPrincipal() {
            return null;
        }

        @Override
        public InetSocketAddress getRemoteAddress() {
            return null;
        }

        @Override
        public InetSocketAddress getLocalAddress() {
            return null;
        }

        @Override
        public org.springframework.http.server.ServerHttpAsyncRequestControl getAsyncRequestControl(
                org.springframework.http.server.ServerHttpResponse response) {
            return null;
        }
    }

}
