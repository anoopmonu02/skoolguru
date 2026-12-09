package com.smsweb.sms.config;

import com.smsweb.sms.services.security.ClientIpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.ForwardedHeaderFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * NEW (Stage 2, login security gap 1). Spring's ForwardedHeaderFilter applies Forwarded / X-Forwarded-* headers
 * (host, proto, prefix and, since Spring 6.1, the client address) from EVERY caller. Registered alone, any visitor
 * could set X-Forwarded-For and the whole app (login limits, logs) would believe the invented address.
 *
 * This wrapper keeps the same behaviour for requests that arrive from a trusted proxy (app.security.trusted-proxies:
 * Cloudflare Tunnel / nginx / Docker on private addresses by default) and, for everyone else, only REMOVES those
 * headers (ForwardedHeaderFilter's remove-only mode), so redirects and the client address stay the real ones.
 *
 * If a customer's proxy connects from a public address (for example Cloudflare straight to port 9090), add that
 * proxy's ranges to TRUSTED_PROXIES, otherwise redirects are built without the proxy's https host.
 */
public class TrustedForwardedHeaderFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(TrustedForwardedHeaderFilter.class);

    private final ClientIpResolver ipResolver;
    private final ForwardedHeaderFilter apply = new ForwardedHeaderFilter();
    private final ForwardedHeaderFilter removeOnly = new ForwardedHeaderFilter();
    private volatile boolean warned;

    public TrustedForwardedHeaderFilter(ClientIpResolver ipResolver) {
        this.ipResolver = ipResolver;
        this.removeOnly.setRemoveOnly(true);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean trusted = ipResolver.isTrustedProxy(request.getRemoteAddr());
        if (!trusted && !warned && (request.getHeader("X-Forwarded-For") != null || request.getHeader("X-Forwarded-Proto") != null
                || request.getHeader("Forwarded") != null)) {
            warned = true;   // once per start-up: a real proxy on a public address shows up here
            log.warn("SECURITY forwarded headers ignored: they came from an address that is not in app.security.trusted-proxies. "
                    + "If this server is behind a proxy on a public address, add that proxy to TRUSTED_PROXIES.");
        }
        (trusted ? apply : removeOnly).doFilter(request, response, chain);
    }

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }
}
