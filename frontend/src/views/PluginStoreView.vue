<template>
  <div class="plugin-store">
    <h1>插件商店</h1>
    <p class="desc">管理和安装 Forgent 扩展插件</p>

    <el-row :gutter="20">
      <el-col :span="24">
        <el-card>
          <template #header>
            <div class="card-header">
              <span>已安装插件</span>
              <el-button type="primary" @click="refreshList">刷新</el-button>
            </div>
          </template>
          <el-table :data="pluginList" v-loading="loading" style="width: 100%">
            <el-table-column prop="name" label="插件名称" width="180" />
            <el-table-column prop="version" label="版本" width="100" />
            <el-table-column prop="type" label="类型" width="120" />
            <el-table-column prop="status" label="状态" width="100">
              <template #default="scope">
                <el-tag :type="statusType(scope.row.status)">{{ scope.row.status }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="loadTime" label="加载时间" />
            <el-table-column prop="executeCount" label="执行次数" width="100" />
            <el-table-column prop="errorCount" label="错误次数" width="100" />
            <el-table-column label="操作" width="200">
              <template #default="scope">
                <el-button size="small" @click="executePlugin(scope.row.name)">执行</el-button>
                <el-button size="small" type="danger" @click="uninstallPlugin(scope.row.name)">卸载</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="20" style="margin-top: 20px">
      <el-col :span="24">
        <el-card>
          <template #header>
            <div class="card-header">
              <span>上传插件</span>
            </div>
          </template>
          <el-upload
            drag
            action="/api/admin/plugins/upload"
            :headers="uploadHeaders"
            :on-success="onUploadSuccess"
            :on-error="onUploadError"
            accept=".jar"
          >
            <el-icon class="el-icon--upload"><upload-filled /></el-icon>
            <div class="el-upload__text">
              拖拽文件到此处或 <em>点击上传</em>
            </div>
            <template #tip>
              <div class="el-upload__tip">
                仅支持 .jar 插件包，每个插件需实现 PluginInterface
              </div>
            </template>
          </el-upload>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { UploadFilled } from '@element-plus/icons-vue';

interface PluginItem {
  name: string;
  version: string;
  type: string;
  status: string;
  loadTime: string;
  executeCount: number;
  errorCount: number;
}

const pluginList = ref<PluginItem[]>([]);
const loading = ref(false);

// 认证由 HttpOnly Cookie 自动携带
const uploadHeaders = {};

function statusType(status: string) {
  switch (status) {
    case 'LOADED': return 'success';
    case 'RUNNING': return 'warning';
    case 'ERROR': return 'danger';
    case 'RESTARTING': return 'info';
    default: return 'info';
  }
}

async function refreshList() {
  loading.value = true;
  try {
    const res = await fetch('/api/admin/plugins', { credentials: 'same-origin' });
    const data = await res.json();
    if (data.code === 200) {
      pluginList.value = (data.data || []).map((p: any) => ({
        name: p.name,
        version: p.version,
        type: p.type,
        status: p.status,
        loadTime: p.loadTime ? new Date(p.loadTime).toLocaleString() : '-',
        executeCount: p.executeCount || 0,
        errorCount: p.errorCount || 0
      }));
    } else {
      ElMessage.error(data.message || '加载失败');
    }
  } catch (e) {
    ElMessage.error('网络请求失败');
  } finally {
    loading.value = false;
  }
}

async function executePlugin(name: string) {
  try {
    const res = await fetch(`/api/admin/plugins/${name}/execute`, {
      method: 'POST',
      credentials: 'same-origin',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ test: true })
    });
    const data = await res.json();
    if (data.code === 200) {
      ElMessage.success(`插件 ${name} 执行成功`);
    } else {
      ElMessage.error(data.message || '执行失败');
    }
  } catch (e) {
    ElMessage.error('执行请求失败');
  }
}

async function uninstallPlugin(name: string) {
  try {
    await ElMessageBox.confirm('确认卸载该插件?', '提示', { type: 'warning' });
    const res = await fetch(`/api/admin/plugins/${name}`, {
      method: 'DELETE',
      credentials: 'same-origin'
    });
    const data = await res.json();
    if (data.code === 200) {
      ElMessage.success('卸载成功');
      refreshList();
    } else {
      ElMessage.error(data.message || '卸载失败');
    }
  } catch (e) {
    // 取消操作
  }
}

function onUploadSuccess() {
  ElMessage.success('插件上传并加载成功');
  refreshList();
}

function onUploadError(err: any) {
  ElMessage.error('上传失败: ' + (err?.message || '未知错误'));
}

onMounted(() => {
  refreshList();
});
</script>

<style scoped>
.plugin-store {
  padding: 20px;
}
.desc {
  color: #666;
  margin-bottom: 20px;
}
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
</style>
