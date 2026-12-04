package com.simon.agentcraft.harness.output;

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
 * 输出安全 Harness
 *
 * <p>复用 GuardRailService 对 LLM 输出进行安全审查与免责声明追加判断。</p>
 */
@Slf4j
@Component
@Order(20)
@RequiredArgsConstructor
public class OutputHarness implements Harness {

    private final GuardRailService guardRailService;

    @Override
    public String name() {
        return "output-safety";
    }

    @Override
    public boolean supports(HarnessLevel level) {
        return level == HarnessLevel.POST_OUTPUT;
    }

    @Override
    public HarnessDecision evaluate(HarnessContext context) {
        String output = context.getOutputText();
        if (output == null || output.isBlank()) {
            return HarnessDecision.allow("输出为空");
        }

        // 检测专业建议场景
        GuardRailService.OutputContext adviceContext = guardRailService.detectAdviceContext(context.getGoal());

        GuardRailService.CheckResult result = guardRailService.checkOutput(output, adviceContext);
        if (result.isBlocked()) {
            log.warn("[OutputHarness] 输出被拦截: reason={}", result.getReason());
            return HarnessDecision.block(result.getReason(), "guardrail-output-block");
        }
        if (result.isWarning()) {
            return HarnessDecision.warn(result.getReason(), "guardrail-output-warn");
        }
        return HarnessDecision.allow("输出安全检查通过");
    }
}
