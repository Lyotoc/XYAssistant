import { request } from '@/utils/request';

export interface MonitorTaskForm {
  id?: number;
  accountId: number;
  keyword: string;
  priceMin?: number;
  priceMax?: number;
  publishDays?: number;
  intervalMinutes?: number;
  enabled?: number;
  categoryId?: number;
  fallbackAccountId?: number;
  useProxy?: number;
  proxyUrl?: string;
  filterMode: number;
  filterPriceMin?: number;
  filterPriceMax?: number;
  filterKeywordsInclude?: string;
  filterKeywordsExclude?: string;
  filterMinSellerCredit?: number;
  filterLocationPref?: string;
  aiFilterPrompt?: string;
  notifyEnabled?: number;
  notifyOnNew?: number;
  notifyOnPriceDrop?: number;
  notifyChannelIds?: string;
}

export interface MonitorTask {
  id: number;
  accountId: number;
  keyword: string;
  priceMin?: number;
  priceMax?: number;
  publishDays?: number;
  intervalMinutes: number;
  enabled: number;
  categoryId?: number;
  categoryName?: string;
  filterMode: number;
  filterPriceMin?: number;
  filterPriceMax?: number;
  filterKeywordsInclude?: string;
  filterKeywordsExclude?: string;
  filterMinSellerCredit?: number;
  filterLocationPref?: string;
  aiFilterPrompt?: string;
  notifyEnabled: number;
  notifyOnNew: number;
  notifyOnPriceDrop: number;
  notifyChannelIds?: string;
  lastRunAt?: string;
  lastError?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface MonitorItem {
  id: number;
  taskId: number;
  itemId: string;
  title: string;
  price: number;
  lastPrice?: number;
  priceChanged: number;
  sellerId?: string;
  sellerName?: string;
  sellerCredit?: number;
  imageUrl?: string;
  itemUrl?: string;
  publishTime?: string;
  firstSeenAt?: string;
  lastSeenAt?: string;
  processed: number;
  filterPassed?: number;
  filterReason?: string;
}

export interface MonitorResultListResponse {
  records: MonitorItem[];
  total: number;
  page: number;
  size: number;
}

export interface MonitorCategory {
  id: number;
  name: string;
  sortOrder: number;
}

export interface MonitorStats {
  totalTasks: number;
  enabledTasks: number;
  todayScans: number;
  todayNewItems: number;
  todayPriceDrops: number;
}

export interface MonitorFilterLog {
  id: number;
  taskId: number;
  itemId: string;
  itemTitle: string;
  filterMode: number;
  passed: number;
  reason: string;
  notified: number;
  createdAt: string;
}

export interface MonitorFilterLogListResponse {
  list: MonitorFilterLog[];
  total: number;
  page: number;
  size: number;
}

export interface MonitorExecutionLog {
  id: number;
  taskId: number;
  accountId?: number;
  status: string;
  itemsFound: number;
  itemsNew: number;
  itemsUpdated: number;
  durationMs?: number;
  error?: string;
  startedAt?: string;
  finishedAt?: string;
  createdAt?: string;
}

export interface PriceHistory {
  id: number;
  oldPrice: number;
  newPrice: number;
  recordedAt: string;
}

export function saveTask(data: MonitorTaskForm) {
  return request<{id: number}>({ url: '/monitor/task/save', method: 'POST', data });
}
export function deleteTask(id: number) {
  return request<boolean>({ url: `/monitor/task/${id}`, method: 'DELETE' });
}
export function getTaskList(params?: { categoryId?: number; enabled?: boolean; page?: number; size?: number }) {
  return request<{list: MonitorTask[]; total: number}>({ url: '/monitor/task/list', method: 'GET', params });
}
export function getTask(id: number) {
  return request<MonitorTask>({ url: `/monitor/task/${id}`, method: 'GET' });
}
export function toggleTask(id: number, enabled: boolean) {
  return request<boolean>({ url: `/monitor/task/${id}/toggle`, method: 'POST', params: { enabled } });
}
export function getResultList(params: { taskId?: number; categoryId?: number; processed?: boolean; priceDropped?: boolean; page?: number; size?: number }) {
  return request<MonitorResultListResponse>({ url: '/monitor/result/list', method: 'GET', params });
}
export function markProcessed(id: number) {
  return request<void>({ url: `/monitor/result/${id}/processed`, method: 'POST' });
}
export function batchMarkProcessed(ids: number[]) {
  return request<void>({ url: '/monitor/result/batch-processed', method: 'POST', data: { ids } });
}
export function getPriceTrend(itemId: string) {
  return request<PriceHistory[]>({ url: `/monitor/result/price-trend/${itemId}`, method: 'GET' });
}
export function saveCategory(data: { id?: number; name: string; sortOrder?: number }) {
  return request<number>({ url: '/monitor/category/save', method: 'POST', data });
}
export function deleteCategory(id: number) {
  return request<boolean>({ url: `/monitor/category/${id}`, method: 'DELETE' });
}
export function getCategoryList() {
  return request<MonitorCategory[]>({ url: '/monitor/category/list', method: 'GET' });
}
export function getFilterLogList(params: { taskId?: number; passed?: boolean; page?: number; size?: number }) {
  return request<MonitorFilterLogListResponse>({ url: '/monitor/filter-log/list', method: 'GET', params });
}
export function getMonitorStats() {
  return request<MonitorStats>({ url: '/monitor/stats', method: 'GET' });
}
