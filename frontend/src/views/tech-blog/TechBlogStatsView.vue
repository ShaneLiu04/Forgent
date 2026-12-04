<template>
  <div class="page-container">
    <FluidBackground />
    <div class="content-wrapper">
      <h1 class="gradient-text page-title">标签统计</h1>

      <LiquidCard variant="thick">
        <div ref="chartRef" class="chart" />
        <el-table :data="stats" style="width: 100%; margin-top: 1rem">
          <el-table-column prop="tag" label="标签" />
          <el-table-column prop="count" label="数量" />
          <el-table-column prop="percentage" label="占比 %" />
        </el-table>
      </LiquidCard>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import FluidBackground from '@/components/liquid/FluidBackground.vue'
import LiquidCard from '@/components/liquid/LiquidCard.vue'
import { techBlogApi, type TagStats } from '@/api/techBlog'

const chartRef = ref<HTMLElement | null>(null)
const stats = ref<TagStats[]>([])

const loadStats = async () => {
  try {
    const res = await techBlogApi.getTagStats()
    stats.value = res.tagDistribution
    renderChart(res.tagDistribution)
  } catch (e: any) {
    ElMessage.error(e.message || '加载失败')
  }
}

const renderChart = (data: TagStats[]) => {
  if (!chartRef.value) return
  const chart = echarts.init(chartRef.value)
  chart.setOption({
    tooltip: { trigger: 'item' },
    legend: { top: '5%', left: 'center', textStyle: { color: '#fff' } },
    series: [
      {
        name: '标签分布',
        type: 'pie',
        radius: ['40%', '70%'],
        avoidLabelOverlap: false,
        itemStyle: { borderRadius: 10, borderColor: '#0c0c0e', borderWidth: 2 },
        label: { show: false },
        emphasis: { label: { show: true, fontSize: 16, fontWeight: 'bold', color: '#fff' } },
        data: data.map((item) => ({ value: item.count, name: item.tag })),
      },
    ],
  })
}

onMounted(loadStats)
</script>

<style scoped>
.content-wrapper {
  position: relative;
  z-index: 1;
  max-width: 1000px;
  margin: 0 auto;
  padding: 2rem;
}
.page-title {
  font-size: 2rem;
  margin-bottom: 1.5rem;
}
.chart {
  width: 100%;
  height: 400px;
}
</style>
