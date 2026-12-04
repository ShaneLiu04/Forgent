package com.simon.agentcraft.masking;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 数据脱敏引擎单元测试
 */
class DataMaskingEngineTest {

    private DataMaskingEngine engine;
    private MaskingRule maskingRule;
    private MaskingConfig maskingConfig;

    @BeforeEach
    void setUp() {
        maskingRule = new MaskingRule();
        maskingConfig = new MaskingConfig();
        maskingConfig.init();
        engine = new DataMaskingEngine(maskingRule, maskingConfig);
    }

    @Test
    void testMaskStringFull() {
        String result = engine.mask("13812345678", MaskingType.FULL);
        assertEquals("***********", result);
    }

    @Test
    void testMaskStringPartial() {
        String result = engine.mask("13812345678", MaskingType.PARTIAL);
        // 默认保留前3后4位
        assertEquals("138****5678", result);
    }

    @Test
    void testMaskStringHash() {
        String result = engine.mask("password123", MaskingType.HASH);
        assertNotNull(result);
        assertEquals(64, result.length()); // SHA-256 固定为64位十六进制
    }

    @Test
    void testMaskStringReplace() {
        String result = engine.mask("secret", MaskingType.REPLACE, "[隐藏]", 3, 4);
        assertEquals("[隐藏]", result);
    }

    @Test
    void testMaskStringWithShortValue() {
        // 短字符串使用部分掩码时，如果长度不足，应退化为全掩码
        String result = engine.mask("123", MaskingType.PARTIAL, "*", 3, 4);
        assertEquals("***", result);
    }

    @Test
    void testMaskByRulePhone() {
        String result = engine.maskByRule("13812345678", "USER");
        assertEquals("138****5678", result);
    }

    @Test
    void testMaskByRuleEmail() {
        String result = engine.maskByRule("test@example.com", "USER");
        // 邮箱默认保留前缀1位和域名
        assertTrue(result.contains("@example.com"));
    }

    @Test
    void testAdminRoleBypass() {
        // ADMIN 角色不脱敏
        String result = engine.maskByRule("13812345678", "ADMIN");
        assertEquals("13812345678", result);
    }

    @Test
    void testMaskObjectWithSensitiveField() {
        TestUser user = new TestUser();
        user.setUsername("zhangsan");
        user.setPhone("13812345678");
        user.setEmail("zhangsan@example.com");

        engine.mask(user, MaskingLevel.L2_API, "USER");

        assertEquals("zhangsan", user.getUsername()); // 未标注 @SensitiveField，不脱敏
        assertEquals("138****5678", user.getPhone());
        assertEquals("z****@example.com", user.getEmail());
    }

    @Test
    void testMaskObjectAdminRole() {
        TestUser user = new TestUser();
        user.setPhone("13812345678");

        engine.mask(user, MaskingLevel.L2_API, "ADMIN");

        // ADMIN 不脱敏
        assertEquals("13812345678", user.getPhone());
    }

    @Test
    void testMaskContentByRegex() {
        String content = "用户 phone:13812345678, email:zhangsan@example.com";
        String result = engine.maskContentByRegex(content, "USER");
        assertTrue(result.contains("138****5678"));
        assertTrue(result.contains("z****@example.com"));
    }

    @Test
    void testNullValue() {
        assertNull(engine.mask(null, MaskingType.FULL));
        assertNull(engine.maskByRule(null, "USER"));
    }

    @Test
    void testEmptyString() {
        assertEquals("", engine.mask("", MaskingType.FULL));
        assertEquals("", engine.maskByRule("", "USER"));
    }

    @Test
    void testDisabledConfig() {
        maskingConfig.setEnabled(false);
        String result = engine.maskByRule("13812345678", "USER");
        // 脱敏禁用，应返回原值
        assertEquals("13812345678", result);
    }

    /**
     * 测试用实体类
     */
    static class TestUser {
        private String username;

        @SensitiveField(type = MaskingType.PARTIAL, keepPrefix = 3, keepSuffix = 4)
        private String phone;

        @SensitiveField(type = MaskingType.PARTIAL, keepPrefix = 1, keepSuffix = 0)
        private String email;

        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getPhone() { return phone; }
        public void setPhone(String phone) { this.phone = phone; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
    }
}
