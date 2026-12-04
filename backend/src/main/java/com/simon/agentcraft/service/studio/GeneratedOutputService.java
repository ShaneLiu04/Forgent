package com.simon.agentcraft.service.studio;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.entity.studio.GeneratedOutput;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.mapper.GeneratedOutputMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 创作输出中心服务
 *
 * <p>管理由 Chat / Craft / 知识库生成的各类结构化成果，仅创建者可访问。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GeneratedOutputService {

    private final GeneratedOutputMapper outputMapper;

    public PageVO<GeneratedOutput> page(Long userId, String outputType, String keyword, int page, int size) {
        Page<GeneratedOutput> p = new Page<>(page, size);
        outputMapper.selectPage(p, new LambdaQueryWrapper<GeneratedOutput>()
                .eq(GeneratedOutput::getDeleted, 0)
                .eq(GeneratedOutput::getUserId, userId)
                .eq(StringUtils.isNotBlank(outputType), GeneratedOutput::getOutputType, outputType)
                .like(StringUtils.isNotBlank(keyword), GeneratedOutput::getTitle, keyword)
                .orderByDesc(GeneratedOutput::getCreateTime));
        return PageVO.of(p);
    }

    public GeneratedOutput getOwned(Long id, Long userId) {
        GeneratedOutput output = outputMapper.selectById(id);
        return StudioAccess.requireOwned(output, output == null ? null : output.getUserId(), userId);
    }

    @Transactional
    public GeneratedOutput create(GeneratedOutput output, Long userId) {
        validate(output.getTitle(), output.getContent());
        if (StringUtils.isBlank(output.getOutputType())) {
            output.setOutputType("report");
        }
        output.setId(null);
        output.setUserId(userId);
        output.setOutputKey("out-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        if (output.getStatus() == null) {
            output.setStatus("READY");
        }
        outputMapper.insert(output);
        log.info("[GeneratedOutputService] 创建输出: id={}, key={}, type={}",
                output.getId(), output.getOutputKey(), output.getOutputType());
        return output;
    }

    @Transactional
    public void update(Long id, GeneratedOutput input, Long userId) {
        GeneratedOutput output = getOwned(id, userId);
        validate(input.getTitle(), input.getContent());
        output.setTitle(input.getTitle().trim());
        if (StringUtils.isNotBlank(input.getOutputType())) {
            output.setOutputType(input.getOutputType());
        }
        output.setContent(input.getContent());
        output.setContentUrl(input.getContentUrl());
        output.setMetadata(input.getMetadata());
        if (input.getStatus() != null) {
            output.setStatus(input.getStatus());
        }
        outputMapper.updateById(output);
        log.info("[GeneratedOutputService] 更新输出: id={}", id);
    }

    @Transactional
    public void delete(Long id, Long userId) {
        getOwned(id, userId);
        outputMapper.deleteById(id);
        log.info("[GeneratedOutputService] 删除输出: id={}", id);
    }

    private static void validate(String title, String content) {
        if (StringUtils.isBlank(title) || title.length() > 200) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "标题不能为空且不超过 200 字");
        }
        if (content != null && content.length() > 200_000) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "内容不能超过 20 万字");
        }
    }
}
