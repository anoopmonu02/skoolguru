package com.smsweb.sms.config;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import com.smsweb.sms.services.security.ClientIpResolver;
import com.smsweb.sms.services.users.WebLoginAttemptService;

import java.io.IOException;

public class CustomAuthenticationFailureHandler implements AuthenticationFailureHandler {

    private static final Logger log = LoggerFactory.getLogger(CustomAuthenticationFailureHandler.class);

    private final WebLoginAttemptService attempts;
    private final ClientIpResolver ipResolver;

    public CustomAuthenticationFailureHandler(WebLoginAttemptService attempts, ClientIpResolver ipResolver) {
        this.attempts = attempts;
        this.ipResolver = ipResolver;
    }

    /** Proxy headers are believed only from app.security.trusted-proxies (see ClientIpResolver). */
    private String clientIp(HttpServletRequest request) {
        return ipResolver.resolve(request);
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response, AuthenticationException exception) throws IOException, ServletException {
        log.info("Inside onAuthenticationFailure");
        request.getSession().setAttribute("errorMessage", exception.getMessage());
        log.warn("Authentication failed: {}", exception.getMessage());

        // Count this failure against both the username and the IP. Unknown
        // usernames count too - otherwise probing for valid accounts is free.
        // The typed password is passed only so a repeated identical wrong password is not counted twice;
        // only a keyed, short-lived fingerprint of it is kept in memory, never the text, never logged.
        attempts.recordFailure(request.getParameter("username"), request.getParameter("password"), clientIp(request));
        response.sendRedirect(request.getContextPath() + "/login?error=true");
    }


}
