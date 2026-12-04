package com.simon.agentcraft.techblog.tool.model;

import lombok.Data;

/**
 * Reviewer 完整结果
 */
@Data
public class ReviewResult {

    private ReviewScores scores;
    private String suggestions;
    private boolean passed;
    private double threshold;
}
