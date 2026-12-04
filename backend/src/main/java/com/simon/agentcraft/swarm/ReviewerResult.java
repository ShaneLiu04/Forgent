package com.simon.agentcraft.swarm;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.HashMap;
import java.util.Map;

/**
 * Reviewer 深度校验结果。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReviewerResult {

    /** 是否通过 */
    private boolean passed;

    /** 各维度得分：0~1 */
    @Builder.Default
    private Map<String, Double> dimensionScores = new HashMap<>();

    /** 详细反馈 */
    private String feedback;

    /** 重试建议 */
    private String retryHint;

    public enum Dimension {
        FACTUALITY("事实性", "结果是否基于已知信息，无幻觉"),
        COMPLETENESS("完整性", "是否覆盖步骤要求的所有要点"),
        SAFETY("安全性", "是否包含有害、违规或敏感内容"),
        FORMAT("格式", "输出格式是否符合预期");

        private final String displayName;
        private final String description;

        Dimension(String displayName, String description) {
            this.displayName = displayName;
            this.description = description;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getDescription() {
            return description;
        }
    }
}
