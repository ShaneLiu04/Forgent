package com.simon.agentcraft.service;

import com.simon.agentcraft.entity.dto.AuditExportRequestDTO;
import com.simon.agentcraft.entity.dto.AuditQueryDTO;
import com.simon.agentcraft.entity.vo.AuditMessageVO;
import com.simon.agentcraft.entity.vo.PageVO;

/**
 * 统一审计中心服务
 */
public interface AuditService {

    /**
     * 分页查询审计消息
     */
    PageVO<AuditMessageVO> queryMessages(AuditQueryDTO dto);

    /**
     * 导出审计消息
     */
    byte[] exportMessages(AuditExportRequestDTO dto);
}
