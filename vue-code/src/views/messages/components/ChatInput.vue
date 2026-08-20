<script setup lang="ts">
import { ref } from 'vue'
import QuickPhrasePanel from './QuickPhrasePanel.vue'

const props = defineProps<{
  accountId: number
  disabled?: boolean
}>()

const emit = defineEmits<{
  (e: 'send', text: string): void
  (e: 'sendImage', file: File): void
}>()

const messageText = ref('')
const isComposing = ref(false)
const showQuickPhrase = ref(false)

// 发送消息
const handleSend = () => {
  const text = messageText.value.trim()
  if (!text || props.disabled) return
  
  emit('send', text)
  messageText.value = ''
}

// 处理键盘事件
const handleKeydown = (e: KeyboardEvent) => {
  // 中文输入法 composition 时不发送
  if (isComposing.value) return
  
  // Enter 发送，Shift+Enter 换行
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault()
    handleSend()
  }
}

// 处理图片上传
const handleImageUpload = (e: Event) => {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  if (file) {
    // 检查文件类型
    if (!file.type.startsWith('image/')) {
      alert('请选择图片文件')
      return
    }
    
    // 检查文件大小（5MB）
    if (file.size > 5 * 1024 * 1024) {
      alert('图片大小不能超过5MB')
      return
    }
    
    emit('sendImage', file)
    input.value = '' // 清空 input
  }
}

// 触发文件选择
const triggerFileInput = () => {
  if (props.disabled) return
  const input = document.createElement('input')
  input.type = 'file'
  input.accept = 'image/*'
  input.onchange = handleImageUpload
  input.click()
}

// 选择快捷短语
const handleSelectPhrase = (content: string) => {
  messageText.value = content
  showQuickPhrase.value = false
}

// 切换快捷短语面板
const toggleQuickPhrase = () => {
  showQuickPhrase.value = !showQuickPhrase.value
}
</script>

<template>
  <div class="chat-input">
    <div class="input-toolbar">
      <button class="toolbar-btn" :disabled="disabled" @click="triggerFileInput" title="发送图片">
        🖼️
      </button>
      <button class="toolbar-btn" @click="toggleQuickPhrase" title="快捷短语">
        ⚡
      </button>
    </div>
    
    <!-- 快捷短语面板 -->
    <QuickPhrasePanel
      v-if="showQuickPhrase"
      :account-id="accountId"
      @select="handleSelectPhrase"
      @close="showQuickPhrase = false"
    />
    
    <div class="input-area">
      <textarea
        v-model="messageText"
        :disabled="disabled"
        placeholder="输入消息... (Enter发送，Shift+Enter换行)"
        @keydown="handleKeydown"
        @compositionstart="isComposing = true"
        @compositionend="isComposing = false"
        rows="3"
      ></textarea>
    </div>
    
    <div class="input-actions">
      <button
        class="send-btn"
        :disabled="disabled || !messageText.trim()"
        @click="handleSend"
      >
        {{ disabled ? '发送中…' : '发送' }}
      </button>
    </div>
  </div>
</template>

<style scoped>
.chat-input {
  background: #fff;
  border-top: 1px solid #e0e0e0;
  padding: 12px;
}

.input-toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}

.toolbar-btn {
  width: 32px;
  height: 32px;
  border: 1px solid #d9d9d9;
  border-radius: 4px;
  background: #fff;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
  transition: all 0.2s;
}

.toolbar-btn:hover {
  border-color: #1890ff;
  color: #1890ff;
}

.input-area {
  margin-bottom: 8px;
}

.input-area textarea {
  width: 100%;
  border: 1px solid #d9d9d9;
  border-radius: 4px;
  padding: 8px 12px;
  font-size: 14px;
  line-height: 1.5;
  resize: none;
  outline: none;
  transition: border-color 0.2s;
  font-family: inherit;
}

.input-area textarea:focus {
  border-color: #1890ff;
}

.input-area textarea::placeholder {
  color: #bfbfbf;
}

.input-actions {
  display: flex;
  justify-content: flex-end;
}

.send-btn {
  padding: 8px 24px;
  background: #1890ff;
  color: #fff;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 14px;
  transition: background 0.2s;
}

.send-btn:hover:not(:disabled) {
  background: #40a9ff;
}

.send-btn:disabled {
  background: #d9d9d9;
  cursor: not-allowed;
}
</style>
