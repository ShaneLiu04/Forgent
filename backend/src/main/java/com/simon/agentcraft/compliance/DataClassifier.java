package com.simon.agentcraft.compliance;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 数据分类器
 * <p>基于正则、关键词、规则引擎对知识库文档内容进行自动分类分级。</p>
 * <p>分类级别：</p>
 * <ul>
 *   <li>PUBLIC - 公开（公开文档、FAQ）</li>
 *   <li>INTERNAL - 内部（内部流程、员工手册）</li>
 *   <li>CONFIDENTIAL - 机密（财务数据、客户信息）</li>
 *   <li>TOP_SECRET - 绝密（源代码、核心算法）</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataClassifier {

    @Value("${compliance.classification.enabled:false}")
    private boolean enabled;

    // 绝密级别：源代码、核心算法、密钥
    private static final Pattern TOP_SECRET_PATTERN = Pattern.compile(
            "(源代码|核心算法|密钥|private key|secret key|token|密码|password|api[_-]?key|access[_-]?token|"
                    + "jwt[_-]?secret|数据库密码|root密码|管理员密码|生产环境配置|prod config|production credential)",
            Pattern.CASE_INSENSITIVE);

    // 机密级别：财务数据、客户信息、个人隐私
    private static final Pattern CONFIDENTIAL_PATTERN = Pattern.compile(
            "(财务报表|财务数据|营收|利润|成本|客户信息|客户名单|联系方式|身份证号|手机号|银行卡|"
                    + "个人隐私|PII|个人信息|薪资|工资|薪酬|合同金额|报价|招投标|商业机密|NDA|保密协议)",
            Pattern.CASE_INSENSITIVE);

    // 内部级别：内部流程、员工手册
    private static final Pattern INTERNAL_PATTERN = Pattern.compile(
            "(内部流程|员工手册|内部规范|内部制度|会议纪要|组织架构|部门职责|KPI|绩效考核|"
                    + "内部通知|内部公告|工作指引|操作手册|仅内部使用|internal only|internal use)",
            Pattern.CASE_INSENSITIVE);

    // 关键词权重规则（关键词 -> 分类级别）
    private static final List<KeywordRule> KEYWORD_RULES = Arrays.asList(
            new KeywordRule("源代码", ClassificationLevel.TOP_SECRET),
            new KeywordRule("核心算法", ClassificationLevel.TOP_SECRET),
            new KeywordRule("private key", ClassificationLevel.TOP_SECRET),
            new KeywordRule("secret key", ClassificationLevel.TOP_SECRET),
            new KeywordRule("财务报表", ClassificationLevel.CONFIDENTIAL),
            new KeywordRule("客户信息", ClassificationLevel.CONFIDENTIAL),
            new KeywordRule("身份证号", ClassificationLevel.CONFIDENTIAL),
            new KeywordRule("薪资", ClassificationLevel.CONFIDENTIAL),
            new KeywordRule("内部流程", ClassificationLevel.INTERNAL),
            new KeywordRule("员工手册", ClassificationLevel.INTERNAL),
            new KeywordRule("内部规范", ClassificationLevel.INTERNAL)
    );

    /**
     * 对内容进行自动分类分级
     *
     * @param content 待分类的文本内容
     * @return 数据分类级别
     */
    public ClassificationLevel classify(String content) {
        if (!enabled) {
            return ClassificationLevel.PUBLIC;
        }
        if (content == null || content.isBlank()) {
            return ClassificationLevel.PUBLIC;
        }

        // 1. 正则快速匹配（优先级从高到低）
        if (TOP_SECRET_PATTERN.matcher(content).find()) {
            log.info("[DataClassifier] 内容匹配到绝密级别关键词");
            return ClassificationLevel.TOP_SECRET;
        }
        if (CONFIDENTIAL_PATTERN.matcher(content).find()) {
            log.info("[DataClassifier] 内容匹配到机密级别关键词");
            return ClassificationLevel.CONFIDENTIAL;
        }
        if (INTERNAL_PATTERN.matcher(content).find()) {
            log.info("[DataClassifier] 内容匹配到内部级别关键词");
            return ClassificationLevel.INTERNAL;
        }

        // 2. 关键词规则引擎评分（统计命中次数）
        int topSecretScore = 0;
        int confidentialScore = 0;
        int internalScore = 0;

        String lowerContent = content.toLowerCase();
        for (KeywordRule rule : KEYWORD_RULES) {
            if (lowerContent.contains(rule.keyword().toLowerCase())) {
                switch (rule.level()) {
                    case TOP_SECRET -> topSecretScore++;
                    case CONFIDENTIAL -> confidentialScore++;
                    case INTERNAL -> internalScore++;
                    default -> { /* no-op */ }
                }
            }
        }

        // 3. 按最高非零评分返回
        if (topSecretScore > 0) {
            log.info("[DataClassifier] 关键词评分判定为绝密: score={}", topSecretScore);
            return ClassificationLevel.TOP_SECRET;
        }
        if (confidentialScore > 0) {
            log.info("[DataClassifier] 关键词评分判定为机密: score={}", confidentialScore);
            return ClassificationLevel.CONFIDENTIAL;
        }
        if (internalScore > 0) {
            log.info("[DataClassifier] 关键词评分判定为内部: score={}", internalScore);
            return ClassificationLevel.INTERNAL;
        }

        return ClassificationLevel.PUBLIC;
    }

    /**
     * 扫描知识库文档并标记分类级别
     *
     * @param kbId    知识库文档 ID
     * @param content 文档内容
     * @return 分类级别
     */
    public ClassificationLevel classifyAndTagKbDocument(Long kbId, String content) {
        ClassificationLevel level = classify(content);
        log.info("[DataClassifier] 知识库文档分类完成: kbId={}, level={}", kbId, level);
        return level;
    }

    /**
     * 分类级别枚举
     */
    public enum ClassificationLevel {
        PUBLIC("公开", "PUBLIC"),
        INTERNAL("内部", "INTERNAL"),
        CONFIDENTIAL("机密", "CONFIDENTIAL"),
        TOP_SECRET("绝密", "TOP_SECRET");

        private final String label;
        private final String code;

        ClassificationLevel(String label, String code) {
            this.label = label;
            this.code = code;
        }

        public String getLabel() {
            return label;
        }

        public String getCode() {
            return code;
        }
    }

    /**
     * 关键词规则内部记录
     */
    private record KeywordRule(String keyword, ClassificationLevel level) {}
}
