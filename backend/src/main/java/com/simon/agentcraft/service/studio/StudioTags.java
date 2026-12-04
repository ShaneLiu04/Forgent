package com.simon.agentcraft.service.studio;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 标签列表与 JSON 数组列之间的转换。
 */
public final class StudioTags {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_TAGS = 10;
    private static final int MAX_TAG_LENGTH = 30;

    private StudioTags() {
    }

    public static List<String> parse(String raw) {
        if (StringUtils.isBlank(raw)) {
            return Collections.emptyList();
        }
        try {
            List<String> list = MAPPER.readValue(raw, new TypeReference<List<String>>() {
            });
            return list == null ? Collections.emptyList() : list;
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    /** 去空、去重、限长后重新序列化；结果为空时返回 null。 */
    public static String normalize(String raw) {
        List<String> clean = new ArrayList<>();
        for (String t : parse(raw)) {
            String tag = StringUtils.trimToEmpty(t).replace("\"", "");
            if (!tag.isEmpty() && tag.length() <= MAX_TAG_LENGTH && !clean.contains(tag)) {
                clean.add(tag);
            }
            if (clean.size() >= MAX_TAGS) {
                break;
            }
        }
        if (clean.isEmpty()) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(clean);
        } catch (Exception e) {
            return null;
        }
    }
}
