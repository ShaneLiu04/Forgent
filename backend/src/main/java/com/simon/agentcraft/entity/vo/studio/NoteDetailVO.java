package com.simon.agentcraft.entity.vo.studio;

import com.simon.agentcraft.entity.studio.Note;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 笔记详情：正文 + 出链（[[标题]]）+ 反向链接
 */
@Data
public class NoteDetailVO {
    private Note note;
    private List<LinkRef> outgoing = new ArrayList<>();
    private List<LinkRef> backlinks = new ArrayList<>();

    @Data
    public static class LinkRef {
        /** 目标笔记不存在时为 null，前端可据此提示创建 */
        private Long noteId;
        private String title;
        private String summary;
        private LocalDateTime updateTime;

        public static LinkRef of(Long noteId, String title, String summary, LocalDateTime updateTime) {
            LinkRef ref = new LinkRef();
            ref.setNoteId(noteId);
            ref.setTitle(title);
            ref.setSummary(summary);
            ref.setUpdateTime(updateTime);
            return ref;
        }
    }
}
