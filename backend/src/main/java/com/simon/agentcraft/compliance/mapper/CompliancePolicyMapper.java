package com.simon.agentcraft.compliance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.compliance.entity.CompliancePolicy;
import org.apache.ibatis.annotations.Mapper;

/**
 * 合规策略 Mapper
 */
@Mapper
public interface CompliancePolicyMapper extends BaseMapper<CompliancePolicy> {
}
