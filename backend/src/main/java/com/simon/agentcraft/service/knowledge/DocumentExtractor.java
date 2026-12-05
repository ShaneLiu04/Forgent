package com.simon.agentcraft.service.knowledge;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 文档文本提取器
 * 支持 PDF、Word(docx)、TXT、Markdown 格式
 *
 * <p>所有 extract 方法先将输入流读入内存字节数组，随后使用独立的 {@link ByteArrayInputStream}
 * 进行解析，确保原始输入流被可靠关闭，避免大文件句柄泄漏。</p>
 */
@Slf4j
@Component
public class DocumentExtractor {

    /** 单文档最大解析字节数（100MB），超过将直接抛出异常，防止 OOM */
    private static final int MAX_PARSE_BYTES = 100 * 1024 * 1024;

    /**
     * 按页提取 PDF 文本
     * @return List<PageContent>  每个元素含页码和该页文本
     */
    public List<PageContent> extractPdf(InputStream inputStream) {
        List<PageContent> pages = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(new RandomAccessReadBuffer(inputStream))) {
            PDFTextStripper stripper = new PDFTextStripper();
            int totalPages = document.getNumberOfPages();
            for (int i = 1; i <= totalPages; i++) {
                stripper.setStartPage(i);
                stripper.setEndPage(i);
                String text = stripper.getText(document).trim();
                if (!text.isEmpty()) {
                    pages.add(new PageContent(i, text));
                }
            }
            log.info("PDF提取完成: {}页, {}个有效页", totalPages, pages.size());
        } catch (IOException e) {
            log.error("PDF提取失败", e);
            throw new RuntimeException("PDF解析失败: " + e.getMessage());
        }
        return pages;
    }

    /**
     * 提取 Word(docx) 全文
     */
    public String extractDocx(InputStream inputStream) {
        try (XWPFDocument document = new XWPFDocument(inputStream);
             XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {
            String text = extractor.getText();
            log.info("DOCX提取完成: {}字符", text.length());
            return text;
        } catch (IOException e) {
            log.error("DOCX提取失败", e);
            throw new RuntimeException("Word文档解析失败: " + e.getMessage());
        }
    }

    /**
     * 提取纯文本全文，适用于 TXT / Markdown
     */
    public String extractTxt(InputStream inputStream) {
        return new String(readAllBytes(inputStream), StandardCharsets.UTF_8);
    }

    /**
     * 根据文件类型自动选择提取方式
     * @return 全文字符串（PDF按页拼接）
     */
    public String extract(InputStream inputStream, String fileType) {
        byte[] bytes = readAllBytes(inputStream);
        String type = fileType == null ? "" : fileType.toLowerCase(Locale.ROOT);
        return switch (type) {
            case "pdf" -> {
                List<PageContent> pages = extractPdf(new ByteArrayInputStream(bytes));
                StringBuilder sb = new StringBuilder();
                for (PageContent p : pages) {
                    sb.append(p.text()).append("\n\n");
                }
                yield sb.toString();
            }
            case "docx" -> extractDocx(new ByteArrayInputStream(bytes));
            case "txt", "md", "markdown" -> new String(bytes, StandardCharsets.UTF_8);
            default -> throw new RuntimeException("不支持的文件格式: " + fileType);
        };
    }

    /**
     * 安全读取全部字节，限制最大解析大小
     */
    private byte[] readAllBytes(InputStream inputStream) {
        if (inputStream == null) {
            throw new RuntimeException("文件输入流为空");
        }
        try (InputStream in = inputStream;
             ByteArrayOutputStream out = new ByteArrayOutputStream(8192)) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > MAX_PARSE_BYTES) {
                    throw new RuntimeException("文件超过最大解析限制 100MB");
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("读取文件失败: " + e.getMessage(), e);
        }
    }

    /**
     * 页面内容记录
     */
    public record PageContent(int pageNumber, String text) {}
}
