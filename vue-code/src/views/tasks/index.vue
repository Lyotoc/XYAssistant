<script setup lang="ts">
import { inject, defineComponent, h, onMounted, onUnmounted, ref } from 'vue'
import { useTasks } from './useTasks'
import './tasks.css'
import '@/styles/header-selectors.css'

import IconRefresh from '@/components/icons/IconRefresh.vue'
import IconDelete from '@/components/icons/IconTrash.vue'
import IconEmpty from '@/components/icons/IconEmpty.vue'

const {
  loading,
  tasks,
  total,
  page,
  pageSize,
  filterType,
  filterStatus,
  totalPages,
  statusText,
  statusClass,
  taskTypeText,
  formatTime,
  fetchTasks,
  handlePageChange,
  handleFilterChange,
  handleDelete,
  handleRefresh
} = useTasks()

const isMobile = ref(false)
const checkMobile = () => { isMobile.value = window.innerWidth <= 768 }
onMounted(() => {
  checkMobile()
  window.addEventListener('resize', checkMobile)
})
onUnmounted(() => {
  window.removeEventListener('resize', checkMobile)
})

const setHeaderContent = inject<(content: any) => void>('setHeaderContent')

const HeaderSelectors = defineComponent({
  setup() {
    return () => h('div', { class: 'header-selectors' }, [
      h('div', { class: 'header-select-wrap' }, [
        h('select', {
          class: 'header-select',
          value: filterType.value,
          onChange: (e: Event) => {
            filterType.value = (e.target as HTMLSelectElement).value
            handleFilterChange()
          }
        }, [
          h('option', { value: '' }, '全部类型'),
          h('option', { value: 'publish_draft' }, '草稿发布'),
          h('option', { value: 'publish_opportunity' }, '商机发布')
        ])
      ]),
      h('div', { class: 'header-select-wrap' }, [
        h('select', {
          class: 'header-select',
          value: filterStatus.value,
          onChange: (e: Event) => {
            filterStatus.value = (e.target as HTMLSelectElement).value
            handleFilterChange()
          }
        }, [
          h('option', { value: '' }, '全部状态'),
          h('option', { value: 'running' }, '运行中'),
          h('option', { value: 'completed' }, '已完成'),
          h('option', { value: 'failed' }, '失败'),
          h('option', { value: 'pending' }, '等待中')
        ])
      ])
    ])
  }
})

onMounted(() => {
  if (setHeaderContent) {
    setHeaderContent(HeaderSelectors)
  }
})
</script>

<template>
  <div class="tasks-page">
    <div v-if="!isMobile" class="page-header">
      <h2>任务管理</h2>
      <div class="header-actions">
        <span class="task-count">共 {{ total }} 个任务</span>
        <button class="btn btn-icon" @click="handleRefresh" :disabled="loading" title="刷新">
          <IconRefresh />
        </button>
      </div>
    </div>

    <div class="tasks-body">
      <div v-if="loading" class="loading-state">
        <div class="spinner"></div>
        <span>加载中...</span>
      </div>

      <div v-else-if="tasks.length === 0" class="empty-state">
        <IconEmpty />
        <span>暂无任务</span>
      </div>

      <div v-else class="task-list">
        <div v-for="task in tasks" :key="task.id" class="task-card">
          <div class="task-main">
            <div class="task-title-row">
              <span class="task-name">{{ task.taskName }}</span>
              <span :class="['task-status-badge', statusClass(task.status)]">
                {{ statusText(task.status) }}
              </span>
              <span class="task-type-tag">{{ taskTypeText(task.taskType) }}</span>
            </div>
            <div class="task-meta">
              <span class="meta-item">{{ formatTime(task.createdTime) }}</span>
              <span v-if="!isMobile && task.updatedTime !== task.createdTime" class="meta-item">
                更新: {{ formatTime(task.updatedTime) }}
              </span>
            </div>

            <div class="task-progress">
              <div class="progress-bar-wrap">
                <div
                  class="progress-bar"
                  :class="{ 'has-failed': task.failedCount > 0 }"
                  :style="{
                    width: task.total > 0 ? ((task.successCount + task.failedCount) / task.total * 100) + '%' : '0%'
                  }"
                ></div>
              </div>
              <div class="progress-stats">
                <span class="stat success">✓ {{ task.successCount }}</span>
                <span v-if="task.failedCount > 0" class="stat failed">✗ {{ task.failedCount }}</span>
                <span class="stat pending">待 {{ task.pendingCount || 0 }}</span>
                <span class="stat total">/ {{ task.total }}</span>
              </div>
            </div>

            <div v-if="task.errorMessage" class="task-error">
              错误: {{ task.errorMessage }}
            </div>
          </div>

          <div v-if="!isMobile" class="task-actions">
            <button class="btn btn-icon btn-danger" @click="handleDelete(task.id)" title="删除">
              <IconDelete />
            </button>
          </div>
        </div>
      </div>
    </div>

    <div v-if="totalPages > 1" class="pagination">
      <button
        :disabled="page <= 1"
        @click="handlePageChange(page - 1)"
        class="btn btn-page"
      >
        ← 上一页
      </button>
      <span class="page-info">{{ page }} / {{ totalPages }}</span>
      <button
        :disabled="page >= totalPages"
        @click="handlePageChange(page + 1)"
        class="btn btn-page"
      >
        下一页 →
      </button>
    </div>
  </div>
</template>
