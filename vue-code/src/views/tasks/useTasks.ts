import { ref, computed, onMounted, onUnmounted } from 'vue'
import { getTaskList, deleteTask, type AsyncTaskItem } from '@/api/tasks'

export function useTasks() {
  const loading = ref(false)
  const tasks = ref<AsyncTaskItem[]>([])
  const total = ref(0)
  const page = ref(1)
  const pageSize = ref(20)
  const filterType = ref('')
  const filterStatus = ref('')

  const totalPages = computed(() => Math.ceil(total.value / pageSize.value))

  const statusText = (s: string) => {
    const map: Record<string, string> = {
      running: '运行中', completed: '已完成', failed: '失败', interrupted: '已中断', pending: '等待中'
    }
    return map[s] || s
  }

  const statusClass = (s: string) => {
    const map: Record<string, string> = {
      running: 'status-running', completed: 'status-completed', failed: 'status-failed',
      interrupted: 'status-failed', pending: 'status-pending'
    }
    return map[s] || ''
  }

  const taskTypeText = (t: string) => {
    const map: Record<string, string> = {
      publish_draft: '草稿发布', publish_opportunity: '商机发布',
      batch_publish: '批量商品发布', batch_publish_draft: '批量草稿发布'
    }
    return map[t] || t
  }

  const formatTime = (t: string) => {
    if (!t) return '-'
    return t.replace('T', ' ').substring(0, 19)
  }

  async function fetchTasks() {
    loading.value = true
    try {
      const res = await getTaskList(
        filterType.value || undefined,
        filterStatus.value || undefined,
        page.value,
        pageSize.value
      )
      tasks.value = res.data?.list || []
      total.value = res.data?.total || 0
    } catch (e) {
      console.error('获取任务列表失败', e)
    } finally {
      loading.value = false
    }
  }

  function handlePageChange(p: number) {
    page.value = p
    fetchTasks()
  }

  function handleFilterChange() {
    page.value = 1
    fetchTasks()
  }

  async function handleDelete(id: number) {
    await deleteTask(id)
    fetchTasks()
  }

  function handleRefresh() {
    fetchTasks()
  }

  onMounted(() => {
    fetchTasks()
  })

  return {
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
  }
}
