<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import type { PublishDraft } from '@/api/publish-draft'
import type { Account } from '@/types'

interface Props {
  drafts: PublishDraft[]
  selectedDraftId?: number | null
  accounts?: Account[]
  ownerAccountId?: number | null
}

interface Emits {
  (e: 'select', draft: PublishDraft): void
  (e: 'delete', draftId: number): void
  (e: 'selection-change', ids: number[]): void
  (e: 'batch-publish', payload: { draftIds: number[]; targetAccountIds: number[] }): void
}

const props = defineProps<Props>()
const emit = defineEmits<Emits>()

// 多选
const selectedIds = ref<Set<number>>(new Set())

const emitSelection = () => {
  emit('selection-change', Array.from(selectedIds.value))
}

const toggleRow = (id: number, checked: boolean) => {
  if (checked) selectedIds.value.add(id)
  else selectedIds.value.delete(id)
  emitSelection()
}

const onRowCheck = (e: Event, id: number) => {
  e.stopPropagation()
  const checked = (e.target as HTMLInputElement).checked
  toggleRow(id, checked)
}

const allSelected = computed(() =>
  props.drafts.length > 0 && props.drafts.every(d => d.id != null && selectedIds.value.has(d.id))
)

const someSelected = computed(() =>
  props.drafts.some(d => d.id != null && selectedIds.value.has(d.id)) && !allSelected.value
)

const toggleAll = (e: Event) => {
  const checked = (e.target as HTMLInputElement).checked
  if (checked) {
    props.drafts.forEach(d => { if (d.id != null) selectedIds.value.add(d.id) })
  } else {
    selectedIds.value.clear()
  }
  emitSelection()
}

// 切换账号/草稿列表变化时清空选择
watch(() => props.ownerAccountId, () => {
  selectedIds.value.clear()
  emitSelection()
})

// 目标账号 popover
const showTargetPopover = ref(false)
const targetAccountIds = ref<Set<number>>(new Set())

const targetAccounts = computed(() =>
  (props.accounts || []).filter(a => a.id !== props.ownerAccountId)
)

const toggleTarget = (id: number) => {
  if (targetAccountIds.value.has(id)) targetAccountIds.value.delete(id)
  else targetAccountIds.value.add(id)
}

const openTargetPopover = () => {
  if (selectedIds.value.size === 0) return
  // 默认勾选全部目标账号
  targetAccountIds.value = new Set(targetAccounts.value.map(a => a.id))
  showTargetPopover.value = true
}

const confirmPublish = () => {
  const draftIds = Array.from(selectedIds.value)
  const targets = Array.from(targetAccountIds.value)
  if (draftIds.length === 0 || targets.length === 0) return
  showTargetPopover.value = false
  emit('batch-publish', { draftIds, targetAccountIds: targets })
}

const closePopover = () => {
  showTargetPopover.value = false
}

const onPopoverClick = (e: MouseEvent) => {
  e.stopPropagation()
}

const formatTime = (time?: string) => {
  if (!time) return ''
  const d = new Date(time)
  const now = new Date()
  const diff = now.getTime() - d.getTime()
  if (diff < 60000) return '刚刚'
  if (diff < 3600000) return `${Math.floor(diff / 60000)}分钟前`
  if (diff < 86400000) return `${Math.floor(diff / 3600000)}小时前`
  const month = (d.getMonth() + 1).toString().padStart(2, '0')
  const day = d.getDate().toString().padStart(2, '0')
  const hours = d.getHours().toString().padStart(2, '0')
  const minutes = d.getMinutes().toString().padStart(2, '0')
  if (d.getFullYear() === now.getFullYear()) return `${month}-${day} ${hours}:${minutes}`
  return `${d.getFullYear()}-${month}-${day} ${hours}:${minutes}`
}
</script>

<template>
  <div class="draft-list">
    <div class="draft-list__header">
      <div class="draft-list__header-left">
        <input
          type="checkbox"
          class="draft-list__check-all"
          :checked="allSelected"
          :indeterminate.prop="someSelected"
          @click="toggleAll"
        />
        <span class="draft-list__title">草稿箱</span>
        <span class="draft-list__count">{{ drafts.length }}</span>
      </div>
      <div class="draft-list__header-right">
        <button
          class="draft-list__publish-btn"
          :disabled="selectedIds.size === 0"
          @click="openTargetPopover"
          :title="selectedIds.size === 0 ? '请先勾选草稿' : '发布到选中账号'"
        >
          发布到选中账号{{ selectedIds.size > 0 ? `(${selectedIds.size})` : '' }}
        </button>
      </div>
    </div>

    <!-- 目标账号 popover -->
    <Transition name="popover">
      <div v-if="showTargetPopover" class="target-popover" @click="onPopoverClick">
        <div class="target-popover__head">
          <span>选择目标账号</span>
          <button class="target-popover__close" @click="closePopover">×</button>
        </div>
        <div class="target-popover__body">
          <div v-if="targetAccounts.length === 0" class="target-popover__empty">
            没有其他可用账号
          </div>
          <label
            v-for="acc in targetAccounts"
            :key="acc.id"
            class="target-popover__item"
            :class="{ 'target-popover__item--on': targetAccountIds.has(acc.id) }"
          >
            <input
              type="checkbox"
              :checked="targetAccountIds.has(acc.id)"
              @change="toggleTarget(acc.id)"
            />
            <span>{{ acc.accountNote || acc.unb }}</span>
          </label>
        </div>
        <div class="target-popover__footer">
          <button class="target-popover__btn target-popover__btn--cancel" @click="closePopover">取消</button>
          <button
            class="target-popover__btn target-popover__btn--primary"
            :disabled="targetAccountIds.size === 0"
            @click="confirmPublish"
          >
            确认发布
          </button>
        </div>
      </div>
    </Transition>

    <div v-if="drafts.length === 0" class="draft-list__empty">
      <svg width="32" height="32" viewBox="0 0 24 24" fill="none">
        <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8l-6-6z" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/>
        <path d="M14 2v6h6M16 13H8M16 17H8M10 9H8" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/>
      </svg>
      <span>暂无草稿</span>
    </div>

    <div v-else class="draft-list__items">
      <div
        v-for="draft in drafts"
        :key="draft.id"
        class="draft-item"
        :class="{ 'draft-item--selected': draft.id === selectedDraftId, 'draft-item--checked': draft.id != null && selectedIds.has(draft.id) }"
        @click="emit('select', draft)"
      >
        <input
          type="checkbox"
          class="draft-item__check"
          :checked="draft.id != null && selectedIds.has(draft.id)"
          @click="onRowCheck($event, draft.id!)"
        />
        <div class="draft-item__content">
          <span class="draft-item__name">{{ draft.title || '未命名草稿' }}</span>
          <span class="draft-item__time">{{ formatTime(draft.updatedTime) }}</span>
          <span v-if="draft.errorMessage" class="draft-item__error" :title="draft.errorMessage">
            上次失败：{{ draft.errorMessage }}
          </span>
        </div>
        <button
          class="draft-item__delete"
          title="删除草稿"
          @click.stop="emit('delete', draft.id!)"
        >
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none">
            <path d="M3 6h18M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2m3 0v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6h14zM10 11v6M14 11v6" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/>
          </svg>
        </button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.draft-list {
  background: rgba(255,255,255,0.55);
  backdrop-filter: blur(28px) saturate(1.8);
  -webkit-backdrop-filter: blur(28px) saturate(1.8);
  border: 1px solid rgba(255,255,255,0.75);
  border-radius: 14px;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  position: relative;
}

.draft-list__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  padding: 12px 14px;
  border-bottom: 0.5px solid rgba(60,60,67,.12);
  flex-shrink: 0;
}

.draft-list__header-left {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.draft-list__header-right {
  flex-shrink: 0;
}

.draft-list__check-all,
.draft-item__check {
  width: 15px;
  height: 15px;
  cursor: pointer;
  accent-color: #0A84FF;
  margin: 0;
  flex-shrink: 0;
}

.draft-list__title {
  font-size: 14px;
  font-weight: 600;
  color: #1d1d1f;
}

.draft-list__count {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  font-size: 11px;
  font-weight: 600;
  color: #8e8e93;
  background: rgba(0,0,0,0.05);
  border-radius: 10px;
}

.draft-list__publish-btn {
  font-size: 12px;
  font-weight: 500;
  color: #0A84FF;
  background: rgba(10, 132, 255, 0.1);
  border: none;
  border-radius: 6px;
  padding: 5px 10px;
  cursor: pointer;
  white-space: nowrap;
  transition: background 0.2s;
}

.draft-list__publish-btn:hover:not(:disabled) {
  background: rgba(10, 132, 255, 0.18);
}

.draft-list__publish-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.draft-list__empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 32px 16px;
  color: rgba(142,142,147,0.6);
}

.draft-list__empty svg {
  opacity: 0.5;
}

.draft-list__empty span {
  font-size: 13px;
}

.draft-list__items {
  display: flex;
  flex-direction: column;
  max-height: 320px;
  overflow-y: auto;
  -webkit-overflow-scrolling: touch;
  scrollbar-width: thin;
  scrollbar-color: rgba(0,0,0,0.08) transparent;
}

.draft-list__items::-webkit-scrollbar {
  width: 4px;
}

.draft-list__items::-webkit-scrollbar-thumb {
  background: rgba(0,0,0,0.08);
  border-radius: 2px;
}

.draft-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 14px;
  cursor: pointer;
  transition: background 0.2s cubic-bezier(0.25, 0.1, 0.25, 1);
  border-left: 3px solid transparent;
  -webkit-tap-highlight-color: transparent;
}

.draft-item:not(:last-child) {
  border-bottom: 0.5px solid rgba(60,60,67,.08);
}

.draft-item--selected {
  border-left-color: #0A84FF;
  background: rgba(10,132,255,0.06);
}

.draft-item--checked {
  background: rgba(10,132,255,0.04);
}

@media (hover: hover) {
  .draft-item:hover {
    background: rgba(0,0,0,0.03);
  }

  .draft-item--selected:hover {
    background: rgba(10,132,255,0.09);
  }
}

.draft-item__content {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.draft-item__name {
  font-size: 13px;
  font-weight: 500;
  color: #1d1d1f;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.draft-item__time {
  font-size: 12px;
  color: #8e8e93;
}

.draft-item__error {
  font-size: 11px;
  color: #d70015;
  line-height: 1.3;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  word-break: break-all;
}

.draft-item__delete {
  width: 28px;
  height: 28px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  border: none;
  background: transparent;
  color: rgba(142,142,147,0.6);
  cursor: pointer;
  opacity: 0;
  transition: all 0.2s cubic-bezier(0.25, 0.1, 0.25, 1);
  flex-shrink: 0;
}

@media (hover: hover) {
  .draft-item:hover .draft-item__delete {
    opacity: 1;
  }

  .draft-item__delete:hover {
    background: rgba(255,59,48,0.1);
    color: #FF453A;
  }
}

.draft-item__delete:active {
  transform: scale(0.9);
}

.draft-item--selected .draft-item__delete,
.draft-item--checked .draft-item__delete {
  opacity: 0.5;
}

@media (hover: hover) {
  .draft-item--selected:hover .draft-item__delete,
  .draft-item--checked:hover .draft-item__delete {
    opacity: 1;
  }
}

/* Target account popover */
.target-popover {
  position: absolute;
  top: 44px;
  right: 10px;
  width: 220px;
  background: rgba(255, 255, 255, 0.95);
  backdrop-filter: blur(28px) saturate(1.8);
  -webkit-backdrop-filter: blur(28px) saturate(1.8);
  border: 1px solid rgba(60, 60, 67, 0.12);
  border-radius: 10px;
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.16);
  z-index: 20;
  overflow: hidden;
  animation: pop-in 0.18s cubic-bezier(0.25, 0.1, 0.25, 1);
}

@keyframes pop-in {
  from { opacity: 0; transform: translateY(-6px); }
  to { opacity: 1; transform: translateY(0); }
}

.target-popover__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  font-size: 13px;
  font-weight: 600;
  color: #1c1c1e;
  border-bottom: 0.5px solid rgba(60, 60, 67, 0.1);
}

.target-popover__close {
  border: none;
  background: transparent;
  font-size: 18px;
  color: rgba(28, 28, 30, 0.5);
  cursor: pointer;
  line-height: 1;
}

.target-popover__body {
  max-height: 200px;
  overflow-y: auto;
  padding: 6px 0;
}

.target-popover__empty {
  padding: 16px 12px;
  text-align: center;
  font-size: 12px;
  color: rgba(142, 142, 147, 0.8);
}

.target-popover__item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  font-size: 13px;
  color: #1c1c1e;
  cursor: pointer;
  transition: background 0.15s;
}

.target-popover__item:hover {
  background: rgba(0, 0, 0, 0.03);
}

.target-popover__item--on {
  background: rgba(10, 132, 255, 0.06);
}

.target-popover__item input {
  width: 15px;
  height: 15px;
  accent-color: #0A84FF;
  cursor: pointer;
}

.target-popover__footer {
  display: flex;
  gap: 8px;
  padding: 10px 12px;
  border-top: 0.5px solid rgba(60, 60, 67, 0.1);
}

.target-popover__btn {
  flex: 1;
  height: 32px;
  border: none;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s;
}

.target-popover__btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.target-popover__btn--cancel {
  background: rgba(120, 120, 128, 0.12);
  color: rgba(28, 28, 30, 0.55);
}

.target-popover__btn--primary {
  background: #0A84FF;
  color: #fff;
}

.popover-enter-active,
.popover-leave-active {
  transition: opacity 0.18s ease, transform 0.18s ease;
}

.popover-enter-from,
.popover-leave-to {
  opacity: 0;
  transform: translateY(-6px);
}
</style>
