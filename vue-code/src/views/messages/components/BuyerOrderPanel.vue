<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { getBuyerOrders } from '@/api/message'
import type { BuyerOrder } from '@/api/message'

const props = defineProps<{
  accountId: number
  buyerUserId: string
}>()

const emit = defineEmits<{
  (e: 'close'): void
}>()

const orders = ref<BuyerOrder[]>([])
const loading = ref(false)

// 加载买家订单
const loadOrders = async () => {
  loading.value = true
  try {
    const res = await getBuyerOrders({
      accountId: props.accountId,
      buyerUserId: props.buyerUserId,
      pageNum: 1,
      pageSize: 20
    })
    if (res.code === 200 && res.data) {
      orders.value = res.data.list || []
    }
  } catch (error) {
    console.error('加载买家订单失败:', error)
  } finally {
    loading.value = false
  }
}

// 格式化时间
const formatTime = (timeStr: string) => {
  if (!timeStr) return ''
  const date = new Date(timeStr)
  return date.toLocaleString('zh-CN')
}

// 格式化金额
const formatAmount = (amount: number) => {
  if (!amount) return '0.00'
  return (amount / 100).toFixed(2)
}

// 获取状态颜色
const getStatusColor = (status: number) => {
  switch (status) {
    case 1: return '#faad14' // 待付款
    case 2: return '#1890ff' // 待发货
    case 3: return '#52c41a' // 已发货
    case 4: return '#52c41a' // 已完成
    case 5: return '#ff4d4f' // 已取消
    default: return '#999'
  }
}

// 页面初始化
onMounted(() => {
  loadOrders()
})
</script>

<template>
  <div class="buyer-order-panel">
    <div class="panel-header">
      <h4>买家订单</h4>
      <button class="close-btn" @click="emit('close')">✕</button>
    </div>
    
    <div class="orders-list">
      <div v-if="loading" class="loading">
        加载中...
      </div>
      
      <div v-else-if="orders.length === 0" class="empty">
        暂无订单记录
      </div>
      
      <div v-else class="orders-items">
        <div v-for="order in orders" :key="order.orderId" class="order-item">
          <div class="order-header">
            <span class="order-id">{{ order.orderId }}</span>
            <span 
              class="order-status"
              :style="{ color: getStatusColor(order.orderStatus) }"
            >
              {{ order.orderStatusText }}
            </span>
          </div>
          
          <div class="order-goods">
            <span class="goods-title">{{ order.goodsTitle || '未知商品' }}</span>
          </div>
          
          <div class="order-footer">
            <span class="order-amount">¥{{ formatAmount(order.orderAmount) }}</span>
            <span class="order-time">{{ formatTime(order.orderCreateTime) }}</span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.buyer-order-panel {
  position: absolute;
  top: 0;
  right: 0;
  width: 300px;
  height: 100%;
  background: #fff;
  border-left: 1px solid #e0e0e0;
  box-shadow: -2px 0 8px rgba(0, 0, 0, 0.1);
  display: flex;
  flex-direction: column;
  z-index: 100;
}

.panel-header {
  padding: 12px 16px;
  border-bottom: 1px solid #e0e0e0;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.panel-header h4 {
  margin: 0;
  font-size: 14px;
  color: #333;
}

.close-btn {
  background: none;
  border: none;
  font-size: 16px;
  cursor: pointer;
  color: #999;
  padding: 0;
  line-height: 1;
}

.close-btn:hover {
  color: #333;
}

.orders-list {
  flex: 1;
  overflow-y: auto;
}

.loading,
.empty {
  padding: 20px;
  text-align: center;
  color: #999;
  font-size: 12px;
}

.orders-items {
  padding: 8px 0;
}

.order-item {
  padding: 12px 16px;
  border-bottom: 1px solid #f0f0f0;
  transition: background 0.2s;
}

.order-item:hover {
  background: #f5f5f5;
}

.order-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}

.order-id {
  font-size: 12px;
  color: #666;
  font-family: monospace;
}

.order-status {
  font-size: 12px;
  font-weight: 500;
}

.order-goods {
  margin-bottom: 8px;
}

.goods-title {
  font-size: 13px;
  color: #333;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.order-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.order-amount {
  font-size: 14px;
  font-weight: 500;
  color: #ff4d4f;
}

.order-time {
  font-size: 11px;
  color: #999;
}
</style>