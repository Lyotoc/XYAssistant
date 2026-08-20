<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { getMonitorStats } from '@/api/monitor'
import type { MonitorStats } from '@/api/monitor'

const stats = ref<MonitorStats>({ totalTasks: 0, enabledTasks: 0, todayScans: 0, todayNewItems: 0, todayPriceDrops: 0 })

const loadStats = async () => {
  try {
    const res = await getMonitorStats()
    if (res.code === 200 && res.data) stats.value = res.data
  } catch { /* ignore */ }
}

onMounted(loadStats)
</script>

<template>
  <div class="stats-grid">
    <div class="stat-card"><div class="stat-value">{{ stats.totalTasks }}</div><div class="stat-label">总任务</div></div>
    <div class="stat-card"><div class="stat-value">{{ stats.enabledTasks }}</div><div class="stat-label">启用中</div></div>
    <div class="stat-card"><div class="stat-value">{{ stats.todayScans }}</div><div class="stat-label">今日采集</div></div>
    <div class="stat-card"><div class="stat-value new">{{ stats.todayNewItems }}</div><div class="stat-label">新商品</div></div>
    <div class="stat-card"><div class="stat-value drop">{{ stats.todayPriceDrops }}</div><div class="stat-label">降价商品</div></div>
  </div>
</template>

<style scoped>
.stats-grid { display: grid; grid-template-columns: repeat(5, 1fr); gap: 12px; }
.stat-card { background: #fff; border-radius: 8px; padding: 16px; text-align: center; border: 1px solid #e8e8e8; }
.stat-value { font-size: 28px; font-weight: 600; color: #333; }
.stat-value.new { color: #52c41a; }
.stat-value.drop { color: #ff4d4f; }
.stat-label { font-size: 13px; color: #999; margin-top: 4px; }
</style>
