<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import type { ChatMessage } from '@/api/message'
import { parseMessageTime } from '../messageTime'

const props = defineProps<{
  message: ChatMessage
  showTime: boolean
}>()

// 格式化时间
const formatTime = (timestamp: string | number) => {
  if (!timestamp) return ''
  const date = parseMessageTime(timestamp)
  return date ? date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' }) : ''
}

// 获取消息内容类型
const isTextMessage = computed(() => {
  return props.message.contentType === 1
})

const isImageMessage = computed(() => {
  return props.message.contentType === 2
})

const isSystemMessage = computed(() => {
  return props.message.contentType === 32
})

const imageInfo = computed(() => {
  if (!isImageMessage.value) return null
  try {
    const value = JSON.parse(props.message.msgContent)
    if (value && typeof value === 'object') {
      return {
        url: String(value.url || ''),
        width: Number(value.width) || undefined,
        height: Number(value.height) || undefined
      }
    }
  } catch {
    // 兼容旧数据中直接保存 URL 的格式。
  }
  return { url: props.message.msgContent, width: undefined, height: undefined }
})

const previewOpen = ref(false)
const thumbnailFailed = ref(false)

const openPreview = () => {
  if (imageInfo.value?.url && !thumbnailFailed.value) {
    previewOpen.value = true
  }
}

const closePreview = () => {
  previewOpen.value = false
}

const handleEscape = (event: KeyboardEvent) => {
  if (event.key === 'Escape' && previewOpen.value) closePreview()
}

onMounted(() => window.addEventListener('keydown', handleEscape))
onBeforeUnmount(() => window.removeEventListener('keydown', handleEscape))

// 获取消息内容
const messageContent = computed(() => {
  if (isTextMessage.value) {
    return props.message.msgContent
  }
  if (isImageMessage.value) {
    return imageInfo.value?.url || ''
  }
  return props.message.msgContent
})
</script>

<template>
  <div class="message-wrapper">
    <!-- 时间显示 -->
    <div v-if="showTime" class="message-time-display">
      {{ formatTime(message.messageTime) }}
    </div>
    
    <!-- 系统消息 -->
    <div v-if="isSystemMessage" class="system-message">
      <span>{{ messageContent }}</span>
    </div>
    
    <!-- 用户消息 -->
    <div v-else class="message-bubble" :class="{ 'self': message.isSelf, 'other': !message.isSelf }">
      <!-- 头像 -->
      <div class="message-avatar">
        <div class="avatar-placeholder" :class="{ 'self-avatar': message.isSelf }">
          {{ message.isSelf ? '我' : (message.senderUserName?.charAt(0) || '?') }}
        </div>
      </div>
      
      <!-- 消息内容 -->
      <div class="message-content">
        <!-- 文本消息 -->
        <div v-if="isTextMessage" class="text-content">
          {{ messageContent }}
        </div>
        
        <!-- 图片消息 -->
        <div v-else-if="isImageMessage" class="image-content">
          <button
            v-if="!thumbnailFailed"
            type="button"
            class="image-thumbnail"
            aria-label="预览图片"
            @click="openPreview"
          >
            <img
              :src="messageContent"
              alt="图片消息缩略图"
              loading="lazy"
              @error="thumbnailFailed = true"
            />
            <span class="image-thumbnail__hint">点击预览</span>
          </button>
          <div v-else class="image-load-error">图片加载失败</div>
        </div>
        
        <!-- 其他消息 -->
        <div v-else class="other-content">
          <span class="content-type-tag">[{{ message.contentType === 26 ? '支付通知' : '消息' }}]</span>
          <span>{{ messageContent }}</span>
        </div>
      </div>
    </div>

    <Teleport to="body">
      <Transition name="image-preview">
        <div
          v-if="previewOpen"
          class="image-preview"
          role="dialog"
          aria-modal="true"
          aria-label="图片预览"
          tabindex="-1"
          @click.self="closePreview"
        >
          <button type="button" class="image-preview__close" aria-label="关闭预览" @click="closePreview">
            ×
          </button>
          <img
            :src="messageContent"
            alt="图片消息原图"
            class="image-preview__image"
            @click.stop
          />
        </div>
      </Transition>
    </Teleport>
  </div>
</template>

<style scoped>
.message-wrapper {
  display: flex;
  flex-direction: column;
  margin-bottom: 8px;
}

.message-time-display {
  text-align: center;
  font-size: 11px;
  color: #999;
  margin-bottom: 8px;
}

.system-message {
  text-align: center;
  font-size: 12px;
  color: #999;
  background: rgba(0, 0, 0, 0.04);
  padding: 4px 12px;
  border-radius: 4px;
  align-self: center;
}

.message-bubble {
  display: flex;
  gap: 8px;
  max-width: 80%;
}

.message-bubble.self {
  flex-direction: row-reverse;
  align-self: flex-end;
}

.message-bubble.other {
  align-self: flex-start;
}

.message-avatar {
  flex-shrink: 0;
}

.avatar-placeholder {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: linear-gradient(135deg, #7265e6 0%, #646cff 100%);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 500;
}

.avatar-placeholder.self-avatar {
  background: linear-gradient(135deg, #1890ff 0%, #096dd9 100%);
}

.message-content {
  display: flex;
  flex-direction: column;
}

.text-content {
  background: #fff;
  padding: 8px 12px;
  border-radius: 8px;
  font-size: 14px;
  color: #333;
  line-height: 1.5;
  word-break: break-word;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.1);
}

.message-bubble.self .text-content {
  background: #1890ff;
  color: #fff;
}

.image-content {
  width: 200px;
  height: 150px;
}

.image-thumbnail {
  position: relative;
  display: block;
  width: 100%;
  height: 100%;
  padding: 0;
  overflow: hidden;
  border: 0;
  border-radius: 8px;
  background: #e9e9eb;
  cursor: pointer;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.12);
}

.image-thumbnail img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.25s ease;
}

.image-thumbnail:hover img {
  transform: scale(1.035);
}

.image-thumbnail__hint {
  position: absolute;
  right: 8px;
  bottom: 7px;
  padding: 3px 7px;
  border-radius: 10px;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  font-size: 10px;
  line-height: 1;
  opacity: 0;
  transform: translateY(3px);
  transition: opacity 0.2s ease, transform 0.2s ease;
}

.image-thumbnail:hover .image-thumbnail__hint,
.image-thumbnail:focus-visible .image-thumbnail__hint {
  opacity: 1;
  transform: translateY(0);
}

.image-thumbnail:focus-visible {
  outline: 2px solid #0a84ff;
  outline-offset: 2px;
}

.image-load-error {
  width: 200px;
  height: 96px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px dashed #c8c8cc;
  border-radius: 8px;
  background: #f2f2f4;
  color: #8e8e93;
  font-size: 12px;
}

.image-preview {
  position: fixed;
  inset: 0;
  z-index: 10000;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 48px;
  background: rgba(12, 12, 14, 0.88);
  backdrop-filter: blur(14px);
  -webkit-backdrop-filter: blur(14px);
}

.image-preview__image {
  display: block;
  max-width: min(92vw, 1400px);
  max-height: 88vh;
  object-fit: contain;
  border-radius: 10px;
  box-shadow: 0 24px 72px rgba(0, 0, 0, 0.45);
}

.image-preview__close {
  position: fixed;
  top: max(18px, env(safe-area-inset-top));
  right: max(18px, env(safe-area-inset-right));
  width: 38px;
  height: 38px;
  padding: 0;
  border: 1px solid rgba(255, 255, 255, 0.18);
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.12);
  color: #fff;
  font-size: 28px;
  font-weight: 300;
  line-height: 34px;
  cursor: pointer;
  transition: background 0.2s ease, transform 0.2s ease;
}

.image-preview__close:hover {
  background: rgba(255, 255, 255, 0.22);
  transform: scale(1.04);
}

.image-preview-enter-active,
.image-preview-leave-active {
  transition: opacity 0.2s ease;
}

.image-preview-enter-active .image-preview__image,
.image-preview-leave-active .image-preview__image {
  transition: transform 0.2s ease;
}

.image-preview-enter-from,
.image-preview-leave-to {
  opacity: 0;
}

.image-preview-enter-from .image-preview__image,
.image-preview-leave-to .image-preview__image {
  transform: scale(0.97);
}

@media (max-width: 640px) {
  .image-content {
    width: 168px;
    height: 126px;
  }

  .image-preview {
    padding: 18px;
  }
}

.other-content {
  background: #fff;
  padding: 8px 12px;
  border-radius: 8px;
  font-size: 14px;
  color: #666;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.1);
}

.content-type-tag {
  color: #1890ff;
  margin-right: 4px;
}
</style>
