package com.simon.agentcraft.claw;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import jakarta.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * ClawRegistry：工具爪注册中心，管理所有 Claw 工具的注册、发现和调用
 */
@Slf4j
@Component
public class ClawRegistry {

    private final Map<String, Claw<?, ?>> clawMap = new ConcurrentHashMap<>();
    private final Map<String, List<String>> capabilityIndex = new ConcurrentHashMap<>();

    private final List<Claw<?, ?>> claws;

    public ClawRegistry(List<Claw<?, ?>> claws) {
        this.claws = claws;
    }

    @PostConstruct
    public void init() {
        for (Claw<?, ?> claw : claws) {
            register(claw);
        }
        log.info("[ClawRegistry] 注册完成，共 {} 个 Claw 工具", clawMap.size());
    }

    public void register(Claw<?, ?> claw) {
        clawMap.put(claw.getClawId(), claw);
        capabilityIndex.computeIfAbsent(claw.getCapability(), k -> new ArrayList<>()).add(claw.getClawId());
        log.debug("[ClawRegistry] 注册 Claw: id={} name={} type={} capability={}",
                claw.getClawId(), claw.getClawName(), claw.getClawType(), claw.getCapability());
    }

    @SuppressWarnings("unchecked")
    public <T, R> Claw<T, R> getClaw(String clawId) {
        Claw<?, ?> claw = clawMap.get(clawId);
        if (claw == null) throw new IllegalArgumentException("Claw not found: " + clawId);
        return (Claw<T, R>) claw;
    }

    public List<Claw<?, ?>> findByCapability(String capability) {
        List<String> ids = capabilityIndex.getOrDefault(capability, Collections.emptyList());
        return ids.stream().map(clawMap::get).filter(Objects::nonNull).collect(Collectors.toList());
    }

    public List<Claw<?, ?>> findByType(Claw.ClawType type) {
        return clawMap.values().stream().filter(c -> c.getClawType() == type).collect(Collectors.toList());
    }

    public List<Claw<?, ?>> getAllClaws() {
        return new ArrayList<>(clawMap.values());
    }

    public List<Claw<?, ?>> getHealthyClaws() {
        return clawMap.values().stream().filter(Claw::isHealthy).collect(Collectors.toList());
    }

    public boolean hasClaw(String clawId) {
        return clawMap.containsKey(clawId);
    }

    public Map<String, Object> getClawInfo(String clawId) {
        Claw<?, ?> claw = clawMap.get(clawId);
        if (claw == null) return null;
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("id", claw.getClawId());
        info.put("name", claw.getClawName());
        info.put("description", claw.getClawDescription());
        info.put("type", claw.getClawType().name());
        info.put("capability", claw.getCapability());
        info.put("healthy", claw.isHealthy());
        info.put("parameters", claw.getParameterSchema());
        return info;
    }

    public Map<String, Object> getRegistryStatus() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("totalClaws", clawMap.size());
        status.put("healthyClaws", getHealthyClaws().size());
        status.put("builtInClaws", findByType(Claw.ClawType.BUILT_IN).size());
        status.put("externalClaws", findByType(Claw.ClawType.EXTERNAL).size());
        status.put("customClaws", findByType(Claw.ClawType.CUSTOM).size());
        status.put("clawList", clawMap.keySet());
        return status;
    }
}
