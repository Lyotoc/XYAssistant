import { request } from '@/utils/request'

export interface AsyncTaskItem {
  id: number
  taskId: string
  taskType: string
  taskName: string
  accountId: number | null
  total: number
  successCount: number
  failedCount: number
  pendingCount: number
  status: string
  resultData: string
  errorMessage: string
  createdTime: string
  updatedTime: string
}

export interface TaskListResponse {
  list: AsyncTaskItem[]
  total: number
  pageNum: number
  pageSize: number
}

export function getTaskList(taskType?: string, status?: string, pageNum = 1, pageSize = 20) {
  return request<TaskListResponse>({
    url: '/tasks/list',
    method: 'GET',
    params: { taskType, status, pageNum, pageSize }
  })
}

export function getTask(taskId: string) {
  return request<AsyncTaskItem>({
    url: `/tasks/${taskId}`,
    method: 'GET'
  })
}

export function deleteTask(id: number) {
  return request<void>({
    url: `/tasks/${id}`,
    method: 'DELETE'
  })
}
