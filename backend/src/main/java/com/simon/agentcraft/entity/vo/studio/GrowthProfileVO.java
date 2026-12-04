package com.simon.agentcraft.entity.vo.studio;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 个人成长画像：完全由用户自己的问答、任务、反馈与笔记统计得出
 */
@Data
public class GrowthProfileVO {

    private int days;
    private LocalDateTime generatedAt;
    private Totals totals = new Totals();
    private List<DayActivity> activity = new ArrayList<>();
    private int activeDays;
    private int currentStreak;
    private int longestStreak;
    /** 0-23 点提问次数 */
    private int[] hourDistribution = new int[24];
    private List<WeightedItem> topics = new ArrayList<>();
    private List<WeightedItem> formats = new ArrayList<>();
    private List<KbUsage> knowledgeBases = new ArrayList<>();
    private Quality quality = new Quality();
    private List<Gap> gaps = new ArrayList<>();

    @Data
    public static class Totals {
        private int questions;
        private int conversations;
        private int crafts;
        private int craftsCompleted;
        private int notes;
        private int outputs;
        private int agents;
        private int skills;
    }

    @Data
    public static class DayActivity {
        private LocalDate date;
        private int questions;
        private int crafts;

        public DayActivity(LocalDate date) {
            this.date = date;
        }

        public int total() {
            return questions + crafts;
        }
    }

    @Data
    public static class WeightedItem {
        private String name;
        private int count;

        public WeightedItem(String name, int count) {
            this.name = name;
            this.count = count;
        }
    }

    @Data
    public static class KbUsage {
        private Long kbId;
        private String name;
        private int count;
    }

    @Data
    public static class Quality {
        private int likes;
        private int dislikes;
        private int fallbacks;
        private int answers;
        /** likes / (likes + dislikes)，无反馈时为 null */
        private Double satisfaction;
        private Double avgCraftRating;
    }

    @Data
    public static class Gap {
        private String question;
        /** fallback：知识库未覆盖；disliked：用户点踩 */
        private String reason;
        private LocalDateTime time;
    }
}
