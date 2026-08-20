<script setup lang="ts">
import { ref } from 'vue'
import TaskList from './components/TaskList.vue'
import ResultList from './components/ResultList.vue'
import StatsOverview from './components/StatsOverview.vue'
import CategoryManager from './components/CategoryManager.vue'
import FilterLogList from './components/FilterLogList.vue'
import NotifyLogList from './components/NotifyLogList.vue'

const activeTab = ref('tasks')
const tabs = [
  { key: 'tasks', label: '监控任务' },
  { key: 'results', label: '监控结果' },
  { key: 'filter-logs', label: '筛选日志' },
  { key: 'notify-logs', label: '通知日志' },
  { key: 'categories', label: '分类管理' },
]
</script>

<template>
  <div class="monitor-page">
    <StatsOverview />
    <div class="tab-bar">
      <button v-for="tab in tabs" :key="tab.key" :class="['tab-btn', { active: activeTab === tab.key }]" @click="activeTab = tab.key">{{ tab.label }}</button>
    </div>
    <div class="tab-content">
      <TaskList v-if="activeTab === 'tasks'" />
      <ResultList v-else-if="activeTab === 'results'" />
      <FilterLogList v-else-if="activeTab === 'filter-logs'" />
      <NotifyLogList v-else-if="activeTab === 'notify-logs'" />
      <CategoryManager v-else-if="activeTab === 'categories'" />
    </div>
  </div>
</template>

<style scoped>
.monitor-page { padding: 16px; }
.tab-bar { display: flex; gap: 4px; margin: 16px 0; background: #f5f5f5; padding: 4px; border-radius: 8px; }
.tab-btn { flex: 1; padding: 8px 16px; border: none; background: transparent; border-radius: 6px; cursor: pointer; font-size: 14px; color: #666; transition: all 0.2s; }
.tab-btn.active { background: #fff; color: #1890ff; font-weight: 500; box-shadow: 0 1px 4px rgba(0,0,0,0.1); }
.tab-btn:hover { color: #1890ff; }
.tab-content { min-height: 400px; }
</style>
