package com.simon.agentcraft.craft;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.simon.agentcraft.entity.Craft;
import com.simon.agentcraft.mapper.CraftMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 把 Craft 的生命周期写入 craft 表，供历史列表、状态查询与成长画像使用。
 *
 * <p>记录失败只打日志，不影响任务执行。外部调用方（非数值用户 ID）不落库。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CraftRecorder {

    private static final int MAX_OUTPUT = 60_000;

    private final CraftMapper craftMapper;

    public void start(String craftId, String userId, String goal, String mode, List<Long> kbIds) {
        Long uid = CraftEngine.parseUserId(userId);
        if (uid == null) {
            return;
        }
        try {
            Craft craft = new Craft();
            craft.setCraftId(craftId);
            craft.setUserId(uid);
            craft.setGoal(goal);
            craft.setExecutionMode(mode);
            craft.setTaskType("GENERIC");
            craft.setStatus("RUNNING");
            craft.setKbIds(kbIds == null || kbIds.isEmpty() ? null : JSON.toJSONString(kbIds));
            craft.setCreateTime(LocalDateTime.now());
            craftMapper.insert(craft);
        } catch (Exception e) {
            log.warn("[CraftRecorder] 记录 Craft 开始失败: craftId={}, reason={}", craftId, e.getMessage());
        }
    }

    public void status(String craftId, String status) {
        update(craftId, new LambdaUpdateWrapper<Craft>().set(Craft::getStatus, status));
    }

    public void finish(String craftId, String status, String output, String taskType,
                       List<String> trace, long elapsedMs) {
        String safeOutput = output != null && output.length() > MAX_OUTPUT ? output.substring(0, MAX_OUTPUT) : output;
        update(craftId, new LambdaUpdateWrapper<Craft>()
                .set(Craft::getStatus, status)
                .set(Craft::getOutput, safeOutput)
                .set(taskType != null, Craft::getTaskType, taskType)
                .set(Craft::getTrace, trace == null || trace.isEmpty() ? null : JSON.toJSONString(trace))
                .set(Craft::getElapsedMs, (int) Math.min(Integer.MAX_VALUE, Math.max(0, elapsedMs)))
                .set(Craft::getCompleteTime, LocalDateTime.now()));
    }

    private void update(String craftId, LambdaUpdateWrapper<Craft> wrapper) {
        try {
            craftMapper.update(null, wrapper.eq(Craft::getCraftId, craftId));
        } catch (Exception e) {
            log.warn("[CraftRecorder] 更新 Craft 记录失败: craftId={}, reason={}", craftId, e.getMessage());
        }
    }
}
