<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { getQuickPhrases } from '@/api/quickPhrase'
import type { QuickPhrase } from '@/api/quickPhrase'

const props = defineProps<{
  accountId: number
}>()

const emit = defineEmits<{
  (e: 'select', content: string): void
  (e: 'close'): void
}>()

const phrases = ref<QuickPhrase[]>([])
const loading = ref(false)
const searchQuery = ref('')

// 加载快捷短语
const loadPhrases = async () => {
  loading.value = true
  try {
    const res = await getQuickPhrases(props.accountId)
    if (res.code === 200 && res.data) {
      phrases.value = res.data
    }
  } catch (error) {
    console.error('加载快捷短语失败:', error)
  } finally {
    loading.value = false
  }
}

// 过滤短语
const filteredPhrases = computed(() => {
  if (!searchQuery.value) {
    return phrases.value
  }
  const query = searchQuery.value.toLowerCase()
  return phrases.value.filter(phrase => 
    phrase.content.toLowerCase().includes(query) ||
    (phrase.category && phrase.category.toLowerCase().includes(query))
  )
})

// 选择短语
const handleSelect = (phrase: QuickPhrase) => {
  emit('select', phrase.content)
}

// 页面初始化
onMounted(() => {
  loadPhrases()
})
</script>

<template>
  <div class="quick-phrase-panel">
    <div class="panel-header">
      <h4>快捷短语</h4>
      <button class="close-btn" @click="emit('close')">✕</button>
    </div>
    
    <div class="search-bar">
      <input
        v-model="searchQuery"
        type="text"
        placeholder="搜索短语..."
        class="search-input"
      />
    </div>
    
    <div class="phrases-list">
      <div v-if="loading" class="loading">
        加载中...
      </div>
      
      <div v-else-if="filteredPhrases.length === 0" class="empty">
        {{ searchQuery ? '没有匹配的短语' : '暂无快捷短语' }}
      </div>
      
      <div v-else class="phrases-items">
        <div
          v-for="phrase in filteredPhrases"
          :key="phrase.id"
          class="phrase-item"
          @click="handleSelect(phrase)"
        >
          <div class="phrase-content">{{ phrase.content }}</div>
          <div v-if="phrase.category" class="phrase-category">{{ phrase.category }}</div>
        </div>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
import { computed } from 'vue'
</script>

<style scoped>
.quick-phrase-panel {
  position: absolute;
  bottom: 100%;
  left: 0;
  width: 300px;
  max-height: 400px;
  background: #fff;
  border: 1px solid #e0e0e0;
  border-radius: 8px;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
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

.search-bar {
  padding: 8px 12px;
  border-bottom: 1px solid #f0f0f0;
}

.search-input {
  width: 100%;
  padding: 6px 8px;
  border: 1px solid #d9d9d9;
  border-radius: 4px;
  font-size: 12px;
  outline: none;
}

.search-input:focus {
  border-color: #1890ff;
}

.phrases-list {
  flex: 1;
  overflow-y: auto;
  max-height: 300px;
}

.loading,
.empty {
  padding: 20px;
  text-align: center;
  color: #999;
  font-size: 12px;
}

.phrases-items {
  padding: 4px 0;
}

.phrase-item {
  padding: 8px 12px;
  cursor: pointer;
  transition: background 0.2s;
  border-bottom: 1px solid #f5f5f5;
}

.phrase-item:hover {
  background: #f5f5f5;
}

.phrase-item:last-child {
  border-bottom: none;
}

.phrase-content {
  font-size: 13px;
  color: #333;
  line-height: 1.4;
  word-break: break-word;
}

.phrase-category {
  font-size: 11px;
  color: #1890ff;
  margin-top: 4px;
}
</style>