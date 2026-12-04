package com.simon.agentcraft.swarm;

import com.simon.agentcraft.entity.CraftTask;
import lombok.extern.slf4j.Slf4j;

import java.util.*;

/**
 * DAG 调度器。
 *
 * <p>使用 Kahn 算法对步骤进行拓扑排序，并分层输出。
 * 同一层的步骤之间无依赖，可并行执行。</p>
 */
@Slf4j
public final class DagScheduler {

    private DagScheduler() {
    }

    /**
     * 将步骤列表按 DAG 依赖关系划分为多个并行层。
     *
     * @param steps 原始步骤列表
     * @return 分层结果，每个内层列表代表一个可并行执行的步骤层
     * @throws IllegalStateException 如果存在循环依赖或无法解析的依赖
     */
    public static List<List<CraftTask.Step>> scheduleLayers(List<CraftTask.Step> steps) {
        if (steps == null || steps.isEmpty()) {
            return Collections.emptyList();
        }

        Map<String, CraftTask.Step> stepMap = new HashMap<>();
        for (CraftTask.Step step : steps) {
            stepMap.put(step.getId(), step);
        }

        // 计算每个步骤的入度
        Map<String, Integer> inDegree = new HashMap<>();
        Map<String, Set<String>> dependents = new HashMap<>();
        for (CraftTask.Step step : steps) {
            inDegree.put(step.getId(), 0);
            dependents.put(step.getId(), new HashSet<>());
        }
        for (CraftTask.Step step : steps) {
            List<String> dependencies = step.getDependencies() != null ? step.getDependencies() : Collections.emptyList();
            for (String depId : dependencies) {
                if (!stepMap.containsKey(depId)) {
                    throw new IllegalStateException(
                            String.format("步骤 %s 依赖不存在的步骤 %s", step.getId(), depId));
                }
                inDegree.merge(step.getId(), 1, Integer::sum);
                dependents.get(depId).add(step.getId());
            }
        }

        // Kahn 算法分层
        List<List<CraftTask.Step>> layers = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        while (visited.size() < steps.size()) {
            List<CraftTask.Step> ready = new ArrayList<>();
            for (CraftTask.Step step : steps) {
                String id = step.getId();
                if (!visited.contains(id) && inDegree.getOrDefault(id, 0) == 0) {
                    ready.add(step);
                }
            }
            if (ready.isEmpty()) {
                List<String> remaining = steps.stream()
                        .map(CraftTask.Step::getId)
                        .filter(id -> !visited.contains(id))
                        .toList();
                throw new IllegalStateException("步骤存在循环依赖或无法解析的依赖: " + remaining);
            }

            layers.add(new ArrayList<>(ready));
            for (CraftTask.Step step : ready) {
                String id = step.getId();
                visited.add(id);
                for (String dependent : dependents.getOrDefault(id, Collections.emptySet())) {
                    inDegree.merge(dependent, -1, Integer::sum);
                }
            }
        }

        log.info("[DagScheduler] DAG 分层完成: {} 层", layers.size());
        return layers;
    }

    /**
     * 检查步骤列表是否存在循环依赖。
     */
    public static boolean hasCycle(List<CraftTask.Step> steps) {
        try {
            scheduleLayers(steps);
            return false;
        } catch (IllegalStateException e) {
            return true;
        }
    }
}
