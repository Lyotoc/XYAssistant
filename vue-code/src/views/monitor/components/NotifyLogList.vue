<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { getNotificationLogs } from '@/api/notification'

const logs = ref<any[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 20

const load = async () => {
  try {
    const res = await getNotificationLogs({ eventType: 'monitor_alert', pageNum: page.value, pageSize: pageSize })
    if (res.code === 200 && res.data) { logs.value = res.data.list || []; total.value = res.data.totalCount || 0 }
  } catch {}
}

const formatTime = (t?: string) => t ? new Date(t).toLocaleString('zh-CN') : '-'
const getStatusColor = (status: number) => {
  switch (status) { case 0: return '#faad14'; case 1: return '#52c41a'; case -1: return '#ff4d4f'; default: return '#999' }
}
const getStatusText = (status: number) => {
  switch (status) { case 0: return '待发送'; case 1: return '已发送'; case -1: return '失败'; default: return '未知' }
}
const totalPages = () => Math.ceil(total.value / pageSize)

onMounted(load)
</script>

<template>
  <div class="notify-log-section">
    <table class="log-table">
      <thead><tr><th>标题</th><th>内容</th><th>状态</th><th>错误</th><th>发送时间</th></tr></thead>
      <tbody>
        <tr v-if="logs.length === 0"><td colspan="5" class="empty-cell">暂无通知日志</td></tr>
        <tr v-for="log in logs" :key="log.id">
          <td>{{ log.title || '-' }}</td>
          <td class="content-cell">{{ log.content || '-' }}</td>
          <td><span :style="{ color: getStatusColor(log.status) }">{{ getStatusText(log.status) }}</span></td>
          <td class="error-cell">{{ log.error || '-' }}</td>
          <td class="time-cell">{{ formatTime(log.sentAt) }}</td>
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
.log-table { width: 100%; border-collapse: collapse; font-size: 13px; background: #fff; border-radius: 8px; overflow: hidden; box-shadow: 0 1px 4px rgba(0,0,0,0.06); }
.log-table th, .log-table td { padding: 10px 12px; text-align: left; border-bottom: 1px solid #f0f0f0; }
.log-table th { background: #fafafa; font-weight: 500; color: #555; font-size: 12px; }
.content-cell { max-width: 250px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.error-cell { max-width: 150px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: #ff4d4f; }
.time-cell { font-size: 12px; color: #999; white-space: nowrap; }
.empty-cell { text-align: center; padding: 40px; color: #999; }
.pagination { display: flex; justify-content: center; align-items: center; gap: 16px; margin-top: 16px; }
.pagination button { padding: 6px 12px; background: #fff; border: 1px solid #d9d9d9; border-radius: 4px; cursor: pointer; font-size: 13px; }
.pagination button:disabled { background: #f5f5f5; cursor: not-allowed; }
</style>
