package com.simon.agentcraft.service.knowledge;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 结构化文档解析器
 * <p>
 * 将原始文本解析为语义块（Block），识别标题、表格、代码块、FAQ、列表、普通段落等结构。
 * TextChunker 基于 Block 做差异化切片策略，提升表格、代码、FAQ 等结构的召回精度。
 * </p>
 */
@Slf4j
@Component
public class StructuredDocumentParser {

    /** Markdown / 文本中的标题行 */
    private static final Pattern HEADING_PATTERN = Pattern.compile("^(#{1,6}\\s+.*)$", Pattern.MULTILINE);

    /** Markdown 代码块围栏 */
    private static final Pattern FENCED_CODE_PATTERN = Pattern.compile("```[\\s\\S]*?```");

    /** 缩进代码块（4 空格或 Tab 开头） */
    private static final Pattern INDENTED_CODE_PATTERN = Pattern.compile("(?:^ {4,}|^\\t).*(?:\\r?\\n(?:^ {4,}|^\\t).*)*", Pattern.MULTILINE);

    /** Markdown 表格 */
    private static final Pattern TABLE_PATTERN = Pattern.compile("\\|?.+\\|.+\\n\\|?[-:\\s|]+\\|?\\n(?:\\|?.+\\|.+\\n?)+");

    /** FAQ 模式：Q: / A: 或 数字. 问 / 答 */
    private static final Pattern FAQ_QUESTION_PATTERN = Pattern.compile("^(?:Q[：:]\\s*|(?:\\d+[.．])\\s*问[：:]\\s*|问[：:]\\s*)(.+)$", Pattern.MULTILINE);
    private static final Pattern FAQ_ANSWER_PATTERN = Pattern.compile("^(?:A[：:]\\s*|(?:\\d+[.．])\\s*答[：:]\\s*|答[：:]\\s*)(.+)$", Pattern.MULTILINE);

    /** 列表项 */
    private static final Pattern LIST_ITEM_PATTERN = Pattern.compile("^(?:[-*+]|[\\d]+[.．])\\s+(.+)$", Pattern.MULTILINE);

    /**
     * 文档语义块
     */
    public record DocumentBlock(BlockType type, String content, String title, int startLine, int level) {
    }

    public enum BlockType {
        HEADING,      // 标题
        PARAGRAPH,    // 普通段落
        TABLE,        // 表格
        CODE,         // 代码块
        FAQ,          // 问答对
        LIST,         // 列表
        DEFINITION    // 定义/术语
    }

    /**
     * 解析文本为语义块列表
     *
     * @param text 原始文本
     * @return 语义块列表（按出现顺序）
     */
    public List<DocumentBlock> parse(String text) {
        List<DocumentBlock> blocks = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return blocks;
        }

        String normalized = normalizeText(text);
        String[] rawLines = normalized.split("\\n");

        List<LineInfo> lines = new ArrayList<>();
        for (int i = 0; i < rawLines.length; i++) {
            lines.add(new LineInfo(i, rawLines[i]));
        }

        int i = 0;
        String currentHeading = "";
        while (i < lines.size()) {
            LineInfo line = lines.get(i);
            String trimmed = line.text.trim();
            if (trimmed.isEmpty()) {
                i++;
                continue;
            }

            // 1. 标题行
            HeadingInfo heading = parseHeading(trimmed);
            if (heading != null) {
                currentHeading = heading.title;
                blocks.add(new DocumentBlock(BlockType.HEADING, trimmed, currentHeading, line.number, heading.level));
                i++;
                continue;
            }

            // 2. 围栏代码块
            if (trimmed.startsWith("```")) {
                int end = findFencedCodeEnd(lines, i);
                String content = joinLines(lines, i, end + 1);
                blocks.add(new DocumentBlock(BlockType.CODE, content, currentHeading, line.number, 0));
                i = end + 1;
                continue;
            }

            // 3. 缩进代码块
            if (isIndentedCode(line.text)) {
                int end = findIndentedCodeEnd(lines, i);
                String content = joinLines(lines, i, end + 1);
                blocks.add(new DocumentBlock(BlockType.CODE, content, currentHeading, line.number, 0));
                i = end + 1;
                continue;
            }

            // 4. 表格
            if (isTableLine(trimmed) && i + 1 < lines.size() && isTableSeparator(lines.get(i + 1).text.trim())) {
                int end = findTableEnd(lines, i);
                String content = joinLines(lines, i, end + 1);
                blocks.add(new DocumentBlock(BlockType.TABLE, content, currentHeading, line.number, 0));
                i = end + 1;
                continue;
            }

            // 5. FAQ 问答对
            FaqMatch faq = tryParseFaq(lines, i);
            if (faq != null) {
                blocks.add(new DocumentBlock(BlockType.FAQ, faq.content, faq.question, line.number, 0));
                currentHeading = faq.question;
                i = faq.endIndex + 1;
                continue;
            }

            // 6. 列表
            if (isListItem(trimmed)) {
                int end = findListEnd(lines, i);
                String content = joinLines(lines, i, end + 1);
                blocks.add(new DocumentBlock(BlockType.LIST, content, currentHeading, line.number, 0));
                i = end + 1;
                continue;
            }

            // 7. 定义 / 术语
            DefinitionMatch def = tryParseDefinition(lines, i);
            if (def != null) {
                blocks.add(new DocumentBlock(BlockType.DEFINITION, def.content, def.term, line.number, 0));
                i = def.endIndex + 1;
                continue;
            }

            // 8. 普通段落：合并连续非空行
            int end = findParagraphEnd(lines, i);
            String content = joinLines(lines, i, end + 1);
            blocks.add(new DocumentBlock(BlockType.PARAGRAPH, content, currentHeading, line.number, 0));
            i = end + 1;
        }

        log.info("[StructuredDocumentParser] 解析完成: 共 {} 个语义块", blocks.size());
        return blocks;
    }

    private String normalizeText(String text) {
        return text.replace("\r\n", "\n")
                .replace("\r", "\n")
                .replaceAll("\\n{3,}", "\n\n")
                .replaceAll("[ \t]+\\n", "\n")
                .trim();
    }

    private HeadingInfo parseHeading(String line) {
        Matcher m = HEADING_PATTERN.matcher(line);
        if (m.matches()) {
            String raw = m.group(1);
            int level = 0;
            while (level < raw.length() && raw.charAt(level) == '#') {
                level++;
            }
            String title = raw.substring(level).trim();
            return new HeadingInfo(level, title);
        }
        return null;
    }

    private boolean isIndentedCode(String line) {
        return line.startsWith("    ") || line.startsWith("\t");
    }

    private int findFencedCodeEnd(List<LineInfo> lines, int start) {
        String opener = lines.get(start).text.trim();
        String marker = "```";
        if (opener.length() > 3) {
            marker = opener.substring(0, 3);
        }
        for (int i = start + 1; i < lines.size(); i++) {
            if (lines.get(i).text.trim().startsWith(marker)) {
                return i;
            }
        }
        return lines.size() - 1;
    }

    private int findIndentedCodeEnd(List<LineInfo> lines, int start) {
        for (int i = start + 1; i < lines.size(); i++) {
            String t = lines.get(i).text;
            if (t.trim().isEmpty()) {
                continue;
            }
            if (!isIndentedCode(t)) {
                return i - 1;
            }
        }
        return lines.size() - 1;
    }

    private boolean isTableLine(String line) {
        return line.contains("|") && line.replace("|", "").trim().length() > 0;
    }

    private boolean isTableSeparator(String line) {
        if (!line.contains("|")) return false;
        String trimmed = line.trim();
        return trimmed.replace("|", "").replace("-", "").replace(":", "").replace(" ", "").isEmpty();
    }

    private int findTableEnd(List<LineInfo> lines, int start) {
        for (int i = start + 1; i < lines.size(); i++) {
            if (!isTableLine(lines.get(i).text.trim()) && !lines.get(i).text.trim().isEmpty()) {
                return i - 1;
            }
        }
        return lines.size() - 1;
    }

    private FaqMatch tryParseFaq(List<LineInfo> lines, int start) {
        LineInfo line = lines.get(start);
        Matcher qm = FAQ_QUESTION_PATTERN.matcher(line.text.trim());
        if (!qm.matches()) {
            return null;
        }
        String question = qm.group(1).trim();
        StringBuilder sb = new StringBuilder(line.text.trim());
        int end = start;

        for (int i = start + 1; i < lines.size(); i++) {
            String trimmed = lines.get(i).text.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            // 下一个 FAQ 问题或标题，则结束当前 FAQ
            if (FAQ_QUESTION_PATTERN.matcher(trimmed).matches() || parseHeading(trimmed) != null) {
                break;
            }
            sb.append("\n").append(lines.get(i).text);
            end = i;
        }
        return new FaqMatch(question, sb.toString(), end);
    }

    private boolean isListItem(String line) {
        return LIST_ITEM_PATTERN.matcher(line).matches();
    }

    private int findListEnd(List<LineInfo> lines, int start) {
        for (int i = start + 1; i < lines.size(); i++) {
            String trimmed = lines.get(i).text.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            // 遇到标题或新的 FAQ 问题时结束当前列表块
            if (parseHeading(trimmed) != null || FAQ_QUESTION_PATTERN.matcher(trimmed).matches()) {
                return i - 1;
            }
            // 相邻列表项继续合并到同一个列表块
            if (isListItem(trimmed)) {
                continue;
            }
            // 列表项的续行通常缩进或紧跟上一行，遇到新段落且非缩进则结束
            if (!lines.get(i).text.startsWith(" ") && !lines.get(i).text.startsWith("\t")) {
                return i - 1;
            }
        }
        return lines.size() - 1;
    }

    private DefinitionMatch tryParseDefinition(List<LineInfo> lines, int start) {
        LineInfo line = lines.get(start);
        String trimmed = line.text.trim();
        // 模式1：术语（中文括号解释）
        // 模式2："是指" / "定义为" / "称作" 在同一行
        int idx = findDefinitionSplitter(trimmed);
        if (idx <= 0) {
            return null;
        }
        String term = trimmed.substring(0, idx).trim();
        StringBuilder sb = new StringBuilder(trimmed);
        int end = start;
        for (int i = start + 1; i < lines.size(); i++) {
            String t = lines.get(i).text.trim();
            if (t.isEmpty()) {
                continue;
            }
            if (parseHeading(t) != null || FAQ_QUESTION_PATTERN.matcher(t).matches() || isListItem(t)) {
                break;
            }
            sb.append("\n").append(lines.get(i).text);
            end = i;
        }
        return new DefinitionMatch(term, sb.toString(), end);
    }

    private int findDefinitionSplitter(String line) {
        String[] markers = {"是指", "定义为", "称作", "称为", "即", ":"};
        for (String marker : markers) {
            int idx = line.indexOf(marker);
            if (idx > 0 && idx < line.length() - marker.length()) {
                return idx;
            }
        }
        // 中文括号术语解释
        int bracket = line.indexOf("（");
        if (bracket > 0 && line.contains("）")) {
            return bracket;
        }
        return -1;
    }

    private int findParagraphEnd(List<LineInfo> lines, int start) {
        for (int i = start + 1; i < lines.size(); i++) {
            String trimmed = lines.get(i).text.trim();
            if (trimmed.isEmpty()) {
                return i - 1;
            }
            if (parseHeading(trimmed) != null
                    || isListItem(trimmed)
                    || FAQ_QUESTION_PATTERN.matcher(trimmed).matches()
                    || isTableLine(trimmed)
                    || trimmed.startsWith("```")
                    || isIndentedCode(lines.get(i).text)) {
                return i - 1;
            }
        }
        return lines.size() - 1;
    }

    private String joinLines(List<LineInfo> lines, int start, int end) {
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < Math.min(end, lines.size()); i++) {
            if (i > start) sb.append("\n");
            sb.append(lines.get(i).text);
        }
        return sb.toString().trim();
    }

    private record LineInfo(int number, String text) {
    }

    private record HeadingInfo(int level, String title) {
    }

    private record FaqMatch(String question, String content, int endIndex) {
    }

    private record DefinitionMatch(String term, String content, int endIndex) {
    }
}
