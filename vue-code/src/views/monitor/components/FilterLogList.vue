<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { getFilterLogList, getTaskList } from '@/api/monitor'
import type { MonitorFilterLog, MonitorTask } from '@/api/monitor'

const logs = ref<MonitorFilterLog[]>([])
const tasks = ref<MonitorTask[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 20
const filterTaskId = ref<number | undefined>(undefined)
const filterPassed = ref<boolean | undefined>(undefined)

const load = async () => {
  try {
    const res = await getFilterLogList({ taskId: filterTaskId.value, passed: filterPassed.value, page: page.value, size: pageSize })
    if (res.code === 200 && res.data) { logs.value = res.data.list || []; total.value = res.data.total || 0 }
  } catch {}
}

const loadTasks = async () => { try { const res = await getTaskList(); if (res.code === 200) tasks.value = res.data?.list || [] } catch {} }
const formatTime = (t?: string) => t ? new Date(t).toLocaleString('zh-CN') : '-'
const totalPages = () => Math.ceil(total.value / pageSize)

onMounted(() => { load(); loadTasks() })
</script>

<template>
  <div class="filter-log-section">
    <div class="filter-row">
      <select v-model.number="filterTaskId" @change="page=1;load()">
        <option :value="undefined">全部任务</option>
        <option v-for="t in tasks" :key="t.id" :value="t.id">{{ t.keyword }}</option>
      </select>
      <select v-model="filterPassed" @change="page=1;load()">
        <option :value="undefined">全部</option>
        <option :value="true">已通过</option>
        <option :value="false">未通过</option>
      </select>
    </div>
    <table class="log-table">
      <thead><tr><th>商品标题</th><th>筛选方式</th><th>结果</th><th>原因</th><th>已通知</th><th>时间</th></tr></thead>
      <tbody>
        <tr v-if="logs.length === 0"><td colspan="6" class="empty-cell">暂无筛选日志</td></tr>
        <tr v-for="log in logs" :key="log.id">
          <td class="title-cell" :title="log.itemTitle">{{ log.itemTitle || '-' }}</td>
          <td>{{ log.filterMode === 1 ? '条件筛选' : 'AI筛选' }}</td>
          <td><span :class="log.passed ? 'passed' : 'failed'">{{ log.passed ? '通过' : '不通过' }}</span></td>
          <td class="reason-cell">{{ log.reason || '-' }}</td>
          <td>{{ log.notified ? '已通知' : '未通知' }}</td>
          <td class="time-cell">{{ formatTime(log.createdAt) }}</td>
        </tr>
      </tbody>
    </table>
    <div class="pagination" v-if="total > pageSize">
      <button :disabled="page <= 1" @click="page--;load()">上一页</button>
      <span>{{ page }} / {{ totalPages() }}</span>
      <button :disabled="page >= totalPages()" @click="page++;load()">下一页</button>
    </div>
  </div>
</template>

<style scoped>
.filter-row { display: flex; gap: 8px; margin-bottom: 12px; }
.filter-row select { padding: 6px 12px; border: 1px solid #d9d9d9; border-radius: 4px; font-size: 13px; }
.log-table { width: 100%; border-collapse: collapse; font-size: 13px; background: #fff; border-radius: 8px; overflow: hidden; box-shadow: 0 1px 4px rgba(0,0,0,0.06); }
.log-table th, .log-table td { padding: 10px 12px; text-align: left; border-bottom: 1px solid #f0f0f0; }
.log-table th { background: #fafafa; font-weight: 500; color: #555; font-size: 12px; }
.title-cell { max-width: 250px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.reason-cell { max-width: 200px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: #999; }
.time-cell { font-size: 12px; color: #999; white-space: nowrap; }
.passed { color: #52c41a; font-weight: 500; }
.failed { color: #ff4d4f; font-weight: 500; }
.empty-cell { text-align: center; padding: 40px; color: #999; }
.pagination { display: flex; justify-content: center; align-items: center; gap: 16px; margin-top: 16px; }
.pagination button { padding: 6px 12px; background: #fff; border: 1px solid #d9d9d9; border-radius: 4px; cursor: pointer; font-size: 13px; }
.pagination button:disabled { background: #f5f5f5; cursor: not-allowed; }
</style>
