package com.simon.agentcraft.security.rbac.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.security.rbac.entity.DataPermission;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 数据权限 Mapper
 */
@Mapper
public interface DataPermissionMapper extends BaseMapper<DataPermission> {

    /**
     * 查询用户的数据权限范围
     */
    @Select("SELECT * FROM sys_data_permission " +
            "WHERE (user_id = #{userId} OR role_id IN (" +
            "  SELECT role_id FROM sys_user_role WHERE user_id = #{userId}" +
            ")) AND resource_type = #{resourceType} " +
            "AND deleted = 0 AND status = 1")
    List<DataPermission> selectByUserIdAndResourceType(@Param("userId") Long userId,
                                                       @Param("resourceType") String resourceType);

    /**
     * 查询用户角色的数据权限范围
     */
    List<DataPermission> selectByRoleIdsAndResourceType(@Param("roleIds") List<Long> roleIds,
                                                        @Param("resourceType") String resourceType);
}
