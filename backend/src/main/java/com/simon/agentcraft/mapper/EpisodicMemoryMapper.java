package com.simon.agentcraft.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.entity.EpisodicMemory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 情景记忆 Mapper。
 */
@Mapper
public interface EpisodicMemoryMapper extends BaseMapper<EpisodicMemory> {

    /**
     * 按用户与任务类型召回最近的情景记忆。
     */
    @Select("<script>"
            + "SELECT * FROM episodic_memory "
            + "WHERE user_id = #{userId} "
            + "<if test='taskType != null'> AND task_type = #{taskType} </if> "
            + "ORDER BY create_time DESC LIMIT #{limit}"
            + "</script>")
    List<EpisodicMemory> recallByUserAndTaskType(@Param("userId") Long userId,
                                                  @Param("taskType") String taskType,
                                                  @Param("limit") Integer limit);

    /**
     * 增加被召回次数。
     */
    @Update("UPDATE episodic_memory SET recalled_count = recalled_count + 1, "
            + "last_recalled_at = CURRENT_TIMESTAMP WHERE episode_id = #{episodeId}")
    int incrementRecalledCount(@Param("episodeId") String episodeId);
}
