package com.simon.agentcraft.service.impl;

import com.simon.agentcraft.entity.KnowledgeBase;
import com.simon.agentcraft.entity.KbChunk;
import com.simon.agentcraft.entity.KbDocumentVersion;
import com.simon.agentcraft.mapper.KbChunkMapper;
import com.simon.agentcraft.mapper.KbDocumentVersionMapper;
import com.simon.agentcraft.mapper.KnowledgeBaseMapper;
import com.simon.agentcraft.metrics.MetricsService;
import com.simon.agentcraft.service.knowledge.DocumentExtractor;
import com.simon.agentcraft.service.knowledge.MilvusService;
import com.simon.agentcraft.service.knowledge.MinioService;
import com.simon.agentcraft.service.knowledge.TextChunker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DocumentProcessTaskTest {

    private KnowledgeBaseMapper knowledgeBaseMapper;
    private KbChunkMapper kbChunkMapper;
    private MilvusService milvusService;
    private MinioService minioService;
    private DocumentExtractor documentExtractor;
    private TextChunker textChunker;
    private EmbeddingModel embeddingModel;
    private MetricsService metricsService;
    private KbDocumentVersionMapper versionMapper;
    private DocumentProcessTask task;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        knowledgeBaseMapper = mock(KnowledgeBaseMapper.class);
        kbChunkMapper = mock(KbChunkMapper.class);
        milvusService = mock(MilvusService.class);
        minioService = mock(MinioService.class);
        documentExtractor = mock(DocumentExtractor.class);
        textChunker = mock(TextChunker.class);
        embeddingModel = mock(EmbeddingModel.class);
        metricsService = mock(MetricsService.class);
        versionMapper = mock(KbDocumentVersionMapper.class);

        task = new DocumentProcessTask(
                knowledgeBaseMapper, kbChunkMapper, versionMapper, milvusService,
                minioService, documentExtractor, textChunker, embeddingModel, metricsService
        );
        ReflectionTestUtils.setField(task, "uploadPath", tempDir.toString());
    }

    private KnowledgeBase kb(Long id, String status, String fileUrl) {
        KnowledgeBase kb = new KnowledgeBase();
        kb.setId(id);
        kb.setStatus(status);
        kb.setFileUrl(fileUrl);
        kb.setFileType("txt");
        kb.setCategory("test");
        kb.setChunkCount(0);
        return kb;
    }

    private KbDocumentVersion version(Long id, Long kbId, String fileUrl) {
        KbDocumentVersion version = new KbDocumentVersion();
        version.setId(id);
        version.setKbId(kbId);
        version.setFileUrl(fileUrl);
        version.setStatus("pending");
        return version;
    }

    @Test
    void readyStatusIsSkipped() {
        when(knowledgeBaseMapper.selectById(2L)).thenReturn(kb(2L, "ready", "k/2.txt"));
        task.process(2L, 1L);
        verify(knowledgeBaseMapper, never()).updateById(any(KnowledgeBase.class));
        verifyNoInteractions(versionMapper, milvusService);
    }

    @Test
    void successfulProcessingUpdatesStatus() throws Exception {
        Path knowledgeDir = tempDir.resolve("knowledge");
        Files.createDirectories(knowledgeDir);
        Path file = knowledgeDir.resolve("3.txt");
        Files.writeString(file, "hello world");

        KnowledgeBase kb = kb(3L, "uploading", "knowledge/3.txt");
        when(knowledgeBaseMapper.selectById(3L)).thenReturn(kb);
        when(versionMapper.selectById(1L)).thenReturn(version(1L, 3L, "knowledge/3.txt"));
        when(documentExtractor.extract(any(), eq("txt"))).thenReturn("hello world content");
        TextChunker.TextChunk chunk = new TextChunker.TextChunk();
        chunk.setKnowledgeBaseId(3L);
        chunk.setContent("chunk1");
        chunk.setChunkIndex(0);
        when(textChunker.chunk(anyString(), eq(3L), eq("test"))).thenReturn(List.of(chunk));
        when(embeddingModel.embed("chunk1")).thenReturn(new float[]{0.1f, 0.2f, 0.3f});

        task.process(3L, 1L);

        ArgumentCaptor<KnowledgeBase> captor = ArgumentCaptor.forClass(KnowledgeBase.class);
        verify(knowledgeBaseMapper, atLeast(1)).updateById(captor.capture());
        List<KnowledgeBase> updates = captor.getAllValues();
        KnowledgeBase finalState = updates.get(updates.size() - 1);
        assertEquals("ready", finalState.getStatus());
        assertEquals(1, finalState.getChunkCount());
        verify(kbChunkMapper, times(1)).insert(any(KbChunk.class));
        verify(milvusService, times(1)).insertVectors(anyList(), anyList());
        verify(metricsService, times(1)).record(eq(MetricsService.DOCUMENT_PROCESS_DURATION), anyLong(), eq("status"), eq("success"));
    }

    @Test
    void failedProcessingMarksFailedAndCleansChunks() throws Exception {
        Path knowledgeDir = tempDir.resolve("knowledge");
        Files.createDirectories(knowledgeDir);
        Path file = knowledgeDir.resolve("4.txt");
        Files.writeString(file, "hello");

        KnowledgeBase kb = kb(4L, "uploading", "knowledge/4.txt");
        when(knowledgeBaseMapper.selectById(4L)).thenReturn(kb);
        when(versionMapper.selectById(1L)).thenReturn(version(1L, 4L, "knowledge/4.txt"));
        when(documentExtractor.extract(any(), eq("txt"))).thenThrow(new RuntimeException("parse error"));

        task.process(4L, 1L);

        ArgumentCaptor<KnowledgeBase> captor = ArgumentCaptor.forClass(KnowledgeBase.class);
        verify(knowledgeBaseMapper, atLeast(1)).updateById(captor.capture());
        List<KnowledgeBase> updates = captor.getAllValues();
        KnowledgeBase finalState = updates.get(updates.size() - 1);
        assertEquals("failed", finalState.getStatus());
        assertEquals("parse error", finalState.getErrorMsg());
        verify(kbChunkMapper, atLeast(1)).delete(any());
        verify(metricsService, times(1)).record(eq(MetricsService.DOCUMENT_PROCESS_DURATION), anyLong(), eq("status"), eq("failed"));
    }
}
