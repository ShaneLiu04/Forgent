package com.simon.agentcraft.k8s;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * K8s 指标导出器
 * <p>使用 Micrometer 暴露自定义指标，供 Prometheus 采集，支撑 HPA 与监控大盘。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class K8sMetricsExporter {

    private final MeterRegistry meterRegistry;

    @Value("${k8s.metrics.replicas:1}")
    private int currentReplicas;

    @Value("${k8s.metrics.queue.length:0}")
    private int initialQueueLength;

    // 当前副本数指标（静态值，由 HPA 读取 K8s API 更新，这里作为补充）
    private AtomicInteger replicasGauge;
    private AtomicInteger queueLength;

    @PostConstruct
    void init() {
        log.info("[K8sMetricsExporter] 初始化 K8s 自定义指标导出器");

        // 当前副本数指标
        replicasGauge = new AtomicInteger(currentReplicas);
        queueLength = new AtomicInteger(initialQueueLength);
        Gauge.builder("agentcraft_scaling_replicas_current", replicasGauge, AtomicInteger::get)
                .description("当前后端 Pod 副本数")
                .tags(Tags.of("app", "agentcraft-backend"))
                .register(meterRegistry);

        // 队列长度指标（用于 Worker 扩缩容监控）
        Gauge.builder("agentcraft_scaling_queue_length", queueLength, AtomicInteger::get)
                .description("消息队列当前堆积长度")
                .tags(Tags.of("queue", "document.parse.queue"))
                .register(meterRegistry);

        // CPU 利用率指标（基于进程级 CPU 负载近似）
        Gauge.builder("agentcraft_scaling_cpu_utilization", this, K8sMetricsExporter::getProcessCpuLoad)
                .description("进程级 CPU 利用率百分比")
                .tags(Tags.of("app", "agentcraft-backend"))
                .register(meterRegistry);

        log.info("[K8sMetricsExporter] 自定义指标注册完成：replicas_current, queue_length, cpu_utilization");
    }

    /**
     * 更新当前副本数（由 HPA 触发事件或外部调用刷新）
     */
    public void setCurrentReplicas(int replicas) {
        if (replicasGauge != null) {
            replicasGauge.set(replicas);
        }
        log.info("[K8sMetricsExporter] 副本数更新: replicas={}", replicas);
    }

    /**
     * 更新队列长度（由 MQ 消费者监听回调）
     */
    public void setQueueLength(int length) {
        if (queueLength != null) {
            queueLength.set(length);
        }
        log.debug("[K8sMetricsExporter] 队列长度更新: length={}", length);
    }

    /**
     * 获取进程级 CPU 负载（近似值，用于辅助监控）
     */
    private double getProcessCpuLoad() {
        try {
            OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
            if (osBean instanceof com.sun.management.OperatingSystemMXBean sunBean) {
                return sunBean.getProcessCpuLoad() * 100.0;
            }
            return 0.0;
        } catch (Exception e) {
            log.warn("[K8sMetricsExporter] 获取 CPU 负载失败: {}", e.getMessage());
            return 0.0;
        }
    }
}
