package com.smsweb.sms.services.audit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Put on a controller method that changes money data. MoneyAuditAspect then writes one audit_log
 * row per call - who, branch, session, device, IP, the record before and after, success or failure -
 * without any change to the method's own code. A failure to write the audit row never affects the
 * method.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AuditMoney {

    /** e.g. FEE_SUBMIT, FEE_CANCEL, DISCOUNT_ASSIGN, FEE_STRUCTURE_EDIT. */
    String action();

    /** The entity changed, used to load "before" and "after" values. void.class = request values only. */
    Class<?> entity() default void.class;

    /** Where the record id comes from: PATH_ID ({id} in the URL), ARG_ID (getId() of the entity argument),
     *  BODY_KEY (a key of the JSON body / request parameter, see idKey) or NONE. */
    IdSource idFrom() default IdSource.NONE;

    /** Parameter / JSON key holding the id when idFrom = BODY_KEY. */
    String idKey() default "id";

    /** Reason recorded when the screen sends none (e.g. fee cancellation has no reason box yet). */
    String defaultReason() default "";

    enum IdSource { NONE, PATH_ID, ARG_ID, BODY_KEY }
}
