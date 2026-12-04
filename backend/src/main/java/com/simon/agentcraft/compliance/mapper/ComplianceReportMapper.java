package com.simon.agentcraft.compliance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.compliance.entity.ComplianceReport;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 合规报告 Mapper
 */
@Mapper
public interface ComplianceReportMapper extends BaseMapper<ComplianceReport> {

    @Select("SELECT * FROM compliance_report ORDER BY check_date DESC LIMIT #{limit}")
    List<ComplianceReport> selectRecent(@Param("limit") int limit);
}
