package com.simon.agentcraft.memory;

import com.simon.agentcraft.entity.ProceduralMemory;
import com.simon.agentcraft.mapper.ProceduralMemoryMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 程序记忆加载器。
 *
 * <p>启动时从数据库加载策略模板到全局 Redis，供 {@link MemoryRecallService} 跨 Craft 召回使用。</p>
 */
@Slf4j
@Component
@Profile("!test")
@RequiredArgsConstructor
public class ProceduralMemoryLoader {

    private final ProceduralMemoryMapper proceduralMemoryMapper;
    private final SharedMemoryBus sharedMemoryBus;

    @PostConstruct
    public void load() {
        try {
            List<ProceduralMemory> memories = proceduralMemoryMapper.selectList(null);
            if (memories == null || memories.isEmpty()) {
                log.info("[ProceduralMemoryLoader] 数据库中暂无程序记忆模板");
                return;
            }
            for (ProceduralMemory memory : memories) {
                String key = buildKey(memory);
                sharedMemoryBus.writeGlobalProceduralMemory(key, memory.getTemplate());
                log.debug("[ProceduralMemoryLoader] 加载程序记忆: key={}", key);
            }
            log.info("[ProceduralMemoryLoader] 已加载 {} 条程序记忆模板", memories.size());
        } catch (Exception e) {
            log.warn("[ProceduralMemoryLoader] 加载程序记忆失败（不影响启动）: {}", e.getMessage());
        }
    }

    private String buildKey(ProceduralMemory memory) {
        String taskType = memory.getTaskType() == null ? "GENERIC" : memory.getTaskType();
        String strategyId = memory.getStrategyId() == null ? "default" : memory.getStrategyId();
        return "procedural_" + taskType + "_" + strategyId;
    }
}
