package com.simon.agentcraft.techblog.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.simon.agentcraft.techblog.entity.TechBlogSiteExport;

/**
 * 离线站点导出服务
 */
public interface TechBlogSiteExportService extends IService<TechBlogSiteExport> {

    /**
     * 更新导出状态为完成
     */
    boolean markCompleted(Long exportId, String exportPath, Long fileSizeBytes, Integer articleCount);

    /**
     * 更新导出状态为失败
     */
    boolean markFailed(Long exportId, String failReason);

    /**
     * 增加下载次数
     */
    boolean incrementDownloadCount(Long exportId);
}
