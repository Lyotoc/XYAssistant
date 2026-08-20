<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch } from 'vue'
import {
  getDraftList,
  deleteDraft as apiDeleteDraft,
  batchPublishDrafts,
  getBatchPublishProgress,
  type PublishDraft,
  type BatchStatusResp
} from '@/api/publish-draft'
import { getAccountList } from '@/api/account'
import { showSuccess, showError, showConfirm } from '@/utils'
import type { Account } from '@/types'
import DraftList from './DraftList.vue'
import PublishDialog from './PublishDialog.vue'
import IconPlus from '@/components/icons/IconSparkle.vue'

interface Props {
  accountId: number | null
}

interface Emits {
  (e: 'edit-draft', draftId: number): void
}

const props = defineProps<Props>()
const emit = defineEmits<Emits>()

const accounts = ref<Account[]>([])
const drafts = ref<PublishDraft[]>([])
const loading = ref(false)
const selectedDraftId = ref<number | null>(null)

// 批量发布
const batchProgress = ref<BatchStatusResp | null>(null)
const batchPollingTimer = ref<number | null>(null)
const batchPublishing = ref(false)

const loadAccounts = async () => {
  try {
    const res = await getAccountList()
    if (res.code === 0 || res.code === 200) {
      accounts.value = res.data?.accounts || []
    }
  } catch {
    // silent
  }
}

const loadDrafts = async () => {
  if (props.accountId === null) {
    drafts.value = []
    return
  }
  loading.value = true
  try {
    const res = await getDraftList(props.accountId, 0)
    if (res.code === 0 || res.code === 200) {
      drafts.value = res.data?.list || []
    }
  } catch {
    // silent
  } finally {
    loading.value = false
  }
}

// 单条草稿：点击行 -> 进入编辑（打开 PublishDialog）
const handleSelect = (draft: PublishDraft) => {
  if (draft.id == null) return
  selectedDraftId.value = draft.id
  emit('edit-draft', draft.id)
}

const handleDelete = async (draftId: number) => {
  try {
    await showConfirm('确定要删除这个草稿吗？', '删除确认')
    const res = await apiDeleteDraft(draftId)
    if (res.code === 0 || res.code === 200) {
      showSuccess('草稿已删除')
      if (selectedDraftId.value === draftId) selectedDraftId.value = null
      await loadDrafts()
    } else {
      throw new Error(res.msg || '删除失败')
    }
  } catch (e: any) {
    if (e === 'cancel') return
    showError('删除失败: ' + (e?.message || '未知错误'))
  }
}

// DraftList 批量发布
const handleBatchPublish = (payload: { draftIds: number[]; targetAccountIds: number[] }) => {
  startBatchPublish(payload.draftIds, payload.targetAccountIds)
}

const startBatchPublish = async (draftIds: number[], targets: number[]) => {
  if (draftIds.length === 0 || targets.length === 0) return
  batchPublishing.value = true
  batchProgress.value = null
  try {
    const res = await batchPublishDrafts({ draftIds, targetAccountIds: targets })
    if (res.code !== 0 && res.code !== 200) {
      throw new Error(res.msg || '创建批量发布任务失败')
    }
    const batchId = res.data?.batchId
    if (!batchId) throw new Error('未获取到批次ID')
    await pollBatchProgress(batchId)
  } catch (e: any) {
    showError('批量发布失败: ' + (e?.message || '未知错误'))
    batchPublishing.value = false
  }
}

const pollBatchProgress = async (batchId: string) => {
  const fetchOnce = async () => {
    try {
      const res = await getBatchPublishProgress(batchId)
      if (res.code === 0 || res.code === 200) {
        batchProgress.value = res.data || null
        if (res.data && ['completed', 'failed', 'interrupted'].includes(res.data.status)) {
          stopPolling()
          batchPublishing.value = false
          const ok = res.data.successCount || 0
          const fail = res.data.failedCount || 0
          if (fail === 0) showSuccess(`批量发布完成，成功 ${ok} 条`)
          else showError(`批量发布完成：成功 ${ok} 条，失败 ${fail} 条`)
          return
        }
      } else if (res.msg && res.msg.includes('不存在')) {
        stopPolling()
        batchPublishing.value = false
        showError('批量任务已过期，请重新发起')
        return
      }
    } catch {
      stopPolling()
      batchPublishing.value = false
      showError('查询进度失败')
    }
  }
  await fetchOnce()
  if (batchPublishing.value) {
    batchPollingTimer.value = window.setInterval(fetchOnce, 3000)
  }
}

const stopPolling = () => {
  if (batchPollingTimer.value !== null) {
    clearInterval(batchPollingTimer.value)
    batchPollingTimer.value = null
  }
}

const closeBatchProgress = () => {
  stopPolling()
  batchProgress.value = null
  batchPublishing.value = false
}

const batchProgressPercent = computed(() => {
  const p = batchProgress.value
  if (!p || !p.total) return 0
  return Math.round(((p.successCount + p.failedCount) / p.total) * 100)
})

const refresh = () => loadDrafts()
defineExpose({ refresh })

// 新建草稿
const showPublishDialog = ref(false)
const openNewDraft = () => {
  selectedDraftId.value = null
  showPublishDialog.value = true
}

const onPublishSaved = async () => {
  await loadDrafts()
}

onMounted(() => {
  loadAccounts()
  loadDrafts()
})

watch(() => props.accountId, () => {
  selectedDraftId.value = null
  loadDrafts()
})

onBeforeUnmount(() => {
  stopPolling()
})
</script>

<template>
  <div class="draft-manage">
    <div class="draft-manage__header">
      <div class="draft-manage__title-row">
        <h2 class="draft-manage__title">草稿管理</h2>
        <span v-if="drafts.length > 0" class="draft-manage__count">共 {{ drafts.length }} 条</span>
      </div>
      <button
        class="draft-manage__new-btn"
        :disabled="accountId === null"
        @click="openNewDraft"
      >
        <IconPlus />
        <span>新建草稿</span>
      </button>
    </div>

    <div class="draft-manage__body" :class="{ 'draft-manage__body--loading': loading }">
      <DraftList
        :drafts="drafts"
        :selected-draft-id="selectedDraftId"
        :accounts="accounts"
        :owner-account-id="accountId"
        @select="handleSelect"
        @delete="handleDelete"
        @batch-publish="handleBatchPublish"
      />

      <div v-if="!loading && drafts.length === 0" class="draft-manage__empty">
        <svg width="40" height="40" viewBox="0 0 24 24" fill="none">
          <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8l-6-6z" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/>
          <path d="M14 2v6h6M16 13H8M16 17H8M10 9H8" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/>
        </svg>
        <span>暂无草稿，点击「新建草稿」开始上架</span>
      </div>
    </div>

    <!-- 内嵌发布浮窗（新建草稿） -->
    <PublishDialog
      v-model="showPublishDialog"
      :account-id="accountId"
      @publish-success="loadDrafts"
      @saved="onPublishSaved"
    />

    <!-- 批量发布进度 -->
    <Transition name="publish-preview">
      <div v-if="batchProgress" class="batch-progress-overlay" @click.stop>
        <div class="batch-progress-modal">
          <div class="batch-progress__title">批量发布进度</div>
          <div class="batch-progress__bar-wrap">
            <div class="batch-progress__bar" :style="{ width: `${batchProgressPercent}%` }"></div>
          </div>
          <div class="batch-progress__stats">
            <span>总数 {{ batchProgress.total }}</span>
            <span class="batch-progress__ok">成功 {{ batchProgress.successCount }}</span>
            <span class="batch-progress__fail">失败 {{ batchProgress.failedCount }}</span>
            <span>待发 {{ batchProgress.pendingCount }}</span>
          </div>
          <div class="batch-progress__status">
            状态：{{ batchProgress.status === 'running' ? '进行中...' : batchProgress.status }}
          </div>
          <div class="batch-progress__actions">
            <button v-if="batchProgress.status === 'running'" class="draft-manage__btn draft-manage__btn--cancel" @click="closeBatchProgress">
              后台执行
            </button>
            <button v-else class="draft-manage__btn draft-manage__btn--primary" @click="closeBatchProgress">
              完成
            </button>
          </div>
        </div>
      </div>
    </Transition>
  </div>
</template>

<style scoped>
.draft-manage {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 16px;
  padding-bottom: 24px;
  min-height: 100%;
}

.draft-manage__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.draft-manage__title-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.draft-manage__title {
  font-size: 16px;
  font-weight: 600;
  color: #1c1c1e;
  margin: 0;
}

.draft-manage__count {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  font-size: 11px;
  font-weight: 600;
  color: #8e8e93;
  background: rgba(0, 0, 0, 0.05);
  border-radius: 10px;
}

.draft-manage__new-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 34px;
  padding: 0 14px;
  font-size: 13px;
  font-weight: 500;
  color: #fff;
  background: linear-gradient(135deg, #34C759 0%, #30B350 100%);
  border: none;
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.2s;
}

.draft-manage__new-btn:hover:not(:disabled) {
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(52, 199, 89, 0.3);
}

.draft-manage__new-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.draft-manage__new-btn svg {
  width: 14px;
  height: 14px;
}

.draft-manage__body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.draft-manage__body--loading {
  opacity: 0.5;
  pointer-events: none;
}

.draft-manage__empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 48px 16px;
  color: rgba(142, 142, 147, 0.7);
}

.draft-manage__empty span {
  font-size: 13px;
}

/* Progress modal */
.batch-progress-overlay {
  position: fixed;
  top: 0; left: 0; right: 0; bottom: 0;
  background: rgba(0, 0, 0, 0.35);
  z-index: 950;
  backdrop-filter: blur(4px);
  -webkit-backdrop-filter: blur(4px);
  display: flex;
  align-items: center;
  justify-content: center;
}

.batch-progress-modal {
  width: 360px;
  max-width: 90vw;
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(28px) saturate(1.8);
  -webkit-backdrop-filter: blur(28px) saturate(1.8);
  border: 1px solid rgba(255, 255, 255, 0.75);
  border-radius: 14px;
  box-shadow: 0 16px 48px rgba(0, 0, 0, 0.2);
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.batch-progress__title {
  font-size: 15px;
  font-weight: 600;
  color: #1c1c1e;
  text-align: center;
}

.batch-progress__bar-wrap {
  height: 8px;
  background: rgba(60, 60, 67, 0.12);
  border-radius: 4px;
  overflow: hidden;
}

.batch-progress__bar {
  height: 100%;
  background: linear-gradient(90deg, #0A84FF, #34C759);
  border-radius: 4px;
  transition: width 0.3s ease;
}

.batch-progress__stats {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 12px;
  color: rgba(28, 28, 30, 0.7);
}

.batch-progress__ok {
  color: #34C759;
  font-weight: 600;
}

.batch-progress__fail {
  color: #FF453A;
  font-weight: 600;
}

.batch-progress__status {
  font-size: 12px;
  color: rgba(28, 28, 30, 0.6);
  text-align: center;
}

.batch-progress__actions {
  display: flex;
  justify-content: center;
}

.draft-manage__btn {
  min-width: 120px;
  height: 38px;
  padding: 0 20px;
  font-size: 14px;
  font-weight: 500;
  border-radius: 10px;
  border: none;
  cursor: pointer;
  transition: all 0.2s;
}

.draft-manage__btn--cancel {
  background: rgba(120, 120, 128, 0.12);
  color: rgba(28, 28, 30, 0.55);
}

.draft-manage__btn--primary {
  background: #0A84FF;
  color: #fff;
}

.publish-preview-enter-active,
.publish-preview-leave-active {
  transition: opacity 0.2s ease;
}

.publish-preview-enter-from,
.publish-preview-leave-to {
  opacity: 0;
}
</style>
