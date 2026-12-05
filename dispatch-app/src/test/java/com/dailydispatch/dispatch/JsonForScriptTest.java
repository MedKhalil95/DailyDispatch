package com.dailydispatch.dispatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.dailydispatch.dispatch.web.JsonForScript;
import org.junit.jupiter.api.Test;

class JsonForScriptTest {

    @Test
    void aClosingScriptTagCannotEscapeTheInlineScript() {
        String json = "{\"display_name\":\"</script><script>alert(1)</script>\"}";
        String safe = JsonForScript.escape(json);
        assertFalse(safe.contains("<"), safe);
        assertFalse(safe.contains(">"), safe);
        assertEquals("{\"display_name\":\"\\u003c/script\\u003e\\u003cscript\\u003ealert(1)\\u003c/script\\u003e\"}", safe);
    }

    @Test
    void ampersandsAndJsLineSeparatorsAreEscaped() {
        assertEquals("{\"a\":\"x\\u0026y\\u2028z\\u2029\"}", JsonForScript.escape("{\"a\":\"x&y\u2028z\u2029\"}"));
    }

    @Test
    void ordinaryJsonAndArabicNamesPassThroughUnchanged() {
        String json = "{\"username\":\"hossam\",\"role\":\"employee\",\"display_name\":\"حسام\"}";
        assertEquals(json, JsonForScript.escape(json));
    }
}
