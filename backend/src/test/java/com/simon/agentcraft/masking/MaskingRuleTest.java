package com.simon.agentcraft.masking;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 脱敏规则管理器单元测试
 */
class MaskingRuleTest {

    private MaskingRule maskingRule;

    @BeforeEach
    void setUp() {
        maskingRule = new MaskingRule();
    }

    @Test
    void testPhonePatternMatches() {
        assertTrue(maskingRule.matches(MaskingRule.RULE_PHONE, "13812345678"));
        assertTrue(maskingRule.matches(MaskingRule.RULE_PHONE, "19987654321"));
        assertFalse(maskingRule.matches(MaskingRule.RULE_PHONE, "23812345678"));
        assertFalse(maskingRule.matches(MaskingRule.RULE_PHONE, "1381234567"));
    }

    @Test
    void testIdCardPatternMatches() {
        assertTrue(maskingRule.matches(MaskingRule.RULE_ID_CARD, "110101199001011234"));
        assertTrue(maskingRule.matches(MaskingRule.RULE_ID_CARD, "110101900101123"));
        assertFalse(maskingRule.matches(MaskingRule.RULE_ID_CARD, "11010119900101123"));
    }

    @Test
    void testEmailPatternMatches() {
        assertTrue(maskingRule.matches(MaskingRule.RULE_EMAIL, "test@example.com"));
        assertTrue(maskingRule.matches(MaskingRule.RULE_EMAIL, "user.name@sub.domain.co"));
        assertFalse(maskingRule.matches(MaskingRule.RULE_EMAIL, "not-an-email"));
    }

    @Test
    void testBankCardPatternMatches() {
        assertTrue(maskingRule.matches(MaskingRule.RULE_BANK_CARD, "6222021234567890123"));
        assertTrue(maskingRule.matches(MaskingRule.RULE_BANK_CARD, "1234567890123456"));
        assertFalse(maskingRule.matches(MaskingRule.RULE_BANK_CARD, "1234567890123"));
    }

    @Test
    void testDetectRule() {
        assertEquals(MaskingRule.RULE_PHONE, maskingRule.detectRule("用户手机号: 13812345678"));
        assertEquals(MaskingRule.RULE_EMAIL, maskingRule.detectRule("联系邮箱: test@example.com"));
        assertNull(maskingRule.detectRule("没有敏感信息"));
    }

    @Test
    void testGetType() {
        assertEquals(MaskingType.PARTIAL, maskingRule.getType(MaskingRule.RULE_PHONE));
        assertEquals(MaskingType.HASH, maskingRule.getType(MaskingRule.RULE_PASSWORD));
        assertEquals(MaskingType.PARTIAL, maskingRule.getType("non-existent"));
    }

    @Test
    void testCustomRuleRegistration() {
        maskingRule.registerRule("custom", "\\d{4}", MaskingType.FULL);
        assertTrue(maskingRule.matches("custom", "1234"));
        assertEquals(MaskingType.FULL, maskingRule.getType("custom"));
    }
}
