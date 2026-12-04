package com.simon.agentcraft.masking;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 脱敏上下文单元测试
 */
class MaskingContextTest {

    @Test
    void testSetAndGetRole() {
        MaskingContext.setCurrentRole("ADMIN");
        assertEquals("ADMIN", MaskingContext.getCurrentRole());

        MaskingContext.setCurrentRole("user");
        assertEquals("USER", MaskingContext.getCurrentRole()); // 应转为大写

        MaskingContext.clear();
        assertNull(MaskingContext.getCurrentRole());
    }

    @Test
    void testContextSetFlag() {
        assertFalse(MaskingContext.isContextSet());
        MaskingContext.setCurrentRole("ADMIN");
        assertTrue(MaskingContext.isContextSet());
        MaskingContext.clear();
        assertFalse(MaskingContext.isContextSet());
    }

    @Test
    void testSetNullRole() {
        MaskingContext.setCurrentRole(null);
        assertNull(MaskingContext.getCurrentRole());
        assertFalse(MaskingContext.isContextSet());
    }

    @Test
    void testSetEmptyRole() {
        MaskingContext.setCurrentRole("");
        assertNull(MaskingContext.getCurrentRole());
        assertFalse(MaskingContext.isContextSet());
    }

    @Test
    void testGetRoleMaskingType() {
        MaskingConfig config = new MaskingConfig();
        config.init();

        MaskingContext.setCurrentRole("ADMIN");
        assertNull(MaskingContext.getRoleMaskingType(config)); // ADMIN 对应 NONE

        MaskingContext.setCurrentRole("USER");
        assertEquals(MaskingType.FULL, MaskingContext.getRoleMaskingType(config));

        MaskingContext.setCurrentRole("AUDITOR");
        assertEquals(MaskingType.PARTIAL, MaskingContext.getRoleMaskingType(config));

        MaskingContext.clear();
    }

    @Test
    void testGetRoleMaskingTypeWithUnknownRole() {
        MaskingConfig config = new MaskingConfig();
        config.init();

        MaskingContext.setCurrentRole("UNKNOWN");
        assertEquals(MaskingType.FULL, MaskingContext.getRoleMaskingType(config)); // 未知角色默认 FULL

        MaskingContext.clear();
    }

    @Test
    void testGetRoleMaskingTypeWithNullRole() {
        MaskingConfig config = new MaskingConfig();
        config.init();

        MaskingContext.clear();
        assertEquals(MaskingType.FULL, MaskingContext.getRoleMaskingType(config)); // 无角色默认 FULL
    }
}
