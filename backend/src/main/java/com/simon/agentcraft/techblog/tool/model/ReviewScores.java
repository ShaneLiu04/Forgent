package com.simon.agentcraft.techblog.tool.model;

import lombok.Data;

/**
 * Reviewer 四维度评分
 */
@Data
public class ReviewScores {

    private double factuality;
    private double completeness;
    private double safety;
    private double format;

    public double average() {
        return (factuality + completeness + safety + format) / 4.0;
    }

    public boolean allAbove(double threshold) {
        return factuality >= threshold && completeness >= threshold
                && safety >= threshold && format >= threshold;
    }
}
