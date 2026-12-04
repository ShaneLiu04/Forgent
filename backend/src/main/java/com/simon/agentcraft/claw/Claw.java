package com.simon.agentcraft.claw;

import java.util.Map;

/**
 * Claw 接口：AgentCraft-Claw 的统一工具能力抽象
 */
public interface Claw<T, R> {
    String getClawId();
    String getClawName();
    String getClawDescription();
    ClawType getClawType();
    String getCapability();
    R execute(T input);
    default boolean isHealthy() { return true; }
    default Map<String, Object> getParameterSchema() { return Map.of(); }
    enum ClawType { BUILT_IN, EXTERNAL, CUSTOM }
}
