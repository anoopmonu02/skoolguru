package com.smsweb.sms.controllers;


import com.smsweb.sms.services.security.ClientIpResolver;
import com.smsweb.sms.services.security.LoginThrottleService;
import com.smsweb.sms.services.security.ThrottleSettings;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class UserController {
    private static final Logger log = LoggerFactory.getLogger(UserController.class);

    @Autowired(required = false)
    private LoginThrottleService throttle;

    @Autowired(required = false)
    private ThrottleSettings throttleSettings;

    @Autowired(required = false)
    private ClientIpResolver clientIp;

    @GetMapping("/login")
    public String login(HttpServletRequest request, HttpServletResponse response, Model model) {
        log.info("Inside login");

        // Prevent browser from caching the login page.
        // A cached page has a stale _csrf token in its hidden field — when the
        // XSRF-TOKEN cookie is refreshed (e.g. after our CSRF fix), the old form
        // token won't match the new cookie → silent CSRF failure → "nothing happened".
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setDateHeader("Expires", 0);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated() &&
                !authentication.getPrincipal().equals("anonymousUser")) {
            return "redirect:/dashboard";
        }

        // Cloudflare Turnstile (gap fill, 29 Nov 2026): the site key is public. Shown only when the CAPTCHA
        // switch is on and this address, or the username in ?captcha=required, has had several wrong
        // passwords. Any failure here simply shows the normal page without the widget.
        try {
            if (throttle != null && throttleSettings != null && clientIp != null
                    && throttle.captchaEnabled()
                    && (request.getParameter("captcha") != null || throttle.captchaRequiredForIp(clientIp.resolve(request)))) {
                model.addAttribute("captchaSiteKey", throttleSettings.turnstileSiteKey());
            }
        } catch (RuntimeException e) {
            log.warn("Could not decide whether to show the CAPTCHA: {}", e.getMessage());
        }
        return "login";
    }

}
