package com.simon.agentcraft.harness.input;

import com.simon.agentcraft.harness.api.Harness;
import com.simon.agentcraft.harness.api.HarnessContext;
import com.simon.agentcraft.harness.api.HarnessDecision;
import com.simon.agentcraft.harness.api.HarnessLevel;
import com.simon.agentcraft.safety.GuardRailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 输入安全 Harness
 *
 * <p>复用 GuardRailService 对输入进行规则+语义双层安全检查，
 * 并转换为统一的 HarnessDecision。</p>
 */
@Slf4j
@Component
@Order(10)
@RequiredArgsConstructor
public class InputHarness implements Harness {

    private final GuardRailService guardRailService;

    @Override
    public String name() {
        return "input-safety";
    }

    @Override
    public boolean supports(HarnessLevel level) {
        return level == HarnessLevel.PRE_INPUT;
    }

    @Override
    public HarnessDecision evaluate(HarnessContext context) {
        String input = context.getInputText();
        if (input == null || input.isBlank()) {
            return HarnessDecision.allow("输入为空");
        }

        GuardRailService.CheckResult result = guardRailService.checkInput(input);
        if (result.isBlocked()) {
            log.warn("[InputHarness] 输入被拦截: reason={}", result.getReason());
            return HarnessDecision.block(result.getReason(), "guardrail-input-block");
        }
        if (result.isWarning()) {
            return HarnessDecision.warn(result.getReason(), "guardrail-input-warn");
        }
        return HarnessDecision.allow("输入安全检查通过");
    }
}
