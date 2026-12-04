package com.simon.agentcraft.entity.vo.studio;

import com.simon.agentcraft.entity.studio.Wiki;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Wiki 列表项
 */
@Data
public class WikiSummaryVO {
    private Long id;
    private String wikiKey;
    private String name;
    private String description;
    private String coverUrl;
    private List<String> tags;
    private String status;
    private long pageCount;
    private LocalDateTime updateTime;

    public static WikiSummaryVO of(Wiki wiki, List<String> tags, long pageCount) {
        WikiSummaryVO vo = new WikiSummaryVO();
        vo.setId(wiki.getId());
        vo.setWikiKey(wiki.getWikiKey());
        vo.setName(wiki.getName());
        vo.setDescription(wiki.getDescription());
        vo.setCoverUrl(wiki.getCoverUrl());
        vo.setTags(tags);
        vo.setStatus(wiki.getStatus());
        vo.setPageCount(pageCount);
        vo.setUpdateTime(wiki.getUpdateTime());
        return vo;
    }
}
