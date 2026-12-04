package com.simon.agentcraft.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.entity.SemanticMemory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 语义记忆 Mapper。
 */
@Mapper
public interface SemanticMemoryMapper extends BaseMapper<SemanticMemory> {

    /**
     * 按用户与类别召回语义记忆。
     *
     * @param userId   用户ID，传入 null 查询公共知识
     * @param category 类别过滤，传入 null 不过滤
     * @param limit    返回条数
     * @return 语义记忆列表
     */
    @Select("<script>"
            + "SELECT * FROM semantic_memory "
            + "WHERE status = 'ACTIVE' AND deleted = 0 "
            + "AND (user_id = #{userId} OR user_id IS NULL) "
            + "<if test='category != null'> AND category = #{category} </if> "
            + "ORDER BY weight DESC, create_time DESC LIMIT #{limit}"
            + "</script>")
    List<SemanticMemory> recallByUserAndCategory(@Param("userId") Long userId,
                                                  @Param("category") String category,
                                                  @Param("limit") Integer limit);
}
