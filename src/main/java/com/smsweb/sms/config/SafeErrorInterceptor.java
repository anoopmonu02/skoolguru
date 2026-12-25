package com.smsweb.sms.config;

import com.smsweb.sms.exceptions.SafeErrorMessages;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.support.RequestContextUtils;

import java.util.Locale;
import java.util.Map;

/**
 * Cleans technical error text out of page messages: model attributes and flash (redirect) messages
 * whose name mentions "error" (error, imgerror, studentError, ...). Runs after the controller and
 * before the page is drawn. Normal messages are untouched. See SafeErrorMessages.
 */
public class SafeErrorInterceptor implements HandlerInterceptor {

    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView mav) {
        try {
            String where = request.getRequestURI();
            if (mav != null) clean(mav.getModel(), where);
            FlashMap flash = RequestContextUtils.getOutputFlashMap(request);
            if (flash != null) clean(flash, where);
        } catch (RuntimeException ignored) {
            // never let cleaning break a page
        }
    }

    private static void clean(Map<String, Object> attrs, String where) {
        for (Map.Entry<String, Object> e : attrs.entrySet()) {
            if (e.getValue() instanceof String s && e.getKey().toLowerCase(Locale.ROOT).contains("error")) {
                String cleaned = SafeErrorMessages.clean(s, where);
                if (!cleaned.equals(s)) e.setValue(cleaned);
            }
        }
    }
}
