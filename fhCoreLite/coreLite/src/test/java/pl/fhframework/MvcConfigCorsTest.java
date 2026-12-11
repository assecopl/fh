package pl.fhframework;

import org.junit.Test;
import org.springframework.web.cors.CorsConfiguration;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

/**
 * Tests for the effective CORS configuration: no collision between allowed origins and origin
 * patterns, and a startup failure instead of a 500 on every cross-origin request.
 */
public class MvcConfigCorsTest {

    @Test
    public void emptyOriginsAllowNothing() {
        CorsConfiguration configuration = MvcConfig.buildCorsConfiguration(
                empty(), empty(), empty(), empty(), true);

        assertNull(configuration.checkOrigin("https://other.example"));
        assertNull(configuration.getAllowedOrigins());
    }

    @Test(expected = IllegalStateException.class)
    public void wildcardWithCredentialsFailsAtStartup() {
        MvcConfig.buildCorsConfiguration(origins("*"), empty(), empty(), empty(), true);
    }

    @Test
    public void wildcardWithoutCredentialsIsAllowed() {
        CorsConfiguration configuration = MvcConfig.buildCorsConfiguration(
                origins("*"), empty(), empty(), empty(), false);

        assertNotNull(configuration.checkOrigin("https://other.example"));
    }

    @Test
    public void explicitOriginsWithCredentialsWork() {
        CorsConfiguration configuration = MvcConfig.buildCorsConfiguration(
                origins("https://a.example"), empty(), empty(), empty(), true);

        assertEquals("https://a.example", configuration.checkOrigin("https://a.example"));
        assertNull(configuration.checkOrigin("https://other.example"));
    }

    @Test
    public void originPatternsAreSeparateFromOrigins() {
        CorsConfiguration configuration = MvcConfig.buildCorsConfiguration(
                empty(), origins("https://*.example"), empty(), empty(), true);

        assertEquals("https://a.example", configuration.checkOrigin("https://a.example"));
        assertNull(configuration.checkOrigin("https://a.other"));
        assertNull(configuration.getAllowedOrigins());
        assertNotNull(configuration.getAllowedOriginPatterns());
    }

    private static List<String> origins(String... values) {
        return Arrays.asList(values);
    }

    private static List<String> empty() {
        return Collections.emptyList();
    }
}
