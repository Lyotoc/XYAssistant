<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { getTaskList, toggleTask, deleteTask, getCategoryList } from '@/api/monitor'
import type { MonitorTask, MonitorCategory } from '@/api/monitor'
import TaskEditDialog from './TaskEditDialog.vue'

const tasks = ref<MonitorTask[]>([])
const categories = ref<MonitorCategory[]>([])
const showEdit = ref(false)
const editingTask = ref<MonitorTask | null>(null)
const filterCategory = ref<number | undefined>(undefined)

const loadTasks = async () => {
  try {
    const res = await getTaskList({ categoryId: filterCategory.value })
    if (res.code === 200 && res.data) tasks.value = res.data.list || []
  } catch { /* ignore */ }
}

const loadCategories = async () => {
  try {
    const res = await getCategoryList()
    if (res.code === 200 && res.data) categories.value = res.data as any
  } catch { /* ignore */ }
}

const openCreate = () => { editingTask.value = null; showEdit.value = true }
const openEdit = (task: MonitorTask) => { editingTask.value = task; showEdit.value = true }

const handleToggle = async (task: MonitorTask) => {
  try { await toggleTask(task.id, task.enabled !== 1); loadTasks() } catch { /* ignore */ }
}

const handleDelete = async (id: number) => {
  if (!confirm('确定删除此任务？')) return
  try { await deleteTask(id); loadTasks() } catch { /* ignore */ }
}

const handleSaved = () => { showEdit.value = false; loadTasks() }
const formatTime = (t?: string) => t ? new Date(t).toLocaleString('zh-CN') : '-'

onMounted(() => { loadTasks(); loadCategories() })
</script>

<template>
  <div class="task-section">
    <div class="section-header">
      <div class="filter-row">
        <select v-model="filterCategory" @change="loadTasks">
          <option :value="undefined">全部分类</option>
          <option v-for="c in categories" :key="c.id" :value="c.id">{{ c.name }}</option>
        </select>
      </div>
      <button class="add-btn" @click="openCreate">+ 新建任务</button>
    </div>

    <table class="task-table">
      <thead><tr><th>关键词</th><th>间隔</th><th>筛选方式</th><th>分类</th><th>状态</th><th>上次执行</th><th>操作</th></tr></thead>
      <tbody>
        <tr v-if="tasks.length === 0"><td colspan="7" class="empty-cell">暂无监控任务</td></tr>
        <tr v-for="task in tasks" :key="task.id" :title="task.lastError || ''">
          <td class="keyword-cell">{{ task.keyword }}</td>
          <td>{{ task.intervalMinutes }}分钟</td>
          <td>{{ task.filterMode === 1 ? '条件筛选' : task.filterMode === 2 ? 'AI筛选' : '无' }}</td>
          <td>{{ task.categoryName || '-' }}</td>
          <td><span :class="['status-badge', task.enabled ? 'enabled' : 'disabled']">{{ task.enabled ? '启用' : '停用' }}</span></td>
          <td class="time-cell">{{ formatTime(task.lastRunAt) }}</td>
          <td class="action-cell">
            <label class="switch">
              <input type="checkbox" :checked="task.enabled === 1" @change="handleToggle(task)" />
              <span class="slider"></span>
            </label>
            <button class="action-btn edit" @click="openEdit(task)">编辑</button>
            <button class="action-btn delete" @click="handleDelete(task.id)">删除</button>
          </td>
        </tr>
      </tbody>
    </table>

    <TaskEditDialog v-if="showEdit" :task="editingTask" :categories="categories" @close="showEdit = false" @saved="handleSaved" />
  </div>
</template>

<style scoped>
.section-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.filter-row select { padding: 6px 12px; border: 1px solid #d9d9d9; border-radius: 4px; font-size: 13px; }
.add-btn { padding: 6px 16px; background: #1890ff; color: #fff; border: none; border-radius: 4px; cursor: pointer; font-size: 13px; }
.add-btn:hover { background: #40a9ff; }
.task-table { width: 100%; border-collapse: collapse; font-size: 13px; background: #fff; border-radius: 8px; overflow: hidden; box-shadow: 0 1px 4px rgba(0,0,0,0.06); }
.task-table th, .task-table td { padding: 10px 12px; text-align: left; border-bottom: 1px solid #f0f0f0; }
.task-table th { background: #fafafa; font-weight: 500; color: #555; font-size: 12px; }
.task-table tr:hover { background: #f9f9f9; }
.keyword-cell { font-weight: 500; color: #333; max-width: 200px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.time-cell { color: #999; font-size: 12px; white-space: nowrap; }
.status-badge { font-size: 12px; padding: 2px 8px; border-radius: 10px; }
.status-badge.enabled { background: #e6f7ff; color: #1890ff; }
.status-badge.disabled { background: #f5f5f5; color: #999; }
.action-cell { display: flex; align-items: center; gap: 6px; }
.action-btn { padding: 3px 8px; font-size: 12px; border: 1px solid #d9d9d9; border-radius: 4px; background: #fff; cursor: pointer; }
.action-btn.edit:hover { border-color: #1890ff; color: #1890ff; }
.action-btn.delete:hover { border-color: #ff4d4f; color: #ff4d4f; }
.empty-cell { text-align: center; padding: 40px; color: #999; }
.switch { position: relative; display: inline-block; width: 36px; height: 20px; }
.switch input { opacity: 0; width: 0; height: 0; }
.slider { position: absolute; cursor: pointer; top: 0; left: 0; right: 0; bottom: 0; background: #ccc; border-radius: 20px; transition: 0.3s; }
.slider:before { position: absolute; content: ''; height: 14px; width: 14px; left: 3px; bottom: 3px; background: #fff; border-radius: 50%; transition: 0.3s; }
input:checked + .slider { background: #1890ff; }
input:checked + .slider:before { transform: translateX(16px); }
</style>
