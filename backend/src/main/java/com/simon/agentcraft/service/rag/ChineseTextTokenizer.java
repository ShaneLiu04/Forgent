package com.simon.agentcraft.service.rag;

import lombok.extern.slf4j.Slf4j;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.cn.smart.SmartChineseAnalyzer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.StringReader;
import java.util.*;

/**
 * 中文分词器
 * 使用 Lucene SmartChineseAnalyzer 对中文、英文、数字混合文本做统一切词。
 */
@Slf4j
@Component
public class ChineseTextTokenizer {

    private final SmartChineseAnalyzer analyzer = new SmartChineseAnalyzer();

    /**
     * 切词并保留重复词（BM25 需要真实词频）。
     */
    public List<String> tokenize(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }

        List<String> orderedTokens = new ArrayList<>();
        try (TokenStream tokenStream = analyzer.tokenStream("content", new StringReader(text))) {
            CharTermAttribute attr = tokenStream.addAttribute(CharTermAttribute.class);
            tokenStream.reset();
            while (tokenStream.incrementToken()) {
                String token = normalize(attr.toString());
                if (isUsefulToken(token)) {
                    orderedTokens.add(token);
                }
            }
            tokenStream.end();
        } catch (IOException e) {
            log.warn("[ChineseTextTokenizer] 分词失败，回退到简单切分: {}", e.getMessage());
            return fallbackTokenize(text);
        }
        return orderedTokens;
    }

    /**
     * 去重后的检索词（保持首次出现顺序），用于构造查询。
     */
    public List<String> tokenizeDistinct(String text) {
        return new ArrayList<>(new LinkedHashSet<>(tokenize(text)));
    }

    private List<String> fallbackTokenize(String text) {
        List<String> orderedTokens = new ArrayList<>();
        for (String token : text.split("[\\s，。！？；：、,.;:!?()（）\\[\\]【】]+")) {
            token = normalize(token);
            if (isUsefulToken(token)) {
                orderedTokens.add(token);
            }
        }
        return orderedTokens;
    }

    private String normalize(String token) {
        return token == null ? "" : token.trim().toLowerCase(Locale.ROOT);
    }

    private boolean isUsefulToken(String token) {
        if (token.isBlank() || STOP_WORDS.contains(token)) {
            return false;
        }
        if (token.length() >= 2) {
            return !token.chars().allMatch(Character::isDigit); // 过滤纯数字
        }
        return false;
    }

    /** 中文停用词表 */
    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            "的", "是", "了", "在", "和", "我", "你", "他", "她", "它", "有", "个", "为", "之",
            "与", "及", "或", "但", "而", "对", "从", "到", "可以", "进行", "使用", "通过",
            "这个", "那个", "什么", "怎么", "如何", "一个", "一些", "没有", "已经", "因为",
            "所以", "如果", "这样", "那样", "需要", "能够", "以及", "对于", "关于", "由于",
            "因此", "是否", "不能", "不会", "不要", "但是", "然后", "或者", "并且", "虽然",
            "而且", "因而", "于是", "可见", "等等", "一下", "一样", "这种", "那种", "为了",
            "作为", "成为", "发生", "具有", "处于", "随着", "向着", "朝着", "在于", "位于",
            "来自", "基于", "根据", "按照", "依据", "依照", "经过", "鉴于", "我们", "你们",
            "他们", "它们", "咱们", "大家", "这里", "那里", "哪里", "谁", "哪", "为什么",
            "怎样", "请", "吧", "呢", "吗", "啊", "哦", "嗯"
    ));
}
