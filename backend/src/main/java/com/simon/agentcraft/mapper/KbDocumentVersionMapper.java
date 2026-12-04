package com.simon.agentcraft.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.entity.KbDocumentVersion;
import org.apache.ibatis.annotations.Mapper;

/**
 * 知识库文档版本 Mapper
 * 对应数据表: kb_document_version
 */
@Mapper
public interface KbDocumentVersionMapper extends BaseMapper<KbDocumentVersion> {
}
