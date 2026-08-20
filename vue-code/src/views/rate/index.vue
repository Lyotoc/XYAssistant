<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { getRateRecords, getRateStats } from '@/api/rate'
import type { RateRecord, RateStats } from '@/api/rate'

// 状态
const loading = ref(false)
const records = ref<RateRecord[]>([])
const stats = ref<RateStats>({ pendingCount: 0 })

// 分页
const currentPage = ref(1)
const pageSize = ref(20)
const total = ref(0)

// 筛选
const statusFilter = ref<number | null>(null)

// 加载评价记录
const loadRecords = async () => {
  loading.value = true
  try {
    const res = await getRateRecords({
      status: statusFilter.value || undefined,
      pageNum: currentPage.value,
      pageSize: pageSize.value
    })
    if (res.code === 200 && res.data) {
      records.value = res.data.list || []
      total.value = res.data.totalCount || 0
    }
  } catch (error) {
    console.error('加载评价记录失败:', error)
  } finally {
    loading.value = false
  }
}

// 加载统计信息
const loadStats = async () => {
  try {
    const res = await getRateStats()
    if (res.code === 200 && res.data) {
      stats.value = res.data
    }
  } catch (error) {
    console.error('加载统计信息失败:', error)
  }
}

// 格式化时间
const formatTime = (timeStr: string) => {
  if (!timeStr) return '-'
  const date = new Date(timeStr)
  return date.toLocaleString('zh-CN')
}

// 获取状态颜色
const getStatusColor = (status: number) => {
  switch (status) {
    case 0: return '#faad14' // 待评价
    case 1: return '#52c41a' // 已发送
    case -1: return '#ff4d4f' // 失败
    default: return '#999'
  }
}

// 筛选状态变化
const handleStatusChange = () => {
  currentPage.value = 1
  loadRecords()
}

// 页面初始化
onMounted(() => {
  loadRecords()
  loadStats()
})
</script>

<template>
  <div class="rate-container">
    <div class="rate-header">
      <h2>自动评价管理</h2>
      <div class="stats">
        <div class="stat-item">
          <span class="stat-label">待评价：</span>
          <span class="stat-value">{{ stats.pendingCount }}</span>
        </div>
      </div>
    </div>
    
    <div class="rate-toolbar">
      <div class="filter-group">
        <label>状态筛选：</label>
        <select v-model="statusFilter" @change="handleStatusChange">
          <option :value="null">全部</option>
          <option :value="0">待评价</option>
          <option :value="1">已发送</option>
          <option :value="-1">失败</option>
        </select>
      </div>
      
      <button class="refresh-btn" @click="loadRecords" :disabled="loading">
        {{ loading ? '加载中...' : '刷新' }}
      </button>
    </div>
    
    <div class="rate-table-container">
      <table class="rate-table">
        <thead>
          <tr>
            <th>订单ID</th>
            <th>买家</th>
            <th>评价内容</th>
            <th>状态</th>
            <th>错误信息</th>
            <th>发送时间</th>
            <th>创建时间</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="loading">
            <td colspan="7" class="loading-cell">加载中...</td>
          </tr>
          <tr v-else-if="records.length === 0">
            <td colspan="7" class="empty-cell">暂无评价记录</td>
          </tr>
          <tr v-for="record in records" :key="record.id">
            <td class="order-id">{{ record.orderId }}</td>
            <td>{{ record.buyerUserId || '-' }}</td>
            <td class="content-cell">{{ record.content || '-' }}</td>
            <td>
              <span 
                class="status-tag"
                :style="{ color: getStatusColor(record.status) }"
              >
                {{ record.statusText }}
              </span>
            </td>
            <td class="error-cell">{{ record.error || '-' }}</td>
            <td>{{ formatTime(record.sentAt) }}</td>
            <td>{{ formatTime(record.createdAt) }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    
    <div class="rate-pagination" v-if="total > pageSize">
      <button 
        :disabled="currentPage <= 1"
        @click="currentPage--; loadRecords()"
      >
        上一页
      </button>
      <span>{{ currentPage }} / {{ Math.ceil(total / pageSize) }}</span>
      <button 
        :disabled="currentPage >= Math.ceil(total / pageSize)"
        @click="currentPage++; loadRecords()"
      >
        下一页
      </button>
    </div>
  </div>
</template>

<style scoped>
.rate-container {
  padding: 20px;
  background: #fff;
  border-radius: 8px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
}

.rate-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
  padding-bottom: 16px;
  border-bottom: 1px solid #e0e0e0;
}

.rate-header h2 {
  margin: 0;
  font-size: 20px;
  color: #333;
}

.stats {
  display: flex;
  gap: 16px;
}

.stat-item {
  display: flex;
  align-items: center;
  gap: 8px;
}

.stat-label {
  font-size: 14px;
  color: #666;
}

.stat-value {
  font-size: 18px;
  font-weight: 600;
  color: #1890ff;
}

.rate-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}

.filter-group {
  display: flex;
  align-items: center;
  gap: 8px;
}

.filter-group label {
  font-size: 14px;
  color: #333;
}

.filter-group select {
  padding: 6px 12px;
  border: 1px solid #d9d9d9;
  border-radius: 4px;
  font-size: 14px;
}

.refresh-btn {
  padding: 8px 16px;
  background: #1890ff;
  color: #fff;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 14px;
}

.refresh-btn:hover:not(:disabled) {
  background: #40a9ff;
}

.refresh-btn:disabled {
  background: #d9d9d9;
  cursor: not-allowed;
}

.rate-table-container {
  overflow-x: auto;
}

.rate-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
}

.rate-table th,
.rate-table td {
  padding: 12px 16px;
  text-align: left;
  border-bottom: 1px solid #f0f0f0;
}

.rate-table th {
  background: #fafafa;
  font-weight: 500;
  color: #333;
}

.rate-table tr:hover {
  background: #f5f5f5;
}

.loading-cell,
.empty-cell {
  text-align: center;
  color: #999;
  padding: 40px 16px;
}

.order-id {
  font-family: monospace;
  font-size: 12px;
}

.content-cell {
  max-width: 200px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.error-cell {
  max-width: 150px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #ff4d4f;
}

.status-tag {
  font-weight: 500;
}

.rate-pagination {
  display: flex;
  justify-content: center;
  align-items: center;
  gap: 16px;
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px solid #f0f0f0;
}

.rate-pagination button {
  padding: 6px 12px;
  background: #fff;
  border: 1px solid #d9d9d9;
  border-radius: 4px;
  cursor: pointer;
}

.rate-pagination button:hover:not(:disabled) {
  border-color: #1890ff;
  color: #1890ff;
}

.rate-pagination button:disabled {
  background: #f5f5f5;
  cursor: not-allowed;
}

.rate-pagination span {
  font-size: 14px;
  color: #666;
}
</style>