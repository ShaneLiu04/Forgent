package com.simon.agentcraft.entity.vo.studio;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Wiki 目录树节点（不含正文）
 */
@Data
public class WikiPageNode {
    private Long id;
    private Long parentId;
    private String title;
    private String pageType;
    private Long refId;
    private Integer sortOrder;
    private LocalDateTime updateTime;
    private List<WikiPageNode> children = new ArrayList<>();
}
