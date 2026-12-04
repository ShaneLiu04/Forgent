package com.simon.agentcraft.service.impl;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.TypeReference;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.config.AiConfigHolder;
import com.simon.agentcraft.entity.RagEvalDataset;
import com.simon.agentcraft.entity.RagEvalQuestion;
import com.simon.agentcraft.entity.RagEvalResult;
import com.simon.agentcraft.entity.RagEvalRun;
import com.simon.agentcraft.entity.dto.RagEvalDatasetCreateDTO;
import com.simon.agentcraft.entity.dto.RagEvalQuestionBatchDTO;
import com.simon.agentcraft.entity.dto.RagEvalQuestionDTO;
import com.simon.agentcraft.entity.dto.RagEvalRunRequestDTO;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.entity.vo.RagEvalMetricsVO;
import com.simon.agentcraft.entity.vo.RagEvalResultVO;
import com.simon.agentcraft.entity.vo.RagEvalRunVO;
import com.simon.agentcraft.mapper.RagEvalDatasetMapper;
import com.simon.agentcraft.mapper.RagEvalQuestionMapper;
import com.simon.agentcraft.mapper.RagEvalResultMapper;
import com.simon.agentcraft.mapper.RagEvalRunMapper;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.service.RagEvaluationService;
import com.simon.agentcraft.service.rag.BM25Retriever;
import com.simon.agentcraft.service.rag.CrossEncoderReranker;
import com.simon.agentcraft.service.rag.PromptAssembler;
import com.simon.agentcraft.service.rag.QueryRewriter;
import com.simon.agentcraft.service.rag.RetrievedChunk;
import com.simon.agentcraft.service.rag.RRFFusion;
import com.simon.agentcraft.service.rag.VectorRetriever;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * RAG 评测平台服务实现
 *
 * <p>直接复用现有 RAG 检索组件（QueryRewriter / VectorRetriever / BM25Retriever / RRFFusion / CrossEncoderReranker / PromptAssembler），
 * 避免经过 SSE 与对话持久化，保证评测过程无副作用。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RagEvaluationServiceImpl implements RagEvaluationService {

    private final RagEvalDatasetMapper datasetMapper;
    private final RagEvalQuestionMapper questionMapper;
    private final RagEvalRunMapper runMapper;
    private final RagEvalResultMapper resultMapper;

    private final QueryRewriter queryRewriter;
    private final VectorRetriever vectorRetriever;
    private final BM25Retriever bm25Retriever;
    private final RRFFusion rrfFusion;
    private final CrossEncoderReranker reranker;
    private final PromptAssembler promptAssembler;
    private final AiConfigHolder aiConfigHolder;
    private final MetricsService metricsService;

    @Autowired
    @Qualifier("evalTaskExecutor")
    private AsyncTaskExecutor evalTaskExecutor;

    private static final List<Integer> RECALL_KS = List.of(1, 3, 5);

    @Override
    public Long createDataset(RagEvalDatasetCreateDTO dto) {
        if (!StringUtils.hasText(dto.getName())) {
            throw new BusinessException("数据集名称不能为空");
        }
        RagEvalDataset dataset = new RagEvalDataset();
        dataset.setName(dto.getName().trim());
        dataset.setDescription(dto.getDescription());
        dataset.setStatus("active");
        datasetMapper.insert(dataset);
        return dataset.getId();
    }

    @Override
    public List<RagEvalDataset> listDatasets() {
        return datasetMapper.selectList(
                new LambdaQueryWrapper<RagEvalDataset>()
                        .orderByDesc(RagEvalDataset::getCreateTime));
    }

    @Override
    public Map<String, Object> getDatasetDetail(Long datasetId) {
        RagEvalDataset dataset = datasetMapper.selectById(datasetId);
        if (dataset == null) {
            throw new BusinessException("数据集不存在");
        }
        List<RagEvalQuestion> questions = questionMapper.selectList(
                new LambdaQueryWrapper<RagEvalQuestion>()
                        .eq(RagEvalQuestion::getDatasetId, datasetId)
                        .orderByAsc(RagEvalQuestion::getId));
        List<Map<String, Object>> questionVos = questions.stream()
                .map(this::convertQuestionToMap)
                .collect(Collectors.toList());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dataset", dataset);
        result.put("questions", questionVos);
        return result;
    }

    private Map<String, Object> convertQuestionToMap(RagEvalQuestion question) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", question.getId());
        map.put("datasetId", question.getDatasetId());
        map.put("query", question.getQuery());
        map.put("expectedAnswer", question.getExpectedAnswer());
        map.put("expectedChunkIds", parseStringList(question.getExpectedChunkIds()));
        map.put("relevantKbIds", parseLongList(question.getRelevantKbIds()));
        map.put("createTime", question.getCreateTime());
        return map;
    }

    @Override
    public void addQuestions(Long datasetId, RagEvalQuestionBatchDTO dto) {
        RagEvalDataset dataset = datasetMapper.selectById(datasetId);
        if (dataset == null) {
            throw new BusinessException("数据集不存在");
        }
        if (CollectionUtils.isEmpty(dto.getQuestions())) {
            throw new BusinessException("问题列表不能为空");
        }
        for (RagEvalQuestionDTO questionDTO : dto.getQuestions()) {
            if (!StringUtils.hasText(questionDTO.getQuery())) {
                throw new BusinessException("问题内容不能为空");
            }
            RagEvalQuestion question = new RagEvalQuestion();
            question.setDatasetId(datasetId);
            question.setQuery(questionDTO.getQuery().trim());
            question.setExpectedAnswer(questionDTO.getExpectedAnswer());
            question.setExpectedChunkIds(JSON.toJSONString(questionDTO.getExpectedChunkIds()));
            question.setRelevantKbIds(JSON.toJSONString(questionDTO.getRelevantKbIds()));
            questionMapper.insert(question);
        }
    }

    @Override
    public List<RagEvalRunVO> listRuns() {
        List<RagEvalRun> runs = runMapper.selectList(
                new LambdaQueryWrapper<RagEvalRun>()
                        .orderByDesc(RagEvalRun::getCreateTime));
        return runs.stream()
                .map(this::convertRunToVo)
                .collect(Collectors.toList());
    }

    @Override
    public String runEvaluation(RagEvalRunRequestDTO dto) {
        Long datasetId = dto.getDatasetId();
        RagEvalDataset dataset = datasetMapper.selectById(datasetId);
        if (dataset == null) {
            throw new BusinessException("数据集不存在");
        }
        Long questionCount = questionMapper.selectCount(
                new LambdaQueryWrapper<RagEvalQuestion>()
                        .eq(RagEvalQuestion::getDatasetId, datasetId));
        if (questionCount == 0) {
            throw new BusinessException("数据集下没有问题，无法启动评测");
        }

        String runId = UUID.randomUUID().toString().replace("-", "");
        RagEvalRun run = new RagEvalRun();
        run.setRunId(runId);
        run.setDatasetId(datasetId);
        run.setStatus("running");
        run.setConfigJson(JSON.toJSONString(dto.getConfigOverrides()));
        run.setTotalQuestions(questionCount.intValue());
        run.setCompletedQuestions(0);
        runMapper.insert(run);

        evalTaskExecutor.submit(() -> executeRun(runId, datasetId, dto.getConfigOverrides()));
        return runId;
    }

    /**
     * 在独立线程中执行评测运行
     */
    private void executeRun(String runId, Long datasetId, Map<String, String> configOverrides) {
        long startTime = System.currentTimeMillis();
        log.info("[RagEvaluation] 开始异步评测运行: runId={}", runId);

        List<RagEvalQuestion> questions = questionMapper.selectList(
                new LambdaQueryWrapper<RagEvalQuestion>()
                        .eq(RagEvalQuestion::getDatasetId, datasetId)
                        .orderByAsc(RagEvalQuestion::getId));

        List<Map<String, Object>> perQuestionMetrics = new ArrayList<>();
        List<Double> latencies = new ArrayList<>();

        try {
            for (RagEvalQuestion question : questions) {
                long questionStart = System.currentTimeMillis();
                processSingleQuestion(runId, question, configOverrides, perQuestionMetrics);
                latencies.add((double) (System.currentTimeMillis() - questionStart));

                RagEvalRun progressUpdate = new RagEvalRun();
                progressUpdate.setCompletedQuestions(perQuestionMetrics.size());
                runMapper.update(progressUpdate,
                        new LambdaQueryWrapper<RagEvalRun>().eq(RagEvalRun::getRunId, runId));
            }

            RagEvalMetricsVO aggregated = aggregateMetrics(perQuestionMetrics, latencies);
            RagEvalRun finalRun = new RagEvalRun();
            finalRun.setStatus("completed");
            finalRun.setMetricsJson(JSON.toJSONString(aggregated));
            finalRun.setCompletedQuestions(perQuestionMetrics.size());
            finalRun.setCompleteTime(LocalDateTime.now());
            runMapper.update(finalRun,
                    new LambdaQueryWrapper<RagEvalRun>().eq(RagEvalRun::getRunId, runId));

            metricsService.record(MetricsService.RAG_EVALUATION_RUN_DURATION,
                    System.currentTimeMillis() - startTime, "runId", runId);
            log.info("[RagEvaluation] 评测运行完成: runId={}", runId);

        } catch (Exception e) {
            log.error("[RagEvaluation] 评测运行异常: runId={}", runId, e);
            RagEvalRun failedRun = new RagEvalRun();
            failedRun.setStatus("failed");
            failedRun.setCompleteTime(LocalDateTime.now());
            runMapper.update(failedRun,
                    new LambdaQueryWrapper<RagEvalRun>().eq(RagEvalRun::getRunId, runId));
        }
    }

    private void processSingleQuestion(String runId, RagEvalQuestion question,
                                       Map<String, String> configOverrides,
                                       List<Map<String, Object>> perQuestionMetrics) {
        List<Long> kbIds = parseLongList(question.getRelevantKbIds());

        String rewritten = queryRewriter.rewrite(question.getQuery());
        int vectorTopK = getConfigInt(configOverrides, "rag.vector_top_k", 10);
        int bm25TopK = getConfigInt(configOverrides, "rag.bm25_top_k", 10);
        int rrfTopN = getConfigInt(configOverrides, "rag.rrf_top_n", 20);
        int rerankTopK = getConfigInt(configOverrides, "rag.rerank_top_k", 5);

        List<RetrievedChunk> vectorResults = vectorRetriever.retrieve(rewritten, null, kbIds, vectorTopK);
        List<RetrievedChunk> bm25Results = bm25Retriever.retrieve(rewritten, null, kbIds, bm25TopK);
        List<RetrievedChunk> fusedResults = rrfFusion.fuse(vectorResults, bm25Results, rrfTopN);
        List<RetrievedChunk> rerankedResults = reranker.rerank(rewritten, fusedResults, rerankTopK);

        String prompt = promptAssembler.assemble(question.getQuery(), rerankedResults, "", "");
        String answer = aiConfigHolder.getChatModel()
                .call(new Prompt(prompt))
                .getResult()
                .getOutput()
                .getText();

        List<String> retrievedIds = rerankedResults.stream()
                .map(RetrievedChunk::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        List<String> expectedIds = parseStringList(question.getExpectedChunkIds());

        List<Double> recallAtK = RECALL_KS.stream()
                .map(k -> RagEvaluationMetricsHelper.computeRecallAtK(retrievedIds, expectedIds, k))
                .collect(Collectors.toList());
        double mrr = RagEvaluationMetricsHelper.computeMrr(retrievedIds, expectedIds);
        double contextPrecision = RagEvaluationMetricsHelper.computeContextPrecision(retrievedIds, expectedIds);

        Integer relevanceScore = judgeAnswerRelevance(question.getQuery(), answer);
        Integer faithfulnessScore = judgeFaithfulness(answer, rerankedResults);

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("recallAtK", recallAtK);
        metrics.put("mrr", mrr);
        metrics.put("contextPrecision", contextPrecision);
        metrics.put("answerRelevance", relevanceScore);
        metrics.put("faithfulness", faithfulnessScore);

        RagEvalResult result = new RagEvalResult();
        result.setRunId(runId);
        result.setQuestionId(question.getId());
        result.setQuery(question.getQuery());
        result.setGeneratedAnswer(answer);
        result.setRetrievedChunkIds(JSON.toJSONString(retrievedIds));
        result.setMetricsJson(JSON.toJSONString(metrics));
        resultMapper.insert(result);

        perQuestionMetrics.add(metrics);
    }

    private Integer judgeAnswerRelevance(String query, String answer) {
        String prompt = String.format("""
                请评价下面生成的答案与用户问题的相关程度，只输出 0-5 之间的整数。
                5 表示完全相关且准确回答了问题，0 表示完全不相关。
                问题：%s
                答案：%s
                分数：""", query, answer);
        try {
            String raw = aiConfigHolder.getChatModel().call(prompt);
            return RagEvaluationMetricsHelper.parseJudgeScore(raw);
        } catch (Exception e) {
            log.warn("[RagEvaluation] 答案相关性评分失败: {}", e.getMessage());
            return null;
        }
    }

    private Integer judgeFaithfulness(String answer, List<RetrievedChunk> chunks) {
        String context = chunks.stream()
                .map(c -> c.getContent() != null ? c.getContent() : "")
                .collect(Collectors.joining("\n---\n"));
        String prompt = String.format("""
                请评价下面生成的答案是否忠于提供的参考上下文，只输出 0-5 之间的整数。
                5 表示完全忠实、无编造，0 表示大量编造或与上下文矛盾。
                参考上下文：
                %s
                答案：%s
                分数：""", context, answer);
        try {
            String raw = aiConfigHolder.getChatModel().call(prompt);
            return RagEvaluationMetricsHelper.parseJudgeScore(raw);
        } catch (Exception e) {
            log.warn("[RagEvaluation] 忠实度评分失败: {}", e.getMessage());
            return null;
        }
    }

    private RagEvalMetricsVO aggregateMetrics(List<Map<String, Object>> perQuestionMetrics,
                                              List<Double> latencies) {
        RagEvalMetricsVO metrics = new RagEvalMetricsVO();
        if (perQuestionMetrics.isEmpty()) {
            metrics.setRecallAtK(List.of(0.0, 0.0, 0.0));
            metrics.setMrr(0.0);
            metrics.setAnswerRelevance(0.0);
            metrics.setFaithfulness(0.0);
            metrics.setContextPrecision(0.0);
            metrics.setAverageLatencyMs(0.0);
            return metrics;
        }

        int size = perQuestionMetrics.size();
        List<Double> avgRecall = new ArrayList<>();
        for (int i = 0; i < RECALL_KS.size(); i++) {
            final int idx = i;
            double sum = 0.0;
            for (Map<String, Object> m : perQuestionMetrics) {
                @SuppressWarnings("unchecked")
                List<?> recall = (List<?>) m.get("recallAtK");
                if (recall != null && idx < recall.size()) {
                    sum += toDouble(recall.get(idx));
                }
            }
            avgRecall.add(sum / size);
        }
        metrics.setRecallAtK(avgRecall);
        metrics.setMrr(perQuestionMetrics.stream()
                .mapToDouble(m -> toDouble(m.get("mrr"))).average().orElse(0.0));
        metrics.setContextPrecision(perQuestionMetrics.stream()
                .mapToDouble(m -> toDouble(m.get("contextPrecision"))).average().orElse(0.0));
        metrics.setAnswerRelevance(perQuestionMetrics.stream()
                .mapToDouble(m -> toDouble(m.get("answerRelevance"))).average().orElse(0.0));
        metrics.setFaithfulness(perQuestionMetrics.stream()
                .mapToDouble(m -> toDouble(m.get("faithfulness"))).average().orElse(0.0));
        metrics.setAverageLatencyMs(latencies.stream()
                .mapToDouble(Double::doubleValue).average().orElse(0.0));
        return metrics;
    }

    private double toDouble(Object value) {
        return value instanceof Number ? ((Number) value).doubleValue() : 0.0;
    }

    @Override
    public RagEvalRunVO getRun(String runId) {
        RagEvalRun run = runMapper.selectOne(
                new LambdaQueryWrapper<RagEvalRun>().eq(RagEvalRun::getRunId, runId));
        if (run == null) {
            throw new BusinessException("运行记录不存在");
        }
        return convertRunToVo(run);
    }

    private RagEvalRunVO convertRunToVo(RagEvalRun run) {
        RagEvalRunVO vo = new RagEvalRunVO();
        vo.setRunId(run.getRunId());
        vo.setDatasetId(run.getDatasetId());
        vo.setStatus(run.getStatus());
        vo.setTotalQuestions(run.getTotalQuestions());
        vo.setCompletedQuestions(run.getCompletedQuestions());
        vo.setCreateTime(run.getCreateTime());
        if (StringUtils.hasText(run.getMetricsJson())) {
            vo.setMetrics(JSON.parseObject(run.getMetricsJson(), RagEvalMetricsVO.class));
        }
        return vo;
    }

    @Override
    public PageVO<RagEvalResultVO> getRunResults(String runId, int page, int size) {
        Page<RagEvalResult> pageObj = new Page<>(page, size);
        LambdaQueryWrapper<RagEvalResult> wrapper = new LambdaQueryWrapper<RagEvalResult>()
                .eq(RagEvalResult::getRunId, runId)
                .orderByDesc(RagEvalResult::getId);
        resultMapper.selectPage(pageObj, wrapper);

        List<RagEvalResultVO> records = pageObj.getRecords().stream()
                .map(this::convertResultToVo)
                .collect(Collectors.toList());
        Page<RagEvalResultVO> voPage = new Page<>(pageObj.getCurrent(), pageObj.getSize());
        voPage.setTotal(pageObj.getTotal());
        voPage.setPages(pageObj.getPages());
        voPage.setRecords(records);
        return PageVO.of(voPage);
    }

    private RagEvalResultVO convertResultToVo(RagEvalResult result) {
        RagEvalResultVO vo = new RagEvalResultVO();
        vo.setQuestionId(result.getQuestionId());
        vo.setQuery(result.getQuery());
        vo.setGeneratedAnswer(result.getGeneratedAnswer());
        vo.setRetrievedChunkIds(parseStringList(result.getRetrievedChunkIds()));
        if (StringUtils.hasText(result.getMetricsJson())) {
            vo.setMetrics(JSON.parseObject(result.getMetricsJson(),
                    new TypeReference<Map<String, Object>>() {}));
        } else {
            vo.setMetrics(new HashMap<>());
        }
        return vo;
    }

    @Override
    public byte[] exportRunResults(String runId, String format) {
        RagEvalRun run = runMapper.selectOne(
                new LambdaQueryWrapper<RagEvalRun>().eq(RagEvalRun::getRunId, runId));
        if (run == null) {
            throw new BusinessException("运行记录不存在");
        }
        List<RagEvalResult> results = resultMapper.selectList(
                new LambdaQueryWrapper<RagEvalResult>()
                        .eq(RagEvalResult::getRunId, runId)
                        .orderByAsc(RagEvalResult::getId));
        if ("csv".equalsIgnoreCase(format)) {
            return exportCsv(results);
        } else if ("json".equalsIgnoreCase(format)) {
            return exportJson(results);
        }
        throw new BusinessException("不支持的导出格式: " + format);
    }

    private byte[] exportCsv(List<RagEvalResult> results) {
        StringBuilder sb = new StringBuilder();
        sb.append("questionId,query,generatedAnswer,retrievedChunkIds,metricsJson\n");
        for (RagEvalResult result : results) {
            sb.append(result.getQuestionId()).append(",");
            sb.append(csvEscape(result.getQuery())).append(",");
            sb.append(csvEscape(result.getGeneratedAnswer())).append(",");
            sb.append(csvEscape(result.getRetrievedChunkIds())).append(",");
            sb.append(csvEscape(result.getMetricsJson())).append("\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private String csvEscape(String value) {
        if (value == null) {
            return "\"\"";
        }
        String escaped = value.replace("\"", "\"\"");
        return "\"" + escaped + "\"";
    }

    private byte[] exportJson(List<RagEvalResult> results) {
        List<Map<String, Object>> list = results.stream().map(r -> {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("questionId", r.getQuestionId());
            map.put("query", r.getQuery());
            map.put("generatedAnswer", r.getGeneratedAnswer());
            map.put("retrievedChunkIds", parseStringList(r.getRetrievedChunkIds()));
            map.put("metrics", StringUtils.hasText(r.getMetricsJson())
                    ? JSON.parseObject(r.getMetricsJson()) : new HashMap<>());
            return map;
        }).collect(Collectors.toList());
        return JSON.toJSONBytes(list);
    }

    private int getConfigInt(Map<String, String> overrides, String key, int defaultValue) {
        if (overrides != null && overrides.containsKey(key)) {
            try {
                return Integer.parseInt(overrides.get(key).trim());
            } catch (NumberFormatException e) {
                log.warn("[RagEvaluation] 配置覆盖项格式错误: key={}, value={}", key, overrides.get(key));
            }
        }
        return aiConfigHolder.getInt(key, defaultValue);
    }

    private List<String> parseStringList(String json) {
        if (!StringUtils.hasText(json) || "null".equals(json)) {
            return new ArrayList<>();
        }
        try {
            return JSON.parseArray(json, String.class);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private List<Long> parseLongList(String json) {
        if (!StringUtils.hasText(json) || "null".equals(json)) {
            return new ArrayList<>();
        }
        try {
            return JSON.parseArray(json, Long.class);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }
}
