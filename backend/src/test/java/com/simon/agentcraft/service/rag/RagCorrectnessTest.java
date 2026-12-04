package com.simon.agentcraft.service.rag;

import com.simon.agentcraft.config.AiConfigHolder;
import com.simon.agentcraft.tenant.TenantContext;
import io.milvus.response.SearchResultsWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RagCorrectnessTest {

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    // ---------- 分词：BM25 需要真实词频 ----------

    @Test
    void tokenizeKeepsDuplicatesForTermFrequency() {
        ChineseTextTokenizer tokenizer = new ChineseTextTokenizer();
        List<String> once = tokenizer.tokenize("redis");
        List<String> thrice = tokenizer.tokenize("redis redis redis");
        assertThat(once).hasSize(1);
        assertThat(thrice).hasSize(3).containsOnly(once.get(0));
    }

    @Test
    void tokenizeDistinctRemovesDuplicatesAndKeepsOrder() {
        ChineseTextTokenizer tokenizer = new ChineseTextTokenizer();
        String redis = tokenizer.tokenize("redis").get(0);
        String milvus = tokenizer.tokenize("milvus").get(0);
        assertThat(tokenizer.tokenizeDistinct("redis milvus redis")).containsExactly(redis, milvus);
    }

    // ---------- RRF 去重键 ----------

    private static RetrievedChunk chunk(String content, long kbId, RetrievedChunk.Source source) {
        RetrievedChunk c = new RetrievedChunk();
        c.setContent(content);
        c.setKnowledgeBaseId(kbId);
        c.setSource(source);
        return c;
    }

    private static RRFFusion fusion() {
        AiConfigHolder holder = mock(AiConfigHolder.class);
        when(holder.getInt(anyString(), anyInt())).thenReturn(60);
        return new RRFFusion(holder);
    }

    @Test
    void chunksSharingLongPrefixAreNotMerged() {
        String prefix = "第三章 部署说明：本章节介绍生产环境部署所需的全部前置条件与配置项，请逐项核对。";
        RetrievedChunk a = chunk(prefix + "A 部分：数据库。", 1L, RetrievedChunk.Source.VECTOR);
        RetrievedChunk b = chunk(prefix + "B 部分：消息队列。", 1L, RetrievedChunk.Source.BM25);

        List<RetrievedChunk> fused = fusion().fuse(List.of(a), List.of(b), 10);

        assertThat(fused).hasSize(2);
    }

    @Test
    void sameContentFromTwoRoutesMergesAsHybridWithSummedScore() {
        RetrievedChunk v = chunk("Milvus 主键是 VarChar", 1L, RetrievedChunk.Source.VECTOR);
        RetrievedChunk b = chunk("Milvus  主键是 VarChar ", 1L, RetrievedChunk.Source.BM25);
        RetrievedChunk other = chunk("无关内容", 1L, RetrievedChunk.Source.BM25);

        List<RetrievedChunk> fused = fusion().fuse(List.of(v), List.of(other, b), 10);

        assertThat(fused).hasSize(2);
        assertThat(fused.get(0).getSource()).isEqualTo(RetrievedChunk.Source.HYBRID);
        assertThat(fused.get(0).getScore()).isGreaterThan(fused.get(1).getScore());
    }

    @Test
    void sameContentInDifferentKnowledgeBasesStaysSeparate() {
        RetrievedChunk a = chunk("相同段落", 1L, RetrievedChunk.Source.VECTOR);
        RetrievedChunk b = chunk("相同段落", 2L, RetrievedChunk.Source.BM25);
        assertThat(RRFFusion.dedupKey(a)).isNotEqualTo(RRFFusion.dedupKey(b));
    }

    @Test
    void fuseToleratesNullLists() {
        RetrievedChunk v = chunk("内容", 1L, RetrievedChunk.Source.VECTOR);
        assertThat(fusion().fuse(List.of(v), null, null, 5)).hasSize(1);
    }

    // ---------- 缓存范围隔离 ----------

    @Test
    void cacheKeyDiffersAcrossUsersTenantsAndKnowledgeBases() {
        String q = "如何重置密码";
        String userA = RagCacheService.cacheKey(q, RagCacheScope.of(1L, List.of(10L)));
        String userB = RagCacheService.cacheKey(q, RagCacheScope.of(2L, List.of(10L)));
        String otherKb = RagCacheService.cacheKey(q, RagCacheScope.of(1L, List.of(11L)));
        TenantContext.setCurrentTenantId("t2");
        String otherTenant = RagCacheService.cacheKey(q, RagCacheScope.of(1L, List.of(10L)));

        assertThat(List.of(userB, otherKb, otherTenant)).doesNotContain(userA);
    }

    @Test
    void scopeNormalizesKnowledgeBaseOrderAndDuplicates() {
        RagCacheScope a = RagCacheScope.of("7", Arrays.asList(3L, 1L, null, 3L));
        RagCacheScope b = RagCacheScope.of("7", List.of(1L, 3L));
        assertThat(a.key()).isEqualTo(b.key());
        assertThat(a.indexTags()).containsExactly("1", "3");
    }

    @Test
    void unscopedQueryIsIndexedUnderAllTag() {
        assertThat(RagCacheScope.of(1L, null).indexTags()).containsExactly(RagCacheScope.ALL_KB);
    }

    @Test
    void intentCacheKeyIsScoped() {
        String q = "报销流程";
        assertThat(QueryIntentCacheService.buildKey(RagCacheScope.of(1L, List.of()), q))
                .isNotEqualTo(QueryIntentCacheService.buildKey(RagCacheScope.of(2L, List.of()), q));
    }

    // ---------- Milvus 主键 ----------

    @Test
    void vectorIdUsesStringPrimaryKeyWhenPresent() {
        SearchResultsWrapper.IDScore str = mock(SearchResultsWrapper.IDScore.class);
        when(str.getStrID()).thenReturn("abc123");
        assertThat(VectorRetriever.idOf(str)).isEqualTo("abc123");

        SearchResultsWrapper.IDScore num = mock(SearchResultsWrapper.IDScore.class);
        when(num.getStrID()).thenReturn("");
        when(num.getLongID()).thenReturn(42L);
        assertThat(VectorRetriever.idOf(num)).isEqualTo("42");
    }
}
