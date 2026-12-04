package com.simon.agentcraft.multimodal.controller;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.multimodal.ocr.OcrResult;
import com.simon.agentcraft.multimodal.service.MultimodalImageIndexService;
import com.simon.agentcraft.multimodal.service.MultimodalRagService;
import com.simon.agentcraft.service.knowledge.MinioService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * 多模态知识库管理控制器
 *
 * <p>提供知识库图片文件的多模态索引、OCR 调试等接口。
 */
@Slf4j
@RestController
@RequestMapping("/api/v2/multimodal/kb")
@RequiredArgsConstructor
public class MultimodalKnowledgeController {

    private final MultimodalRagService multimodalRagService;
    private final MultimodalImageIndexService imageIndexService;
    private final MinioService minioService;

    /**
     * 对知识库中图片文件进行多模态索引
     * POST /api/v2/multimodal/kb/{kbId}/index
     *
     * @param kbId      知识库 ID
     * @param imageFile 图片文件（支持单文件上传）
     * @param imagePath 图片存储路径（已在 MinIO 中）
     * @param sourceName 来源文档名
     * @param pageNumber 页码（PDF 截图时有效）
     * @return 索引结果
     */
    @PostMapping("/{kbId}/index")
    public Result<String> indexImage(
            @PathVariable Long kbId,
            @RequestParam(value = "file", required = false) MultipartFile imageFile,
            @RequestParam(value = "imagePath", required = false) String imagePath,
            @RequestParam(value = "sourceName", defaultValue = "unknown") String sourceName,
            @RequestParam(value = "pageNumber", defaultValue = "0") int pageNumber) {

        try {
            String actualPath = imagePath;
            String base64 = null;

            if (imageFile != null && !imageFile.isEmpty()) {
                // 上传新文件
                actualPath = minioService.uploadFile(imageFile, "multimodal/kb/" + kbId);
                base64 = Base64.getEncoder().encodeToString(imageFile.getBytes());
            } else if (imagePath != null && !imagePath.isBlank()) {
                // 读取已存在的文件
                try (java.io.InputStream is = minioService.getFileStream(imagePath)) {
                    base64 = Base64.getEncoder().encodeToString(is.readAllBytes());
                }
            } else {
                return Result.error("请上传图片文件或提供 imagePath");
            }

            String vectorId = multimodalRagService.indexImage(kbId, base64, actualPath, sourceName, pageNumber);
            return Result.success("索引成功，向量 ID: " + vectorId);

        } catch (Exception e) {
            log.error("[MultimodalKnowledgeController] 图片索引失败，kbId={}", kbId, e);
            return Result.error("图片索引失败: " + e.getMessage());
        }
    }

    /**
     * 批量索引图片
     * POST /api/v2/multimodal/kb/{kbId}/index/batch
     */
    @PostMapping("/{kbId}/index/batch")
    public Result<List<String>> indexImagesBatch(
            @PathVariable Long kbId,
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam(value = "sourceName", defaultValue = "unknown") String sourceName) {

        List<MultimodalImageIndexService.ImageVectorInput> inputs = new ArrayList<>();
        try {
            for (int i = 0; i < files.size(); i++) {
                MultipartFile file = files.get(i);
                if (file.isEmpty()) continue;
                String path = minioService.uploadFile(file, "multimodal/kb/" + kbId);
                String base64 = Base64.getEncoder().encodeToString(file.getBytes());
                inputs.add(new MultimodalImageIndexService.ImageVectorInput(
                        kbId, path, base64, "", sourceName, i + 1));
            }
            List<String> ids = multimodalRagService.indexImagesBatch(inputs);
            return Result.success(ids);
        } catch (Exception e) {
            log.error("[MultimodalKnowledgeController] 批量索引失败，kbId={}", kbId, e);
            return Result.error("批量索引失败: " + e.getMessage());
        }
    }

    /**
     * OCR 调试接口：提取图片文字
     * POST /api/v2/multimodal/kb/ocr
     */
    @PostMapping("/ocr")
    public Result<OcrResult> debugOcr(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            return Result.error("上传文件为空");
        }
        try {
            String base64 = Base64.getEncoder().encodeToString(file.getBytes());
            OcrResult result = multimodalRagService.extractOcr(base64);
            return Result.success(result);
        } catch (Exception e) {
            log.error("[MultimodalKnowledgeController] OCR 调试失败", e);
            return Result.error("OCR 失败: " + e.getMessage());
        }
    }

    /**
     * 删除知识库的多模态向量
     * DELETE /api/v2/multimodal/kb/{kbId}/vectors
     */
    @DeleteMapping("/{kbId}/vectors")
    public Result<Void> deleteVectors(@PathVariable Long kbId) {
        try {
            imageIndexService.deleteByKnowledgeBaseId(kbId);
            return Result.success();
        } catch (Exception e) {
            log.error("[MultimodalKnowledgeController] 删除向量失败，kbId={}", kbId, e);
            return Result.error("删除失败: " + e.getMessage());
        }
    }
}
