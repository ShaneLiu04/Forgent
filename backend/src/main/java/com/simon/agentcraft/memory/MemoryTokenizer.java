package com.simon.agentcraft.memory;

import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * 记忆文本分词工具。
 *
 * <p>将查询/内容拆分为可匹配的最小语义单元：中文按单字拆分，英文/数字按连续序列拆分，
 * 标点与空白作为分隔符。统一语义记忆、情景记忆与长期记忆召回的 token 空间。</p>
 */
public final class MemoryTokenizer {

    private MemoryTokenizer() {
    }

    /**
     * 对文本进行分词。
     *
     * @param text 原始文本
     * @return 不重复的 token 集合
     */
    public static Set<String> tokenize(String text) {
        if (!StringUtils.hasText(text)) {
            return Collections.emptySet();
        }
        Set<String> tokens = new HashSet<>();
        StringBuilder buf = new StringBuilder();
        for (char c : text.toLowerCase().toCharArray()) {
            boolean isChinese = c >= '\u4e00' && c <= '\u9fa5';
            boolean isAlnum = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_';
            if (isChinese) {
                if (buf.length() > 0) {
                    tokens.add(buf.toString());
                    buf.setLength(0);
                }
                tokens.add(String.valueOf(c));
            } else if (isAlnum) {
                buf.append(c);
            } else {
                if (buf.length() > 0) {
                    tokens.add(buf.toString());
                    buf.setLength(0);
                }
            }
        }
        if (buf.length() > 0) {
            tokens.add(buf.toString());
        }
        return tokens;
    }
}
