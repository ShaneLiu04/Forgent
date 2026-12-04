<template>
  <div class="page-container">
    <FluidBackground />
    <div class="content-wrapper">
      <h1 class="gradient-text page-title">文章管理</h1>

      <LiquidCard class="filter-card" variant="thin">
        <el-form :model="query" inline>
          <el-form-item label="来源">
            <el-select v-model="query.sourceId" clearable placeholder="全部">
              <el-option label="Anthropic" :value="1" />
              <el-option label="OpenAI" :value="2" />
              <el-option label="Google DeepMind" :value="3" />
              <el-option label="Meta AI" :value="4" />
            </el-select>
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="query.status" clearable placeholder="全部">
              <el-option label="已完成" value="completed" />
              <el-option label="部分完成" value="partial" />
              <el-option label="失败" value="failed" />
            </el-select>
          </el-form-item>
          <el-form-item label="标签">
            <el-select
              v-model="query.tags"
              multiple
              collapse-tags
              clearable
              placeholder="选择标签"
              style="min-width: 180px"
            >
              <el-option v-for="tag in availableTags" :key="tag" :label="tag" :value="tag" />
            </el-select>
          </el-form-item>
          <el-form-item label="排序">
            <el-select v-model="sortValue" placeholder="排序方式" @change="onSortChange" style="width: 180px">
              <el-option label="最新发布" value="publishDate_desc" />
              <el-option label="最早发布" value="publishDate_asc" />
              <el-option label="阅读时长（短→长）" value="readingTimeMinutes_asc" />
              <el-option label="阅读时长（长→短）" value="readingTimeMinutes_desc" />
              <el-option label="标题（A→Z）" value="titleZh_asc" />
              <el-option label="标题（Z→A）" value="titleZh_desc" />
            </el-select>
          </el-form-item>
          <el-form-item label="关键词">
            <el-input v-model="query.keyword" placeholder="标题/摘要" clearable />
          </el-form-item>
          <el-form-item>
            <LiquidButton type="primary" @click="loadArticles">查询</LiquidButton>
          </el-form-item>
        </el-form>
      </LiquidCard>

      <LiquidCard variant="thick">
        <el-table :data="articles" style="width: 100%">
          <el-table-column prop="titleZh" label="标题" min-width="200">
            <template #default="{ row }">
              <el-link type="primary" @click="openDetail(row)">{{ row.titleZh || row.titleEn }}</el-link>
            </template>
          </el-table-column>
          <el-table-column prop="sourceDisplayName" label="来源" width="120" />
          <el-table-column prop="author" label="作者" width="120" />
          <el-table-column prop="publishDate" label="发布日期" width="120" />
          <el-table-column prop="readingTimeMinutes" label="阅读时长" width="100" />
          <el-table-column prop="status" label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="row.status === 'completed' ? 'success' : row.status === 'failed' ? 'danger' : 'warning'">
                {{ row.status }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="标签" min-width="150">
            <template #default="{ row }">
              <el-tag v-for="tag in row.tags" :key="tag" size="small" class="tag-item">{{ tag }}</el-tag>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination
          v-model:current-page="query.page"
          v-model:page-size="query.size"
          :total="total"
          layout="total, prev, pager, next"
          class="pagination"
          @change="loadArticles"
        />
      </LiquidCard>

      <el-dialog v-model="detailVisible" title="文章详情" width="70%">
        <article v-if="currentArticle" class="article-detail">
          <h2>{{ currentArticle.titleZh || currentArticle.titleEn }}</h2>
          <div class="article-meta">
            {{ currentArticle.sourceDisplayName }} · {{ currentArticle.author }} · {{ currentArticle.publishDate }}
          </div>
          <div class="article-tags">
            <el-tag v-for="tag in currentArticle.tags" :key="tag" size="small">{{ tag }}</el-tag>
          </div>
          <div class="article-content" v-html="renderMarkdown(currentArticle.contentZh)" />
        </article>
      </el-dialog>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import FluidBackground from '@/components/liquid/FluidBackground.vue'
import LiquidCard from '@/components/liquid/LiquidCard.vue'
import LiquidButton from '@/components/liquid/LiquidButton.vue'
import { techBlogApi, type Article, type ArticleDetail } from '@/api/techBlog'
import { marked } from 'marked'
import DOMPurify from 'dompurify'

const query = reactive({
  sourceId: undefined as number | undefined,
  status: '',
  keyword: '',
  tags: [] as string[],
  sortField: 'publishDate',
  sortOrder: 'desc' as 'asc' | 'desc',
  page: 1,
  size: 20,
})

const sortValue = ref('publishDate_desc')
const availableTags = ref<string[]>([])
const articles = ref<Article[]>([])
const total = ref(0)
const detailVisible = ref(false)
const currentArticle = ref<ArticleDetail | null>(null)

const onSortChange = (val: string) => {
  const [field = 'publishDate', order = 'desc'] = val.split('_')
  query.sortField = field
  query.sortOrder = order as 'asc' | 'desc'
}

const loadArticles = async () => {
  try {
    const res = await techBlogApi.getArticles({
      sourceId: query.sourceId,
      status: query.status || undefined,
      keyword: query.keyword || undefined,
      tags: query.tags.length > 0 ? query.tags : undefined,
      sortField: query.sortField,
      sortOrder: query.sortOrder,
      page: query.page,
      size: query.size,
    })
    articles.value = res.records
    total.value = res.total
  } catch (e: any) {
    ElMessage.error(e.message || '加载失败')
  }
}

const loadTags = async () => {
  try {
    const res = await techBlogApi.getTagStats(query.sourceId)
    availableTags.value = res.tagDistribution.map((t) => t.tag)
  } catch (e: any) {
    // 标签加载失败不影响主列表
    console.warn('标签加载失败', e)
  }
}

const openDetail = async (row: Article) => {
  try {
    const detail = await techBlogApi.getArticle(row.id)
    currentArticle.value = detail
    detailVisible.value = true
  } catch (e: any) {
    ElMessage.error(e.message || '加载详情失败')
  }
}

const renderMarkdown = (md: string) => {
  return DOMPurify.sanitize(marked.parse(md || '') as string)
}

onMounted(async () => {
  await loadTags()
  await loadArticles()
})
</script>

<style scoped>
.content-wrapper {
  position: relative;
  z-index: 1;
  max-width: 1200px;
  margin: 0 auto;
  padding: 2rem;
}
.page-title {
  font-size: 2rem;
  margin-bottom: 1.5rem;
}
.filter-card {
  margin-bottom: 1rem;
}
.pagination {
  margin-top: 1rem;
  justify-content: flex-end;
}
.tag-item {
  margin-right: 0.4rem;
}
.article-detail h2 {
  margin-top: 0;
}
.article-meta {
  color: var(--text-secondary);
  margin-bottom: 0.5rem;
}
.article-tags {
  margin-bottom: 1rem;
}
.article-content {
  line-height: 1.8;
}
</style>
