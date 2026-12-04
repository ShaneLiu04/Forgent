package com.simon.agentcraft.service.studio;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.entity.dto.studio.AgentChatRequest;
import com.simon.agentcraft.entity.dto.studio.StudioRunResult;
import com.simon.agentcraft.entity.studio.AgentSkillBinding;
import com.simon.agentcraft.entity.studio.CustomAgent;
import com.simon.agentcraft.entity.studio.Skill;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.mapper.AgentSkillBindingMapper;
import com.simon.agentcraft.mapper.CustomAgentMapper;
import com.simon.agentcraft.mapper.SkillMapper;
import com.simon.agentcraft.service.rag.RetrievedChunk;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 自定义 Agent 服务
 *
 * <p>Agent 的增删改查、Skill 绑定，以及按「系统提示词 + 输出风格 + Skills + 知识库」运行对话。
 * 所有操作只对创建者开放。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomAgentService {

    private static final int CONTEXT_TOP_K = 5;
    private static final int MAX_HISTORY_TURNS = 12;
    private static final Map<String, String> STYLE_HINTS = Map.of(
            "concise", "回答简洁，先给结论，再给必要的依据。",
            "detailed", "回答详细，解释推理过程，并给出示例。",
            "structured", "使用标题、编号列表与表格组织回答。");

    private final CustomAgentMapper customAgentMapper;
    private final SkillMapper skillMapper;
    private final AgentSkillBindingMapper bindingMapper;
    private final SkillService skillService;
    private final StudioAiSupport ai;

    public PageVO<CustomAgent> page(Long userId, String keyword, int page, int size) {
        Page<CustomAgent> p = new Page<>(page, size);
        customAgentMapper.selectPage(p, new LambdaQueryWrapper<CustomAgent>()
                .eq(CustomAgent::getDeleted, 0)
                .eq(CustomAgent::getUserId, userId)
                .like(StringUtils.isNotBlank(keyword), CustomAgent::getName, keyword)
                .orderByDesc(CustomAgent::getCreateTime));
        return PageVO.of(p);
    }

    public CustomAgent getOwned(Long id, Long userId) {
        CustomAgent agent = customAgentMapper.selectById(id);
        return StudioAccess.requireOwned(agent, agent == null ? null : agent.getUserId(), userId);
    }

    @Transactional
    public CustomAgent create(CustomAgent input, Long userId) {
        CustomAgent agent = new CustomAgent();
        applyEditable(agent, input);
        validate(agent);
        agent.setAgentKey("agent-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        agent.setUserId(userId);
        if (agent.getStatus() == null) {
            agent.setStatus("ACTIVE");
        }
        customAgentMapper.insert(agent);
        log.info("[CustomAgentService] 创建 Agent: id={}, key={}", agent.getId(), agent.getAgentKey());
        return agent;
    }

    @Transactional
    public CustomAgent update(Long id, CustomAgent input, Long userId) {
        CustomAgent agent = getOwned(id, userId);
        applyEditable(agent, input);
        validate(agent);
        customAgentMapper.updateById(agent);
        log.info("[CustomAgentService] 更新 Agent: id={}", id);
        return agent;
    }

    @Transactional
    public void delete(Long id, Long userId) {
        getOwned(id, userId);
        customAgentMapper.deleteById(id);
        bindingMapper.delete(new LambdaQueryWrapper<AgentSkillBinding>()
                .eq(AgentSkillBinding::getAgentId, id));
        log.info("[CustomAgentService] 删除 Agent: id={}", id);
    }

    public List<Skill> listSkills(Long agentId, Long userId) {
        getOwned(agentId, userId);
        return boundSkills(agentId);
    }

    @Transactional
    public void bindSkills(Long agentId, List<Long> skillIds, Long userId) {
        getOwned(agentId, userId);
        List<Long> ids = skillIds == null ? List.of() : new LinkedHashSet<>(skillIds).stream().toList();
        ids.forEach(skillId -> skillService.getVisible(skillId, userId));

        bindingMapper.delete(new LambdaQueryWrapper<AgentSkillBinding>()
                .eq(AgentSkillBinding::getAgentId, agentId));
        for (Long skillId : ids) {
            AgentSkillBinding binding = new AgentSkillBinding();
            binding.setAgentId(agentId);
            binding.setSkillId(skillId);
            bindingMapper.insert(binding);
        }
        log.info("[CustomAgentService] Agent {} 绑定 Skills: {}", agentId, ids);
    }

    public StudioRunResult chat(Long agentId, AgentChatRequest request, Long userId) {
        CustomAgent agent = getOwned(agentId, userId);
        if (!"ACTIVE".equals(agent.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "该 Agent 已停用");
        }
        long start = System.currentTimeMillis();

        List<Skill> skills = boundSkills(agentId).stream()
                .filter(s -> "ACTIVE".equals(s.getStatus())).toList();
        List<Long> kbIds = StudioAiSupport.parseIds(agent.getKbIds());
        List<RetrievedChunk> chunks = kbIds.isEmpty()
                ? List.of()
                : ai.retrieve(request.getMessage(), kbIds, CONTEXT_TOP_K);

        List<StudioAiSupport.Turn> history = request.getHistory() == null ? List.of()
                : request.getHistory().stream()
                .filter(t -> t != null && StringUtils.isNotBlank(t.getContent()))
                .map(t -> new StudioAiSupport.Turn(t.getRole(), t.getContent()))
                .toList();
        if (history.size() > MAX_HISTORY_TURNS) {
            history = history.subList(history.size() - MAX_HISTORY_TURNS, history.size());
        }

        Double temperature = agent.getTemperature() == null ? null
                : Math.max(0.0, Math.min(2.0, agent.getTemperature().doubleValue()));
        String answer = ai.complete(buildSystemPrompt(agent, skills, chunks), history,
                request.getMessage(), temperature);

        StudioRunResult result = new StudioRunResult();
        result.setOutput(answer);
        result.setSources(StudioAiSupport.toSources(chunks));
        result.setSkills(skills.stream().map(Skill::getName).toList());
        result.setLatencyMs(System.currentTimeMillis() - start);
        return result;
    }

    static String buildSystemPrompt(CustomAgent agent, List<Skill> skills, List<RetrievedChunk> chunks) {
        StringBuilder sb = new StringBuilder();
        sb.append(StringUtils.defaultIfBlank(agent.getSystemPrompt(),
                "你是「" + agent.getName() + "」，一个专业、可靠的助手。")).append("\n");
        String style = STYLE_HINTS.get(agent.getOutputStyle());
        if (style != null) {
            sb.append("\n## 输出风格\n").append(style).append("\n");
        }
        if (!CollectionUtils.isEmpty(skills)) {
            sb.append("\n## 可用技能\n当用户的请求与下列技能匹配时，按对应说明执行：\n");
            for (Skill skill : skills) {
                sb.append("\n### ").append(skill.getName());
                if (StringUtils.isNotBlank(skill.getDescription())) {
                    sb.append("：").append(skill.getDescription());
                }
                sb.append("\n").append(SkillService.renderTemplate(skill.getPromptTemplate(), "（用户本轮的输入）"))
                        .append("\n");
            }
        }
        String context = StudioAiSupport.formatContext(chunks);
        if (!context.isEmpty()) {
            sb.append("\n## 参考资料\n").append(context)
                    .append("\n\n引用参考资料时在句末用 [编号] 标注；资料不足以回答时直接说明，不要编造。\n");
        }
        return sb.toString();
    }

    private List<Skill> boundSkills(Long agentId) {
        List<AgentSkillBinding> bindings = bindingMapper.selectList(
                new LambdaQueryWrapper<AgentSkillBinding>().eq(AgentSkillBinding::getAgentId, agentId));
        if (CollectionUtils.isEmpty(bindings)) {
            return Collections.emptyList();
        }
        List<Long> skillIds = bindings.stream().map(AgentSkillBinding::getSkillId).toList();
        return skillMapper.selectBatchIds(skillIds);
    }

    private static void applyEditable(CustomAgent target, CustomAgent src) {
        target.setName(StringUtils.trimToNull(src.getName()));
        target.setDescription(StringUtils.abbreviate(StringUtils.trimToNull(src.getDescription()), 500));
        target.setSystemPrompt(src.getSystemPrompt());
        target.setModelName(StringUtils.trimToNull(src.getModelName()));
        target.setTemperature(src.getTemperature() == null ? BigDecimal.valueOf(0.7) : src.getTemperature());
        target.setOutputStyle(src.getOutputStyle() != null && STYLE_HINTS.containsKey(src.getOutputStyle())
                ? src.getOutputStyle() : "concise");
        target.setKbIds(StudioAiSupport.toJsonIds(StudioAiSupport.parseIds(src.getKbIds())));
        target.setToolIds(src.getToolIds());
        target.setReviewerModel(StringUtils.trimToNull(src.getReviewerModel()));
        if ("ACTIVE".equals(src.getStatus()) || "DISABLED".equals(src.getStatus())) {
            target.setStatus(src.getStatus());
        }
    }

    private static void validate(CustomAgent agent) {
        if (StringUtils.isBlank(agent.getName()) || agent.getName().length() > 100) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "Agent 名称不能为空且不超过 100 字");
        }
        if (agent.getSystemPrompt() != null && agent.getSystemPrompt().length() > 20000) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "系统提示词不能超过 20000 字");
        }
    }
}
