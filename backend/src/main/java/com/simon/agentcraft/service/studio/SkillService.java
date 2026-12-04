package com.simon.agentcraft.service.studio;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.entity.dto.studio.SkillRunRequest;
import com.simon.agentcraft.entity.dto.studio.StudioRunResult;
import com.simon.agentcraft.entity.studio.AgentSkillBinding;
import com.simon.agentcraft.entity.studio.Skill;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.mapper.AgentSkillBindingMapper;
import com.simon.agentcraft.mapper.SkillMapper;
import com.simon.agentcraft.service.rag.RetrievedChunk;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Skills 市场：内置 Skill 对所有用户可见且只读，用户可 Fork 后修改；自建 Skill 仅创建者可见。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SkillService {

    public static final String INPUT_PLACEHOLDER = "{{input}}";
    private static final int CONTEXT_TOP_K = 5;
    private static final Set<String> CATEGORIES = Set.of("reading", "review", "coding", "writing", "custom");

    private static final String SYSTEM_PROMPT = """
            你是 Forgent 的 Skill 执行器。严格按照技能说明完成任务，输出使用 Markdown。
            如果提供了参考资料，引用时在句末用 [编号] 标注来源；资料不足以支撑结论时直接说明，不要编造。""";

    private final SkillMapper skillMapper;
    private final AgentSkillBindingMapper bindingMapper;
    private final StudioAiSupport ai;

    /**
     * @param scope all（内置 + 我的）/ builtin / mine
     */
    public PageVO<Skill> page(Long userId, String scope, String category, String keyword, int page, int size) {
        String s = StringUtils.defaultIfBlank(scope, "all");
        LambdaQueryWrapper<Skill> q = new LambdaQueryWrapper<Skill>()
                .eq(StringUtils.isNotBlank(category), Skill::getCategory, category)
                .and(StringUtils.isNotBlank(keyword), w -> w.like(Skill::getName, keyword)
                        .or().like(Skill::getDescription, keyword));
        switch (s) {
            case "builtin" -> q.eq(Skill::getBuiltin, 1).eq(Skill::getStatus, "ACTIVE");
            case "mine" -> q.eq(Skill::getUserId, userId).eq(Skill::getBuiltin, 0);
            default -> q.and(w -> w.and(b -> b.eq(Skill::getBuiltin, 1).eq(Skill::getStatus, "ACTIVE"))
                    .or(m -> m.eq(Skill::getUserId, userId).eq(Skill::getBuiltin, 0)));
        }
        q.orderByDesc(Skill::getBuiltin).orderByDesc(Skill::getUpdateTime);
        Page<Skill> p = new Page<>(page, Math.min(Math.max(size, 1), 100));
        skillMapper.selectPage(p, q);
        return PageVO.of(p);
    }

    public Skill getVisible(Long id, Long userId) {
        Skill skill = StudioAccess.requireFound(skillMapper.selectById(id));
        if (isBuiltin(skill) && "ACTIVE".equals(skill.getStatus())) {
            return skill;
        }
        return StudioAccess.requireOwned(skill, skill.getUserId(), userId);
    }

    @Transactional
    public Skill create(Skill input, Long userId) {
        Skill skill = new Skill();
        applyEditable(skill, input);
        validate(skill);
        skill.setSkillKey("skill-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        skill.setBuiltin(0);
        skill.setUserId(userId);
        if (skill.getStatus() == null) {
            skill.setStatus("ACTIVE");
        }
        skillMapper.insert(skill);
        log.info("[SkillService] 创建 Skill: id={}, user={}", skill.getId(), userId);
        return skill;
    }

    @Transactional
    public Skill update(Long id, Skill input, Long userId) {
        Skill skill = requireEditable(id, userId);
        applyEditable(skill, input);
        validate(skill);
        skillMapper.updateById(skill);
        return skill;
    }

    @Transactional
    public void delete(Long id, Long userId) {
        requireEditable(id, userId);
        skillMapper.deleteById(id);
        bindingMapper.delete(new LambdaQueryWrapper<AgentSkillBinding>().eq(AgentSkillBinding::getSkillId, id));
        log.info("[SkillService] 删除 Skill: id={}, user={}", id, userId);
    }

    /** 复制一个可见的 Skill 到自己名下，便于在内置 Skill 基础上定制。 */
    @Transactional
    public Skill fork(Long id, Long userId) {
        Skill source = getVisible(id, userId);
        Skill copy = new Skill();
        applyEditable(copy, source);
        copy.setName(StringUtils.abbreviate(source.getName() + "（副本）", 100));
        copy.setStatus("ACTIVE");
        return create(copy, userId);
    }

    public StudioRunResult run(Long id, SkillRunRequest request, Long userId) {
        Skill skill = getVisible(id, userId);
        if (!"ACTIVE".equals(skill.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "该 Skill 已停用");
        }
        long start = System.currentTimeMillis();

        Set<Long> kbIds = new LinkedHashSet<>(StudioAiSupport.parseIds(skill.getReferenceDocs()));
        if (request.getKbIds() != null) {
            request.getKbIds().stream().filter(Objects::nonNull).forEach(kbIds::add);
        }
        List<RetrievedChunk> chunks = kbIds.isEmpty()
                ? List.of()
                : ai.retrieve(request.getInput(), new ArrayList<>(kbIds), CONTEXT_TOP_K);

        String output = ai.complete(SYSTEM_PROMPT, buildUserPrompt(skill, request.getInput(), chunks));

        StudioRunResult result = new StudioRunResult();
        result.setOutput(output);
        result.setSources(StudioAiSupport.toSources(chunks));
        result.setSkills(List.of(skill.getName()));
        result.setLatencyMs(System.currentTimeMillis() - start);
        log.info("[SkillService] 运行 Skill: id={}, user={}, chunks={}, {}ms",
                id, userId, chunks.size(), result.getLatencyMs());
        return result;
    }

    static String buildUserPrompt(Skill skill, String input, List<RetrievedChunk> chunks) {
        StringBuilder sb = new StringBuilder();
        sb.append("## 技能说明\n").append(renderTemplate(skill.getPromptTemplate(), input)).append("\n");
        if (StringUtils.isNotBlank(skill.getExampleInput()) && StringUtils.isNotBlank(skill.getExampleOutput())) {
            sb.append("\n## 示例\n输入：\n").append(skill.getExampleInput().trim())
                    .append("\n\n输出：\n").append(skill.getExampleOutput().trim()).append("\n");
        }
        String context = StudioAiSupport.formatContext(chunks);
        if (!context.isEmpty()) {
            sb.append("\n## 参考资料\n").append(context).append("\n");
        }
        return sb.toString();
    }

    /** 模板含 {{input}} 时原位替换，否则把输入追加在模板之后。 */
    public static String renderTemplate(String template, String input) {
        String t = StringUtils.defaultString(template).trim();
        String in = StringUtils.defaultString(input).trim();
        if (t.contains(INPUT_PLACEHOLDER)) {
            return t.replace(INPUT_PLACEHOLDER, in);
        }
        return t.isEmpty() ? in : t + "\n\n输入：\n" + in;
    }

    private Skill requireEditable(Long id, Long userId) {
        Skill skill = StudioAccess.requireFound(skillMapper.selectById(id));
        if (isBuiltin(skill)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "内置 Skill 只读，请先 Fork 再修改");
        }
        return StudioAccess.requireOwned(skill, skill.getUserId(), userId);
    }

    private static boolean isBuiltin(Skill skill) {
        return skill.getBuiltin() != null && skill.getBuiltin() == 1;
    }

    private static void applyEditable(Skill target, Skill src) {
        target.setName(StringUtils.trimToNull(src.getName()));
        target.setDescription(StringUtils.abbreviate(StringUtils.trimToNull(src.getDescription()), 500));
        target.setCategory(src.getCategory() != null && CATEGORIES.contains(src.getCategory())
                ? src.getCategory() : "custom");
        target.setPromptTemplate(src.getPromptTemplate());
        target.setExampleInput(src.getExampleInput());
        target.setExampleOutput(src.getExampleOutput());
        target.setReferenceDocs(StudioAiSupport.toJsonIds(StudioAiSupport.parseIds(src.getReferenceDocs())));
        if ("ACTIVE".equals(src.getStatus()) || "DISABLED".equals(src.getStatus())) {
            target.setStatus(src.getStatus());
        }
    }

    private static void validate(Skill skill) {
        if (StringUtils.isBlank(skill.getName()) || skill.getName().length() > 100) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "Skill 名称不能为空且不超过 100 字");
        }
        if (StringUtils.isBlank(skill.getPromptTemplate())) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "提示词模板不能为空");
        }
        if (skill.getPromptTemplate().length() > 20000) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "提示词模板不能超过 20000 字");
        }
    }
}
