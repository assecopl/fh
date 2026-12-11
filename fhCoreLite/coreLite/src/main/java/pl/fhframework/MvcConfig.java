package pl.fhframework;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.annotation.Order;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.CookieLocaleResolver;
import org.springframework.web.servlet.i18n.LocaleChangeInterceptor;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

@Configuration
@Slf4j
public class MvcConfig {

    @Value("${fh.web.cors.origins:}")
    private List<String> corsOrigins;
    @Value("${fh.web.cors.origin-patterns:}")
    private List<String> corsOriginPatterns;
    @Value("${fh.web.cors.methods:}")
    private List<String> corsMethods;
    @Value("${fh.web.cors.headers:}")
    private List<String> corsHeaders;
    @Value("${fh.web.cors.allowCredentials:false}")
    private Boolean corsAllowCredentials;


    @Bean
    public ServletListenerRegistrationBean<HttpSessionEventPublisher> httpSessionEventPublisher() {
        return new ServletListenerRegistrationBean<>(new HttpSessionEventPublisher());
    }

    @Bean
    public LocaleChangeInterceptor localeChangeInterceptor() {
        LocaleChangeInterceptor lci = new LocaleChangeInterceptor();
        lci.setParamName("lang");
        return lci;
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = buildCorsConfiguration(
                corsOrigins, corsOriginPatterns, corsMethods, corsHeaders, corsAllowCredentials);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    /**
     * Builds the effective CORS configuration. Exactly one of the two origin lists is used, so
     * {@code allowedOrigins} and {@code allowedOriginPatterns} never collide (Spring rejects
     * {@code *} combined with {@code allowCredentials=true} on every request otherwise).
     *
     * @throws IllegalStateException at startup when {@code allowCredentials} is combined with {@code *}
     */
    static CorsConfiguration buildCorsConfiguration(List<String> origins, List<String> originPatterns,
                                                    List<String> methods, List<String> headers,
                                                    Boolean allowCredentials) {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> effectiveOrigins = origins == null ? Collections.emptyList() : origins;
        List<String> effectiveOriginPatterns = originPatterns == null ? Collections.emptyList() : originPatterns;

        if (!effectiveOrigins.isEmpty()) {
            configuration.setAllowedOrigins(effectiveOrigins);
        }
        if (!effectiveOriginPatterns.isEmpty()) {
            configuration.setAllowedOriginPatterns(effectiveOriginPatterns);
        }
        if (methods != null && !methods.isEmpty()) {
            configuration.setAllowedMethods(methods);
        }
        if (headers != null && !headers.isEmpty()) {
            configuration.setAllowedHeaders(headers);
        }
        configuration.setAllowCredentials(allowCredentials);

        if (Boolean.TRUE.equals(allowCredentials)
                && (containsWildcard(effectiveOrigins) || containsWildcard(effectiveOriginPatterns))) {
            throw new IllegalStateException("fh.web.cors: allowCredentials=true cannot be combined with '*'"
                    + " - configure explicit origins in fh.web.cors.origins or fh.web.cors.origin-patterns");
        }

        log.info("****************** CORS configuration: origins={}, originPatterns={}, allowCredentials={}"
                        + " *********************************",
                String.join(",", effectiveOrigins), String.join(",", effectiveOriginPatterns), allowCredentials);
        return configuration;
    }

    private static boolean containsWildcard(List<String> origins) {
        return origins != null && origins.stream().anyMatch(origin -> origin != null && "*".equals(origin.trim()));
    }
}
