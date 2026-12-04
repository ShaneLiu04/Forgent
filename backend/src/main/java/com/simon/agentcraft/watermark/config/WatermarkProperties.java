package com.simon.agentcraft.watermark.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 模型水印配置属性
 */
@Data
@Component
@ConfigurationProperties(prefix = "watermark")
public class WatermarkProperties {

    /**
     * 是否启用水印（默认关闭）
     */
    private boolean enabled = false;

    /**
     * 文本水印配置
     */
    private Text text = new Text();

    /**
     * 图片水印配置
     */
    private Image image = new Image();

    /**
     * C2PA 配置
     */
    private C2pa c2pa = new C2pa();

    @Data
    public static class Text {
        /**
         * 零宽空格字符编码
         */
        private String zwsp = "\u200B";

        /**
         * 零宽连接符编码
         */
        private String zwj = "\u200D";

        /**
         * 零宽非连接符编码
         */
        private String zwnj = "\u200C";

        /**
         * 水印强度（0-100）
         */
        private int strength = 50;
    }

    @Data
    public static class Image {
        /**
         * Python 子服务地址
         */
        private String pythonServiceUrl = "http://localhost:5000";

        /**
         * 水印嵌入强度（alpha 值）
         */
        private double alpha = 0.01;

        /**
         * 盲水印 DWT 层级
         */
        private int dwtLevel = 2;
    }

    @Data
    public static class C2pa {
        /**
         * 是否启用 C2PA 签名
         */
        private boolean enabled = false;

        /**
         * 签名证书路径（PKCS#12）
         */
        private String certPath = "";

        /**
         * 证书密码
         */
        private String certPassword = "";

        /**
         * Python 子服务地址
         */
        private String pythonServiceUrl = "http://localhost:5000";
    }
}
