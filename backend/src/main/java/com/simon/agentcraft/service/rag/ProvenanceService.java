package com.simon.agentcraft.service.rag;

import com.simon.agentcraft.service.rag.RetrievedChunk;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 答案溯源服务：将生成的答案句子与检索到的知识片段建立对应关系。
 * <p>
 * 实现策略：
 * 1. 将答案按中文/英文句号、问号、感叹号拆分为句子；
 * 2. 对每个句子，查找是否有检索片段的文本被包含于其中（或高度重合）；
 * 3. 返回句子级引用列表，包含片段 id、来源、相似度与对应原文。
 * </p>
 */
@Slf4j
@Service
public class ProvenanceService {

    private static final Pattern SENTENCE_PATTERN = Pattern.compile("[^。！？.!?]+[。！？.!?]*");
    private static final int SNIPPET_MAX_LEN = 80;

    public List<Map<String, Object>> extractProvenance(String answer, List<RetrievedChunk> chunks) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (answer == null || answer.isBlank() || chunks == null || chunks.isEmpty()) {
            return result;
        }
        List<RetrievedChunk> ranked = chunks.stream()
                .sorted(Comparator.comparingDouble(RetrievedChunk::getScore).reversed())
                .distinct()
                .toList();

        Matcher matcher = SENTENCE_PATTERN.matcher(answer);
        int sentenceIndex = 0;
        while (matcher.find()) {
            String sentence = matcher.group().trim();
            if (sentence.isBlank()) {
                continue;
            }
            sentenceIndex++;
            List<Map<String, Object>> refs = findReferences(sentence, ranked);
            if (!refs.isEmpty()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("sentenceIndex", sentenceIndex);
                item.put("sentence", sentence);
                item.put("references", refs);
                result.add(item);
            }
        }
        return result;
    }

    private List<Map<String, Object>> findReferences(String sentence, List<RetrievedChunk> ranked) {
        List<Map<String, Object>> refs = new ArrayList<>();
        Set<String> usedIds = new HashSet<>();
        String normalizedSentence = normalize(sentence);
        for (RetrievedChunk chunk : ranked) {
            if (usedIds.size() >= 3) {
                break;
            }
            String id = chunk.getId();
            if (id == null || id.isBlank() || usedIds.contains(id)) {
                continue;
            }
            String text = chunk.getContent() == null ? "" : chunk.getContent();
            double similarity = computeOverlap(normalizedSentence, normalize(text));
            if (similarity >= 0.35) {
                Map<String, Object> ref = new LinkedHashMap<>();
                ref.put("chunkId", id);
                ref.put("source", chunk.getSource() == RetrievedChunk.Source.WEB ? "web" : "knowledge_base");
                ref.put("documentName", chunk.getSourceName());
                ref.put("score", Math.round(similarity * 100.0) / 100.0);
                ref.put("snippet", snippet(text));
                refs.add(ref);
                usedIds.add(id);
            }
        }
        return refs;
    }

    private double computeOverlap(String sentence, String text) {
        Set<String> sentenceTokens = tokenize(sentence);
        Set<String> textTokens = tokenize(text);
        if (sentenceTokens.isEmpty() || textTokens.isEmpty()) {
            return 0.0;
        }
        long common = sentenceTokens.stream().filter(textTokens::contains).count();
        double precision = (double) common / sentenceTokens.size();
        double recall = (double) common / textTokens.size();
        if (precision >= 0.6 || recall >= 0.5) {
            return Math.max(precision, recall);
        }
        return 2 * precision * recall / (precision + recall + 1e-6);
    }

    private Set<String> tokenize(String text) {
        Set<String> tokens = new HashSet<>();
        if (text == null || text.isBlank()) {
            return tokens;
        }
        // 2-4 字滑动窗口 + 单词
        int len = text.length();
        for (int i = 0; i < len; i++) {
            char c = text.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                int j = i;
                while (j < len && Character.isLetterOrDigit(text.charAt(j))) {
                    j++;
                }
                if (j - i >= 2) {
                    tokens.add(text.substring(i, j));
                }
                i = j - 1;
            } else if (!Character.isWhitespace(c)) {
                for (int w = 2; w <= 4 && i + w <= len; w++) {
                    tokens.add(text.substring(i, i + w));
                }
            }
        }
        return tokens;
    }

    private String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.replaceAll("\\s+", " ").trim().toLowerCase();
    }

    private String snippet(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String s = text.replaceAll("\\s+", " ").trim();
        return s.length() > SNIPPET_MAX_LEN ? s.substring(0, SNIPPET_MAX_LEN) + "..." : s;
    }
}
