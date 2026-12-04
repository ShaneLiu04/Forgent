package com.simon.agentcraft.craft;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class CraftEngineHelpersTest {

    @ParameterizedTest
    @ValueSource(strings = {"确认", "可以。", "OK", "yes", " 同意 ", "LGTM"})
    void recognisesExplicitApproval(String reply) {
        assertThat(CraftEngine.isApproval(reply)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"可以，但是第三步改成先做竞品分析", "不行", "重新规划", "增加数据来源"})
    void treatsAnythingElseAsModificationFeedback(String reply) {
        assertThat(CraftEngine.isApproval(reply)).isFalse();
    }

    @Test
    void parsesOnlyNumericUserIds() {
        assertThat(CraftEngine.parseUserId("42")).isEqualTo(42L);
        assertThat(CraftEngine.parseUserId("openclaw:42")).isNull();
        assertThat(CraftEngine.parseUserId(null)).isNull();
    }
}
