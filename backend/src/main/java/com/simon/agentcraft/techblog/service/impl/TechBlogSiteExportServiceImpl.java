package com.simon.agentcraft.techblog.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.simon.agentcraft.techblog.entity.TechBlogSiteExport;
import com.simon.agentcraft.techblog.mapper.TechBlogSiteExportMapper;
import com.simon.agentcraft.techblog.service.TechBlogSiteExportService;
import org.springframework.stereotype.Service;

/**
 * 离线站点导出服务实现
 */
@Service
public class TechBlogSiteExportServiceImpl extends ServiceImpl<TechBlogSiteExportMapper, TechBlogSiteExport> implements TechBlogSiteExportService {

    @Override
    public boolean markCompleted(Long exportId, String exportPath, Long fileSizeBytes, Integer articleCount) {
        TechBlogSiteExport export = new TechBlogSiteExport();
        export.setId(exportId);
        export.setStatus("completed");
        export.setExportPath(exportPath);
        export.setFileSizeBytes(fileSizeBytes);
        export.setArticleCount(articleCount);
        return updateById(export);
    }

    @Override
    public boolean markFailed(Long exportId, String failReason) {
        TechBlogSiteExport export = new TechBlogSiteExport();
        export.setId(exportId);
        export.setStatus("failed");
        export.setFailReason(failReason);
        return updateById(export);
    }

    @Override
    public boolean incrementDownloadCount(Long exportId) {
        TechBlogSiteExport export = getById(exportId);
        if (export == null) {
            return false;
        }
        export.setDownloadCount(export.getDownloadCount() + 1);
        return updateById(export);
    }
}
