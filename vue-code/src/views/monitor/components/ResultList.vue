<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { getResultList, markProcessed, batchMarkProcessed, getTaskList, getCategoryList, getPriceTrend } from '@/api/monitor'
import type { MonitorItem, MonitorTask, MonitorCategory } from '@/api/monitor'

const items = ref<MonitorItem[]>([])
const tasks = ref<MonitorTask[]>([])
const categories = ref<MonitorCategory[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 20
const filterTaskId = ref<number | undefined>(undefined)
const filterCategoryId = ref<number | undefined>(undefined)
const selectedIds = ref<Set<number>>(new Set())
const showPriceHistory = ref(false)
const priceHistoryData = ref<{itemId: string; title: string; history: any[]} | null>(null)

const loadItems = async () => {
  try {
    const res = await getResultList({
      taskId: filterTaskId.value, categoryId: filterCategoryId.value,
      page: page.value, size: pageSize
    })
    if (res.code === 200 && res.data) {
      items.value = res.data.records || []
      total.value = res.data.total || 0
    }
  } catch { /* ignore */ }
}

const loadTasks = async () => { try { const res = await getTaskList(); if (res.code === 200) tasks.value = res.data?.list || [] } catch {} }
const loadCategories = async () => { try { const res = await getCategoryList(); if (res.code === 200) categories.value = res.data as any } catch {} }

const handleMarkProcessed = async (id: number) => { await markProcessed(id); loadItems() }
const handleBatchProcessed = async () => { await batchMarkProcessed([...selectedIds.value]); selectedIds.value.clear(); loadItems() }
const toggleSelect = (id: number) => { if (selectedIds.value.has(id)) selectedIds.value.delete(id); else selectedIds.value.add(id) }

const viewPriceHistory = async (item: MonitorItem) => {
  try {
    const res = await getPriceTrend(item.itemId)
    if (res.code === 200) {
      priceHistoryData.value = { itemId: item.itemId, title: item.title, history: res.data || [] }
      showPriceHistory.value = true
    }
  } catch {}
}

const getPriceChangeText = (changed: number) => changed === -1 ? '↓' : changed === 1 ? '↑' : '―'
const getPriceChangeClass = (changed: number) => changed === -1 ? 'price-drop' : changed === 1 ? 'price-up' : ''
const formatTime = (t?: string) => t ? new Date(t).toLocaleString('zh-CN') : '-'
const totalPages = () => Math.ceil(total.value / pageSize)

onMounted(() => { loadItems(); loadTasks(); loadCategories() })
</script>

<template>
  <div class="result-section">
    <div class="filter-row">
      <select v-model.number="filterTaskId" @change="page=1;loadItems()">
        <option :value="undefined">全部任务</option>
        <option v-for="t in tasks" :key="t.id" :value="t.id">{{ t.keyword }}</option>
      </select>
      <select v-model.number="filterCategoryId" @change="page=1;loadItems()">
        <option :value="undefined">全部分类</option>
        <option v-for="c in categories" :key="c.id" :value="c.id">{{ c.name }}</option>
      </select>
      <button v-if="selectedIds.size > 0" class="batch-btn" @click="handleBatchProcessed">批量标记已处理 ({{ selectedIds.size }})</button>
    </div>

    <table class="result-table">
      <thead><tr><th style="width:30px"></th><th style="width:60px">图片</th><th>标题</th><th style="width:80px">价格</th><th style="width:50px">变动</th><th style="width:80px">卖家</th><th style="width:130px">发现时间</th><th style="width:60px">状态</th><th style="width:100px">操作</th></tr></thead>
      <tbody>
        <tr v-if="items.length === 0"><td colspan="9" class="empty-cell">暂无监控结果</td></tr>
        <tr v-for="item in items" :key="item.id" :class="getPriceChangeClass(item.priceChanged)">
          <td><input type="checkbox" :checked="selectedIds.has(item.id)" @change="toggleSelect(item.id)" /></td>
          <td><div class="thumb" :style="{backgroundImage: item.imageUrl ? `url(${item.imageUrl})` : 'none'}"></div></td>
          <td class="title-cell" :title="item.title">{{ item.title }}</td>
          <td :class="getPriceChangeClass(item.priceChanged)">
            {{ item.price }}元
            <div v-if="item.lastPrice" class="old-price">{{ item.lastPrice }}元</div>
          </td>
          <td :class="getPriceChangeClass(item.priceChanged)">{{ getPriceChangeText(item.priceChanged) }}</td>
          <td>{{ item.sellerName || '-' }}</td>
          <td class="time-cell">{{ formatTime(item.firstSeenAt) }}</td>
          <td>{{ item.processed ? '已处理' : '未处理' }}</td>
          <td class="action-cell">
            <button class="action-btn" @click="handleMarkProcessed(item.id)" v-if="!item.processed">标记</button>
            <button class="action-btn" @click="viewPriceHistory(item)">趋势</button>
          </td>
        </tr>
      </tbody>
    </table>

    <div class="pagination" v-if="total > pageSize">
      <button :disabled="page <= 1" @click="page--;loadItems()">上一页</button>
      <span>{{ page }} / {{ totalPages() }}</span>
      <button :disabled="page >= totalPages()" @click="page++;loadItems()">下一页</button>
    </div>

    <div v-if="showPriceHistory" class="modal-overlay" @click.self="showPriceHistory=false">
      <div class="modal small">
        <div class="modal-header">
          <h3>价格趋势 - {{ priceHistoryData?.title }}</h3>
          <button class="close-btn" @click="showPriceHistory=false">✕</button>
        </div>
        <div class="modal-content">
          <div v-if="priceHistoryData?.history.length === 0" class="empty-cell">暂无价格记录</div>
          <table v-else class="price-table">
            <thead><tr><th>时间</th><th>旧价格</th><th>新价格</th></tr></thead>
            <tbody>
              <tr v-for="h in priceHistoryData?.history" :key="h.id">
                <td>{{ formatTime(h.recordedAt) }}</td>
                <td>{{ h.oldPrice }}元</td>
                <td :class="h.newPrice > h.oldPrice ? 'price-up' : h.newPrice < h.oldPrice ? 'price-drop' : ''">{{ h.newPrice }}元</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.filter-row { display: flex; gap: 8px; align-items: center; margin-bottom: 12px; flex-wrap: wrap; }
.filter-row select { padding: 6px 12px; border: 1px solid #d9d9d9; border-radius: 4px; font-size: 13px; }
.batch-btn { padding: 6px 12px; background: #52c41a; color: #fff; border: none; border-radius: 4px; cursor: pointer; font-size: 12px; margin-left: auto; }
.result-table { width: 100%; border-collapse: collapse; font-size: 13px; background: #fff; border-radius: 8px; overflow: hidden; box-shadow: 0 1px 4px rgba(0,0,0,0.06); }
.result-table th, .result-table td { padding: 8px 10px; text-align: left; border-bottom: 1px solid #f0f0f0; }
.result-table th { background: #fafafa; font-weight: 500; color: #555; font-size: 12px; white-space: nowrap; }
.result-table tr:hover { background: #f9f9f9; }
.price-drop { color: #ff4d4f; font-weight: 500; }
.price-up { color: #52c41a; font-weight: 500; }
.old-price { font-size: 11px; color: #999; text-decoration: line-through; }
.title-cell { max-width: 300px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.time-cell { font-size: 12px; color: #999; white-space: nowrap; }
.thumb { width: 48px; height: 48px; background: #f5f5f5; background-size: cover; background-position: center; border-radius: 4px; }
.action-cell { display: flex; gap: 4px; }
.action-btn { padding: 3px 8px; font-size: 12px; border: 1px solid #d9d9d9; border-radius: 4px; background: #fff; cursor: pointer; }
.action-btn:hover { border-color: #1890ff; color: #1890ff; }
.empty-cell { text-align: center; padding: 40px; color: #999; }
.pagination { display: flex; justify-content: center; align-items: center; gap: 16px; margin-top: 16px; }
.pagination button { padding: 6px 12px; background: #fff; border: 1px solid #d9d9d9; border-radius: 4px; cursor: pointer; font-size: 13px; }
.pagination button:disabled { background: #f5f5f5; cursor: not-allowed; padding: 6px 12px; font-size: 13px; border: 1px solid #d9d9d9; border-radius: 4px; }
.modal-overlay { position: fixed; top: 0; left: 0; right: 0; bottom: 0; background: rgba(0,0,0,0.5); display: flex; justify-content: center; align-items: center; z-index: 1000; }
.modal { background: #fff; border-radius: 8px; width: 480px; max-width: 90%; }
.modal.small { width: 400px; }
.modal-header { display: flex; justify-content: space-between; align-items: center; padding: 14px 18px; border-bottom: 1px solid #e0e0e0; }
.modal-header h3 { margin: 0; font-size: 15px; color: #333; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 360px; }
.close-btn { background: none; border: none; font-size: 18px; cursor: pointer; color: #999; }
.modal-content { padding: 16px 18px; }
.price-table { width: 100%; border-collapse: collapse; font-size: 13px; }
.price-table th, .price-table td { padding: 8px 10px; text-align: left; border-bottom: 1px solid #f0f0f0; }
</style>
