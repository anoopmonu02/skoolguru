package com.smsweb.sms.services.admin;

import com.smsweb.sms.dto.DataHealthRowDto;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DataHealthServiceTest {

    private static long seq = 1;

    private static DataHealthRowDto row(String name, String father, String mobile, Long familyId, String familyMobile,
                                        String familyStatus, String aadhaar, String pen, String apaar) {
        return new DataHealthRowDto(seq++, UUID.randomUUID(), name, father, mobile, "1", "A", "Hindi", "12",
                aadhaar, pen, apaar, familyId, familyMobile, familyStatus);
    }

    private static DataHealthRowDto complete(String name, String father, String mobile, long familyId) {
        return row(name, father, mobile, familyId, mobile, "ACTIVE", "123456789012", "12345678901", "123456789012");
    }

    @SuppressWarnings("unchecked")
    private static int count(Map<String, Object> report, String key) {
        for (Map<String, Object> c : (List<Map<String, Object>>) report.get("checks")) {
            if (key.equals(c.get("key"))) return (Integer) c.get("count");
        }
        throw new AssertionError("no check " + key);
    }

    @Test
    void cleanStudentsHaveNoIssues() {
        List<DataHealthRowDto> rows = List.of(complete("A", "Ram", "9000000001", 1), complete("B", "Ram", "9000000001", 1));
        Map<String, Object> r = DataHealthService.build(rows, Set.of(1L));
        assertEquals(2, r.get("total"));
        assertEquals(0, r.get("needAttention"));
        for (String k : List.of("MOBILE_MISSING", "MOBILE_SHARED", "FAMILY_NOT_MAPPED", "APP_NOT_USED", "FATHER_MISSING",
                "AADHAAR_MISSING", "PEN_MISSING", "APAAR_MISSING")) {
            assertEquals(0, count(r, k), k);
        }
    }

    @Test
    void eachRuleFindsItsStudent() {
        List<DataHealthRowDto> rows = List.of(
                row("NoMobile", "X", "", null, null, null, "123456789012", "12345678901", "123456789012"),
                row("BadMobile", "Y", "98765", null, null, null, "123456789012", "12345678901", "123456789012"),
                complete("Shared1", "Ram Kumar", "9000000002", 2),
                complete("Shared2", "Shyam Lal", "9000000002", 2),
                complete("SameFather", "ram  kumar.", "9000000002", 2),       // same father as Shared1 after normalising
                row("Unmapped", "Z", "9000000003", null, null, null, "123456789012", "12345678901", "123456789012"),
                row("Mismatch", "Z2", "9000000004", 4L, "9000000099", "ACTIVE", "123456789012", "12345678901", "123456789012"),
                complete("NoApp", "P", "9000000005", 5),
                row("NoFather", " ", "9000000006", 6L, "9000000006", "ACTIVE", "123456789012", "12345678901", "123456789012"),
                row("NoIds", "Q", "9000000007", 7L, "9000000007", "ACTIVE", null, "", " "));
        Map<String, Object> r = DataHealthService.build(rows, Set.of(2L, 6L, 7L));
        assertEquals(2, count(r, "MOBILE_MISSING"));
        assertEquals(3, count(r, "MOBILE_SHARED"));        // all three students on the number with two different fathers
        assertEquals(2, count(r, "FAMILY_NOT_MAPPED"));    // not linked + linked to another number
        assertEquals(1, count(r, "APP_NOT_USED"));         // family 5 never signed in
        assertEquals(1, count(r, "FATHER_MISSING"));
        assertEquals(1, count(r, "AADHAAR_MISSING"));
        assertEquals(1, count(r, "PEN_MISSING"));
        assertEquals(1, count(r, "APAAR_MISSING"));
        // red/amber only: 2 mobile + 3 shared + 2 unmapped + 1 no father = 8 (app/ids are info)
        assertEquals(8, r.get("needAttention"));
    }

    @Test
    void inactiveFamilyAccountIsNotMapped() {
        DataHealthRowDto r = row("A", "F", "9000000008", 8L, "9000000008", "INACTIVE", "1", "1", "1");
        assertFalse(DataHealthService.isMapped(r));
        assertEquals(1, count(DataHealthService.build(List.of(r), Set.of()), "FAMILY_NOT_MAPPED"));
        assertEquals(0, count(DataHealthService.build(List.of(r), Set.of()), "APP_NOT_USED"));
    }

    @Test
    void namesAreComparedLoosely() {
        assertEquals(DataHealthService.normalizeName(" Ram  Kumar. "), DataHealthService.normalizeName("RAM KUMAR"));
        assertNotEquals(DataHealthService.normalizeName("Ram Kumar"), DataHealthService.normalizeName("Ram Lal"));
    }
}
