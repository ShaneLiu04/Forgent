package com.simon.agentcraft.loop.reflection;

import com.simon.agentcraft.agent.SelfReflection;
import com.simon.agentcraft.loop.api.Loop;
import com.simon.agentcraft.loop.api.LoopContext;
import com.simon.agentcraft.loop.api.LoopOutcome;
import com.simon.agentcraft.service.rag.RetrievedChunk;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 自反思循环（ReAct 内循环增强）
 *
 * <p>将原本固定 2 轮、失败后放弃的 SelfReflection 改造为可配置的循环组件，
 * 根据置信度和问题类型决定重检索或追加生成。</p>
 */
@Slf4j
@Component
@Order(30)
public class ReflectionLoop implements Loop {

    private static final String REFLECTION_RESULT_KEY = "reflectionResult";
    private static final String REFLECTION_RETRY_COUNT_KEY = "reflectionRetryCount";

    @Override
    public String name() {
        return "reflection";
    }

    @Override
    public LoopOutcome evaluate(LoopContext context) {
        Object resultObj = context.getAttribute(REFLECTION_RESULT_KEY);
        if (!(resultObj instanceof SelfReflection.ReflectionResult result)) {
            return LoopOutcome.continueLoop("无 Reflection 结果");
        }

        if (result.isPassed()) {
            return LoopOutcome.continueLoop("Reflection 通过");
        }

        int retryCount = getRetryCount(context);
        if (retryCount < 1) {
            context.setAttribute(REFLECTION_RETRY_COUNT_KEY, retryCount + 1);
            context.setAttribute("reflectionIssues", result.getIssues());
            log.info("[ReflectionLoop] 自反思未通过，触发重检索: issues={}", result.getIssues());
            return LoopOutcome.retry("自反思未通过，尝试补充检索: " + result.getReason());
        }

        log.info("[ReflectionLoop] 自反思重试次数用尽，进入降级");
        return LoopOutcome.complete("自反思未通过但已尽力，返回当前答案并标记");
    }

    /**
     * 根据自反思发现的问题，判断是否需要切换检索策略
     */
    public boolean shouldBroadenRetrieval(List<String> issues) {
        if (issues == null) return false;
        return issues.stream().anyMatch(i ->
                i.contains("source") || i.contains("fact") || i.contains("complete") ||
                        i.contains("来源") || i.contains("事实") || i.contains("完整"));
    }

    private int getRetryCount(LoopContext context) {
        Object count = context.getAttribute(REFLECTION_RETRY_COUNT_KEY);
        return count instanceof Number n ? n.intValue() : 0;
    }
}
