package com.smsweb.sms.services.users;

import com.smsweb.sms.services.security.LoginThrottleService;
import com.smsweb.sms.services.security.LoginThrottleService.Channel;
import org.springframework.stereotype.Component;

/**
 * Web sign-in throttling (POST /login), used by LoginRateLimitFilter, CustomAuthenticationFailureHandler and
 * CustomAuthenticationSuccessHandler. Public methods are unchanged; since Stage 2 (2026-11-28) the counting is done
 * by {@link LoginThrottleService} (channel WEB):
 *
 *   - per username (lower-cased, known or not): 5 different wrong passwords lock sign-in for 15 min, then 30, then 60
 *     (2 tries after each unlock, forgotten after 24 h). Typing the same wrong password again does not count.
 *     Enforced in every mode except "off", as before this change.
 *   - per IP: 30 wrong attempts, or wrong attempts on 20 different usernames (password spraying), in 15 min lock
 *     that address. Follows app.security.throttle.mode (log first). The old hard rule "20 failures lock the whole
 *     IP" is gone: one school shares one address.
 *
 * The IP comes from ClientIpResolver (proxy headers trusted only from app.security.trusted-proxies).
 * Admin password resets and the e-mail reset call LoginThrottleService.clear(WEB, username) to unlock at once.
 * In memory: a restart clears every count; one server only.
 */
@Component
public class WebLoginAttemptService {

    private final LoginThrottleService throttle;

    public WebLoginAttemptService(LoginThrottleService throttle) {
        this.throttle = throttle;
    }

    /** True if the username or the caller's IP is currently locked out (IP rule only in enforce mode). */
    public boolean isBlocked(String username, String ip) {
        return throttle.shouldBlock(Channel.WEB, username, ip);
    }

    /** Minutes left on the longest applicable lockout (rounded up), 0 if none. */
    public long remainingMinutes(String username, String ip) {
        return throttle.remainingMinutes(Channel.WEB, username, ip);
    }

    /** Records a failed attempt. Without the typed password every failure counts (no repeated-password rule). */
    public void recordFailure(String username, String ip) {
        recordFailure(username, null, ip);
    }

    /** Records a failed attempt; the same wrong password typed again is not counted twice. */
    public void recordFailure(String username, String typedPassword, String ip) {
        throttle.recordFailure(Channel.WEB, username, typedPassword, ip);
    }

    /** Successful login clears that username's counter (the IP counter decays on its own). */
    public void recordSuccess(String username) {
        throttle.recordSuccess(Channel.WEB, username);
    }
}
