package com.simon.agentcraft.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.entity.studio.Skill;
import com.simon.agentcraft.mapper.SkillMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 启动时按 skill_key 补齐内置 Skills（已存在则跳过，不覆盖管理员的修改）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BuiltinSkillInitializer implements ApplicationRunner {

    private final SkillMapper skillMapper;

    record Def(String key, String name, String category, String description, String template,
               String exampleInput, String exampleOutput) {
    }

    static final List<Def> DEFAULTS = List.of(
            new Def("builtin-paper-reading", "论文精读", "reading",
                    "提炼论文的问题、方法、实验与局限，给出可复现要点",
                    """
                    请精读下面的论文内容，按以下结构输出：
                    1. 一句话总结
                    2. 研究问题与动机
                    3. 方法（关键设计与公式含义）
                    4. 实验设置与主要结论（保留关键数字）
                    5. 局限与可改进方向
                    6. 复现要点清单

                    论文内容：
                    {{input}}""", null, null),
            new Def("builtin-code-review", "代码审查", "coding",
                    "按严重程度列出缺陷、安全风险与可读性问题，并给出修改建议",
                    """
                    你是资深代码审查者。审查下面的代码，按「严重 / 建议 / 细节」三级列出问题。
                    每条包含：位置、问题、原因、修改建议（必要时给出代码）。重点关注正确性、安全、并发与边界条件。
                    最后给出总体评价与是否建议合入。

                    代码：
                    {{input}}""", null, null),
            new Def("builtin-meeting-minutes", "会议纪要", "writing",
                    "把会议记录整理成结论、待办（负责人 + 截止时间）与风险",
                    """
                    把下面的会议记录整理成纪要，输出：
                    - 会议主题与参会人（如可识别）
                    - 关键结论
                    - 待办事项表格：事项 | 负责人 | 截止时间（未提及写「待定」）
                    - 风险与未决问题

                    会议记录：
                    {{input}}""",
                    "周一同步：小王说接口下周三前联调完，老李担心压测资源不够，最后决定先申请两台机器。",
                    """
                    **关键结论**：先申请两台压测机器。

                    | 事项 | 负责人 | 截止时间 |
                    |---|---|---|
                    | 接口联调 | 小王 | 下周三 |
                    | 申请压测机器 | 老李 | 待定 |

                    **风险**：压测资源可能不足。"""),
            new Def("builtin-contract-risk", "合同风险审阅", "review",
                    "识别条款中的责任、违约、知识产权与数据合规风险",
                    """
                    审阅下面的合同条款，逐条识别风险，输出表格：条款 | 风险类型 | 风险说明 | 等级（高/中/低）| 修改建议。
                    风险类型包括：责任限制、违约与赔偿、知识产权、保密、数据合规、付款与验收、争议解决。
                    本结果仅供参考，不构成法律意见，请在结尾注明。

                    合同条款：
                    {{input}}""", null, null),
            new Def("builtin-quiz-maker", "培训测验生成", "reading",
                    "根据材料生成单选、判断与简答题，附答案与解析",
                    """
                    根据下面的培训材料生成测验：5 道单选题、3 道判断题、2 道简答题。
                    每道题给出正确答案与一句话解析，题目必须能在材料中找到依据。

                    培训材料：
                    {{input}}""", null, null),
            new Def("builtin-weekly-report", "周报润色", "writing",
                    "把零散的工作记录整理成结构清晰、可量化的周报",
                    """
                    把下面的工作记录整理成周报，结构为：本周完成（尽量量化）、进行中、下周计划、需要的支持。
                    语言简洁专业，不要虚构未提及的工作。

                    工作记录：
                    {{input}}""", null, null),
            new Def("builtin-sql-explain", "SQL 解释与优化", "coding",
                    "解释 SQL 的执行逻辑，指出性能隐患并给出索引与改写建议",
                    """
                    解释下面 SQL 的执行逻辑，然后：
                    1. 指出可能的性能问题（全表扫描、隐式转换、函数索引失效、深分页等）
                    2. 给出索引建议
                    3. 给出改写后的 SQL 并说明理由

                    SQL：
                    {{input}}""", null, null),
            new Def("builtin-faq-extract", "FAQ 提炼", "writing",
                    "从文档或客服记录中提炼常见问题与标准答案",
                    """
                    从下面的内容中提炼 FAQ，输出 5-10 组「问题 / 标准答案」，问题用用户的口吻，答案简洁准确，
                    只使用材料中的信息。

                    内容：
                    {{input}}""", null, null)
    );

    @Override
    public void run(ApplicationArguments args) {
        int created = 0;
        try {
            for (Def def : DEFAULTS) {
                Long exists = skillMapper.selectCount(new LambdaQueryWrapper<Skill>().eq(Skill::getSkillKey, def.key()));
                if (exists != null && exists > 0) {
                    continue;
                }
                Skill skill = new Skill();
                skill.setSkillKey(def.key());
                skill.setName(def.name());
                skill.setCategory(def.category());
                skill.setDescription(def.description());
                skill.setPromptTemplate(def.template());
                skill.setExampleInput(def.exampleInput());
                skill.setExampleOutput(def.exampleOutput());
                skill.setStatus("ACTIVE");
                skill.setBuiltin(1);
                skillMapper.insert(skill);
                created++;
            }
            if (created > 0) {
                log.info("[BuiltinSkillInitializer] 已补齐内置 Skills: {} 个", created);
            }
        } catch (Exception e) {
            log.warn("[BuiltinSkillInitializer] 内置 Skills 初始化失败（skill 表可能未创建）: {}", e.getMessage());
        }
    }
}
