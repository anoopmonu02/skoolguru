package com.smsweb.sms.config;

import com.smsweb.sms.services.security.ClientIpResolver;
import com.smsweb.sms.services.security.LoginThrottleService;
import com.smsweb.sms.services.security.TurnstileService;
import com.smsweb.sms.services.users.WebLoginAttemptService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Rejects POST /login while the username or the caller's IP is locked out, BEFORE Spring Security attempts
 * authentication. Password never checked while locked, so an attacker gets no timing signal and the database
 * is not touched. Stage 2 fix pass (28 Nov 2026) added the Turnstile CAPTCHA hook: when the throttle service
 * decides a CAPTCHA is needed and Turnstile is configured, the response's cf-turnstile-response field is
 * verified and a failure sends the sign-in to /login?captcha=required without touching the password.
 */
public class LoginRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(LoginRateLimitFilter.class);

    private final WebLoginAttemptService attempts;
    private final ClientIpResolver ipResolver;
    private final LoginThrottleService throttle;      // may be null: no CAPTCHA logic
    private final TurnstileService turnstile;         // may be null: no CAPTCHA configured

    public LoginRateLimitFilter(WebLoginAttemptService attempts, ClientIpResolver ipResolver) {
        this(attempts, ipResolver, null, null);
    }

    public LoginRateLimitFilter(WebLoginAttemptService attempts, ClientIpResolver ipResolver,
                                LoginThrottleService throttle, TurnstileService turnstile) {
        this.attempts = attempts;
        this.ipResolver = ipResolver;
        this.throttle = throttle;
        this.turnstile = turnstile;
    }

    /** X-Forwarded-For is believed only when the request comes from a trusted proxy. */
    private String clientIp(HttpServletRequest request) {
        return ipResolver.resolve(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {

        boolean isLoginPost = "POST".equalsIgnoreCase(request.getMethod())
                && request.getRequestURI().endsWith("/login");

        if (isLoginPost) {
            String username = request.getParameter("username");
            String ip       = clientIp(request);
            if (attempts.isBlocked(username, ip)) {
                long mins = attempts.remainingMinutes(username, ip);
                response.sendRedirect(request.getContextPath() + "/login?locked=" + mins);
                return;                          // password never checked, DB never queried
            }
            // Turnstile CAPTCHA. Fail-open when the service is absent or Cloudflare cannot be reached.
            if (throttle != null && turnstile != null) {
                try {
                    if (throttle.captchaRequired(username, ip)) {
                        TurnstileService.Result r = turnstile.verify(
                                request.getParameter("cf-turnstile-response"), ip);
                        if (r == TurnstileService.Result.FAILED) {
                            response.sendRedirect(request.getContextPath() + "/login?captcha=required");
                            return;
                        }
                    }
                } catch (RuntimeException e) {
                    log.warn("Turnstile check failed, allowing the sign-in: {}", e.toString());
                }
            }
        }
        chain.doFilter(request, response);
    }
}
