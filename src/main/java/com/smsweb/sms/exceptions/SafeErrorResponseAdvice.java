package com.smsweb.sms.exceptions;

import com.smsweb.sms.dto.mobile.ApiResponse;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Cleans technical error text out of every @ResponseBody / ResponseEntity answer (web AJAX and the
 * mobile API) just before it is written: Map entries whose key mentions "error" or is "message",
 * mobile ApiResponse messages, and plain String bodies. Normal messages pass through unchanged.
 * See SafeErrorMessages.
 */
@ControllerAdvice
public class SafeErrorResponseAdvice implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType contentType,
                                  Class<? extends HttpMessageConverter<?>> converterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        try {
            String where = request.getURI().getPath();
            if (body instanceof String s) {
                return SafeErrorMessages.clean(s, where);
            }
            if (body instanceof ApiResponse<?> api && !api.isSuccess()) {
                api.setMessage(SafeErrorMessages.clean(api.getMessage(), where));
                return api;
            }
            if (body instanceof Map<?, ?> map) {
                return cleanMap(map, where, 0);
            }
        } catch (RuntimeException ignored) {
            // never let cleaning break a response
        }
        return body;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object cleanMap(Map<?, ?> map, String where, int depth) {
        Map<Object, Object> changed = null;
        for (Map.Entry<?, ?> e : map.entrySet()) {
            Object v = e.getValue();
            Object nv = v;
            if (v instanceof String s && isErrorKey(String.valueOf(e.getKey()))) {
                nv = SafeErrorMessages.clean(s, where);
            } else if (v instanceof Map<?, ?> inner && depth < 2) {
                nv = cleanMap(inner, where, depth + 1);
            }
            if (nv != v) {
                if (changed == null) changed = new LinkedHashMap<>((Map) map);
                changed.put(e.getKey(), nv);
            }
        }
        if (changed == null) return map;
        try {
            ((Map) map).putAll(changed); // keep the original map type when it is mutable
            return map;
        } catch (UnsupportedOperationException immutable) {
            return changed;
        }
    }

    static boolean isErrorKey(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        return k.contains("error") || k.equals("message") || k.equals("msg") || k.endsWith("_not_allowed");
    }
}
