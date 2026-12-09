package pl.fhframework.csrf;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;
import pl.fhframework.CommonHttpHeaders;

import java.io.IOException;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@Component
public class CsrfTokenFilter extends OncePerRequestFilter {

    @Value("${fh.web.cookie.secure:true}")
    private boolean secureCookie;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        CsrfToken csrf = (CsrfToken) request.getAttribute(CsrfToken.class.getName());

        if (csrf != null) {
            Cookie cookie = WebUtils.getCookie(request, CommonHttpHeaders.CSRF);

            String token = csrf.getToken();

            if (cookie == null || token != null && !token.equals(cookie.getValue())) {
                cookie = new Cookie(CommonHttpHeaders.CSRF, token);
                cookie.setPath("/");
                // Double-submit pattern: the cookie must stay readable for JavaScript, so no HttpOnly.
                cookie.setSecure(secureCookie);
                response.addCookie(cookie);
            }
        }

        filterChain.doFilter(request, response);
    }

}