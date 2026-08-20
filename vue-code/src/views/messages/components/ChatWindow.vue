<script setup lang="ts">
import { ref, computed, watch, nextTick } from 'vue'
import type { Conversation, ChatMessage } from '@/api/message'
import MessageBubble from './MessageBubble.vue'
import ChatInput from './ChatInput.vue'
import BuyerOrderPanel from './BuyerOrderPanel.vue'
import { displayBuyerName } from '../messageDisplay'
import { parseMessageTime } from '../messageTime'

const props = defineProps<{
  conversation: Conversation
  messages: ChatMessage[]
  loading: boolean
  hasMore?: boolean
  loadingMore?: boolean
  sending?: boolean
  historyAvailable?: boolean
  historyMessage?: string
}>()

const emit = defineEmits<{
  (e: 'send', text: string): void
  (e: 'sendImage', file: File): void
  (e: 'loadMore'): void
}>()

const messagesContainer = ref<HTMLElement | null>(null)
const showBuyerOrders = ref(false)

// 发送消息
const handleSend = (text: string) => {
  emit('send', text)
}

// 发送图片
const handleSendImage = (file: File) => {
  emit('sendImage', file)
}

// 切换买家订单面板
const toggleBuyerOrders = () => {
  showBuyerOrders.value = !showBuyerOrders.value
}

// 滚动到底部
const scrollToBottom = () => {
  nextTick(() => {
    if (messagesContainer.value) {
      messagesContainer.value.scrollTop = messagesContainer.value.scrollHeight
    }
  })
}

type MessageSnapshot = [number, string | undefined, string | undefined]

// 新消息到达时仅在用户接近底部时跟随；加载更早消息时保持当前阅读位置。
watch(
  (): MessageSnapshot => [
    props.messages.length,
    props.messages[0]?.pnmId,
    props.messages[props.messages.length - 1]?.pnmId
  ],
  (current, previous) => {
    const container = messagesContainer.value
    const previousHeight = container?.scrollHeight ?? 0
    const previousTop = container?.scrollTop ?? 0
    const wasNearBottom = container
      ? container.scrollHeight - container.scrollTop - container.clientHeight < 80
      : true

    nextTick(() => {
      const target = messagesContainer.value
      if (!target) return
      const prepended = previous[0] > 0
        && current[0] > previous[0]
        && current[1] !== previous[1]
        && current[2] === previous[2]
      if (prepended) {
        target.scrollTop = previousTop + (target.scrollHeight - previousHeight)
      } else if (previous[0] === 0 || (current[2] !== previous[2] && wasNearBottom)) {
        target.scrollTop = target.scrollHeight
      }
    })
  }
)

// 切换会话后从最新消息开始阅读。
watch(() => props.conversation.cid, () => {
  scrollToBottom()
})

// 格式化日期
const formatDate = (timestamp: string | number) => {
  const date = parseMessageTime(timestamp)
  if (!date) return ''
  const now = new Date()
  
  // 今天
  if (date.toDateString() === now.toDateString()) {
    return '今天'
  }
  
  // 昨天
  const yesterday = new Date(now)
  yesterday.setDate(yesterday.getDate() - 1)
  if (date.toDateString() === yesterday.toDateString()) {
    return '昨天'
  }
  
  // 其他
  return `${date.getFullYear()}年${date.getMonth() + 1}月${date.getDate()}日`
}

// 判断是否显示日期分割线
const shouldShowDate = (current: ChatMessage, previous: ChatMessage | null) => {
  if (!previous) return true
  
  const currentDate = new Date(current.messageTime).toDateString()
  const previousDate = new Date(previous.messageTime).toDateString()
  
  return currentDate !== previousDate
}

// 判断是否显示时间（消息间隔超过5分钟）
const shouldShowTime = (current: ChatMessage, previous: ChatMessage | null) => {
  if (!previous) return true
  
  const diff = new Date(current.messageTime).getTime() - new Date(previous.messageTime).getTime()
  return diff > 5 * 60 * 1000
}
</script>

<template>
  <div class="chat-window">
    <!-- 头部 -->
    <div class="chat-header">
      <div class="header-info">
        <span class="buyer-name">{{ displayBuyerName(conversation.buyerUserName) }}</span>
        <span v-if="conversation.goodsTitle" class="goods-info">
          商品: {{ conversation.goodsTitle }}
        </span>
      </div>
      <div class="header-actions">
        <button class="action-btn" @click="toggleBuyerOrders" title="查看买家订单">📋</button>
      </div>
    </div>
    
    <!-- 消息列表 -->
    <div class="messages-container" ref="messagesContainer">
      <div v-if="loading" class="loading-messages">
        <div class="loading-spinner"></div>
        <span>加载消息中...</span>
      </div>

      <div v-else-if="historyAvailable === false" class="history-unavailable">
        <div class="history-unavailable__icon" aria-hidden="true">i</div>
        <strong>该会话暂无可加载的聊天记录</strong>
        <p>{{ historyMessage || '闲鱼未提供该会话的普通聊天历史协议' }}</p>
        <div v-if="conversation.lastMessage" class="history-unavailable__summary">
          <span>会话摘要</span>
          <p>{{ conversation.lastMessage }}</p>
        </div>
      </div>
      
      <div v-else-if="messages.length === 0" class="empty-messages">
        <div class="empty-icon">💬</div>
        <p>暂无消息</p>
      </div>
      
      <div v-else class="messages-list">
        <button
          v-if="hasMore"
          class="load-more-messages"
          :disabled="loadingMore"
          @click="emit('loadMore')"
        >
          {{ loadingMore ? '加载中…' : '加载更早消息' }}
        </button>
        <template v-for="(message, index) in messages" :key="message.pnmId || message.id">
          <!-- 日期分割线 -->
          <div
            v-if="shouldShowDate(message, index > 0 ? (messages[index - 1] ?? null) : null)"
            class="date-divider"
          >
            <span>{{ formatDate(message.messageTime) }}</span>
          </div>
          
          <!-- 消息气泡 -->
          <MessageBubble
            :message="message"
            :show-time="shouldShowTime(message, index > 0 ? (messages[index - 1] ?? null) : null)"
          />
        </template>
      </div>
    </div>
    
    <!-- 输入框 -->
    <ChatInput
      v-if="historyAvailable !== false"
      :account-id="Number(conversation.accountId)"
      :disabled="sending"
      @send="emit('send', $event)"
      @send-image="emit('sendImage', $event)"
    />
    <div v-else class="readonly-footer">系统会话仅供查看</div>
    
    <!-- 买家订单面板 -->
    <BuyerOrderPanel
      v-if="showBuyerOrders"
      :account-id="conversation.accountId"
      :buyer-user-id="conversation.buyerUserId"
      @close="showBuyerOrders = false"
    />
  </div>
</template>

<style scoped>
.chat-window {
  flex: 1;
  min-width: 0;
  min-height: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
  background: #f5f5f5;
  overflow: hidden;
}

.chat-header {
  padding: 12px 16px;
  background: #fff;
  border-bottom: 1px solid #e0e0e0;
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-shrink: 0;
}

.header-info {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.buyer-name {
  font-size: 16px;
  font-weight: 500;
  color: #333;
}

.goods-info {
  font-size: 12px;
  color: #666;
}

.header-actions {
  display: flex;
  gap: 8px;
}

.action-btn {
  width: 32px;
  height: 32px;
  border: 1px solid #d9d9d9;
  border-radius: 4px;
  background: #fff;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
  transition: all 0.2s;
}

.action-btn:hover {
  border-color: #1890ff;
  color: #1890ff;
}

.messages-container {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 16px;
  overscroll-behavior: contain;
  scrollbar-gutter: stable;
  -webkit-overflow-scrolling: touch;
}

.loading-messages,
.empty-messages {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 100%;
  color: #999;
}

.loading-spinner {
  width: 24px;
  height: 24px;
  border: 2px solid #e0e0e0;
  border-top-color: #1890ff;
  border-radius: 50%;
  animation: spin 1s linear infinite;
  margin-bottom: 8px;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.empty-icon {
  font-size: 48px;
  margin-bottom: 8px;
}

.history-unavailable {
  min-height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 32px;
  color: #666;
  text-align: center;
}

.history-unavailable__icon {
  width: 34px;
  height: 34px;
  margin-bottom: 12px;
  border-radius: 50%;
  background: rgba(10, 132, 255, 0.1);
  color: #0a84ff;
  font-size: 20px;
  font-weight: 600;
  line-height: 34px;
}

.history-unavailable strong {
  color: #333;
  font-size: 15px;
}

.history-unavailable > p {
  max-width: 420px;
  margin: 8px 0 0;
  font-size: 13px;
  line-height: 1.6;
}

.history-unavailable__summary {
  width: min(420px, 100%);
  margin-top: 18px;
  padding: 12px 14px;
  border: 1px solid rgba(0, 0, 0, 0.06);
  border-radius: 10px;
  background: #fff;
  text-align: left;
}

.history-unavailable__summary span {
  color: #999;
  font-size: 11px;
}

.history-unavailable__summary p {
  margin: 5px 0 0;
  color: #555;
  font-size: 13px;
  line-height: 1.5;
  word-break: break-word;
}

.readonly-footer {
  flex-shrink: 0;
  padding: 13px 16px;
  border-top: 1px solid #e0e0e0;
  background: #fff;
  color: #999;
  font-size: 13px;
  text-align: center;
}

:deep(.chat-input) {
  flex-shrink: 0;
}

.messages-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.load-more-messages {
  align-self: center;
  margin: 4px 0 12px;
  padding: 6px 14px;
  border: 1px solid #d9d9d9;
  border-radius: 16px;
  background: #fff;
  color: #666;
  cursor: pointer;
}

.load-more-messages:disabled {
  cursor: wait;
  opacity: 0.65;
}

.date-divider {
  display: flex;
  align-items: center;
  justify-content: center;
  margin: 16px 0;
}

.date-divider span {
  background: rgba(0, 0, 0, 0.1);
  color: #666;
  font-size: 12px;
  padding: 4px 12px;
  border-radius: 12px;
}
</style>
