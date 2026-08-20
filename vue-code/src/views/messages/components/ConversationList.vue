<script setup lang="ts">
import { computed } from 'vue'
import type { Conversation } from '@/api/message'
import { parseMessageTime } from '../messageTime'
import { displayBuyerName } from '../messageDisplay'

const props = defineProps<{
  conversations: Conversation[]
  loading: boolean
  selectedCid?: string
}>()

const emit = defineEmits<{
  (e: 'select', conversation: Conversation): void
}>()

// 格式化时间
const formatTime = (timestamp: number) => {
  if (!timestamp) return ''
  const date = parseMessageTime(timestamp)
  if (!date) return ''
  const now = new Date()
  const diff = now.getTime() - date.getTime()
  
  // 今天内显示时间
  if (diff >= 0 && diff < 24 * 60 * 60 * 1000 && date.toDateString() === now.toDateString()) {
    return date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
  }
  
  // 本周内显示星期
  if (diff >= 0 && diff < 7 * 24 * 60 * 60 * 1000) {
    const days = ['日', '一', '二', '三', '四', '五', '六']
    return `周${days[date.getDay()]}`
  }
  
  // 其他显示日期
  return `${date.getMonth() + 1}/${date.getDate()}`
}

// 截取消息内容
const truncateMessage = (content: string, maxLength: number = 30) => {
  if (!content) return ''
  if (content.length <= maxLength) return content
  return content.substring(0, maxLength) + '...'
}

// 获取消息类型文本
const getContentTypeText = (contentType: number) => {
  switch (contentType) {
    case 1:
      return ''
    case 2:
      return '[图片]'
    case 26:
      return '[支付通知]'
    case 32:
      return '[系统消息]'
    default:
      return '[消息]'
  }
}
</script>

<template>
  <div class="conversation-list">
    <div v-if="loading" class="loading-container">
      <div class="loading-spinner"></div>
      <span>加载中...</span>
    </div>
    
    <div v-else-if="conversations.length === 0" class="empty-container">
      <div class="empty-icon">📭</div>
      <p>暂无会话</p>
    </div>
    
    <div v-else class="conversation-items">
      <div
        v-for="conversation in conversations"
        :key="conversation.cid"
        class="conversation-item"
        :class="{ active: selectedCid === conversation.cid }"
        @click="emit('select', conversation)"
      >
        <div class="conversation-avatar">
          <img
            v-if="conversation.buyerAvatar"
            class="avatar-image"
            :src="conversation.buyerAvatar"
            alt=""
          />
          <div v-else class="avatar-placeholder">
            {{ conversation.buyerUserName?.trim().charAt(0) || '系' }}
          </div>
        </div>
        
        <div class="conversation-info">
          <div class="conversation-header">
            <span class="buyer-name">
              <span v-if="conversation.pinned" class="pinned-indicator" title="闲鱼置顶会话">📌</span>
              {{ displayBuyerName(conversation.buyerUserName) }}
            </span>
            <span class="message-time">{{ formatTime(conversation.lastMessageTime) }}</span>
          </div>
          
          <div class="conversation-preview">
            <span class="last-message">
              {{ getContentTypeText(conversation.lastContentType) }}
              {{ truncateMessage(conversation.lastMessage) }}
            </span>
            <span v-if="conversation.unreadCount" class="unread-badge">
              {{ conversation.unreadCount > 99 ? '99+' : conversation.unreadCount }}
            </span>
          </div>
          
          <div v-if="conversation.goodsTitle" class="conversation-goods">
            <span class="goods-tag">商品</span>
            <span class="goods-title">{{ truncateMessage(conversation.goodsTitle, 20) }}</span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.conversation-list {
  flex: 1;
  overflow-y: auto;
}

.loading-container,
.empty-container {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 40px 20px;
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

.conversation-items {
  padding: 8px 0;
}

.conversation-item {
  display: flex;
  padding: 12px 16px;
  cursor: pointer;
  transition: background-color 0.2s;
  border-bottom: 1px solid #f0f0f0;
}

.conversation-item:hover {
  background: #f5f5f5;
}

.conversation-item.active {
  background: #e6f7ff;
  border-right: 3px solid #1890ff;
}

.conversation-avatar {
  margin-right: 12px;
}

.avatar-placeholder {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  background: linear-gradient(135deg, #1890ff 0%, #096dd9 100%);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
  font-weight: 500;
}

.avatar-image {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  object-fit: cover;
}

.conversation-info {
  flex: 1;
  min-width: 0;
}

.conversation-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 4px;
}

.buyer-name {
  font-size: 14px;
  font-weight: 500;
  color: #333;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pinned-indicator {
  margin-right: 3px;
  font-size: 11px;
}

.message-time {
  font-size: 12px;
  color: #999;
  flex-shrink: 0;
  margin-left: 8px;
}

.conversation-preview {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 4px;
}

.last-message {
  font-size: 12px;
  color: #666;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
}

.unread-badge {
  background: #ff4d4f;
  color: #fff;
  font-size: 10px;
  padding: 2px 6px;
  border-radius: 10px;
  min-width: 18px;
  text-align: center;
  margin-left: 8px;
}

.conversation-goods {
  display: flex;
  align-items: center;
  gap: 4px;
}

.goods-tag {
  font-size: 10px;
  color: #1890ff;
  background: #e6f7ff;
  padding: 1px 4px;
  border-radius: 2px;
}

.goods-title {
  font-size: 11px;
  color: #999;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
