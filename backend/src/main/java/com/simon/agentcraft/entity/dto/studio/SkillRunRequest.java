package com.simon.agentcraft.entity.dto.studio;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 运行 Skill 的请求
 */
@Data
public class SkillRunRequest {

    @NotBlank(message = "输入内容不能为空")
    @Size(max = 20000, message = "输入内容不能超过 20000 字")
    private String input;

    /** 额外检索的知识库，为空时仅使用 Skill 自带的参考资料 */
    private List<Long> kbIds;
}
