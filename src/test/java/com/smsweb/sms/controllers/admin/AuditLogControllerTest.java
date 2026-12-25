package com.smsweb.sms.controllers.admin;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AuditLogControllerTest {

    @Test
    void everyAuditedActionLandsInTheRightCard() {
        assertEquals("FEES", AuditLogController.groupOf("FEE_SUBMIT"));
        assertEquals("FEES", AuditLogController.groupOf("BALANCE_PAYMENT"));
        assertEquals("CANCELLED", AuditLogController.groupOf("FEE_CANCEL"));
        for (String a : new String[]{"DISCOUNT_ASSIGN", "DISCOUNT_REMOVE", "SIBLING_DISCOUNT_ASSIGN", "SIBLING_DISCOUNT_SETTING",
                "DISCOUNT_STRUCTURE_EDIT", "DISCOUNT_MONTH_CREATE", "DISCOUNT_HEAD_DELETE", "FULL_PAYMENT_SAVE"}) {
            assertEquals("DISCOUNTS", AuditLogController.groupOf(a), a);
        }
        for (String a : new String[]{"FEE_STRUCTURE_CREATE", "FEE_MONTH_EDIT", "FEE_HEAD_EDIT", "FEE_DATE_SAVE", "FINE_DELETE", "FINE_HEAD_CREATE"}) {
            assertEquals("STRUCTURE", AuditLogController.groupOf(a), a);
        }
        assertEquals("OPENING", AuditLogController.groupOf("OPENING_BALANCE_SAVE"));
        assertEquals("OTHER", AuditLogController.groupOf("SOMETHING_NEW"));
    }
}
