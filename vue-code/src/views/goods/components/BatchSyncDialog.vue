<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import {
  batchSaveDrafts,
  batchPublishDrafts,
  getBatchPublishProgress,
  getAddressList,
  type ImageItem,
  type PublishAddressItem,
  type BatchSaveDraftOverride,
  type BatchStatusResp
} from '@/api/publish-draft'
import { showSuccess, showError } from '@/utils'
import type { GoodsItemWithConfig } from '@/api/goods'
import type { Account } from '@/types'

interface Props {
  modelValue: boolean
  sourceAccountId: number | null
  accounts: Account[]
  selectedItems: GoodsItemWithConfig[]
}

interface Emits {
  (e: 'update:modelValue', value: boolean): void
  (e: 'success', draftIds: number[]): void
}

const props = defineProps<Props>()
const emit = defineEmits<Emits>()

const isMobile = ref(false)
const checkScreenSize = () => {
  isMobile.value = window.innerWidth < 768
}

// 通用项
const shippingType = ref(1)
const addressKeyword = ref('')
const addressName = ref('')
const addressSearchKeyword = ref('')

const addresses = ref<PublishAddressItem[]>([])
const addressesLoading = ref(false)
const saving = ref(false)

// 批量发布到闲鱼
const showTargetPopover = ref(false)
const targetAccountIds = ref<number[]>([])
const batchPublishing = ref(false)
const batchProgress = ref<BatchStatusResp | null>(null)
const batchPollingTimer = ref<number | null>(null)

const targetAccounts = computed(() =>
  props.accounts.filter(a => a.id !== props.sourceAccountId)
)

const toggleTarget = (id: number) => {
  const idx = targetAccountIds.value.indexOf(id)
  if (idx >= 0) targetAccountIds.value.splice(idx, 1)
  else targetAccountIds.value.push(id)
}

const openTargetPopover = () => {
  if (validRows.value.length === 0) {
    showError('没有可发布的商品（全部无图）')
    return
  }
  if (targetAccounts.value.length === 0) {
    showError('没有其他可用账号可发布')
    return
  }
  // 默认勾选全部目标账号
  targetAccountIds.value = targetAccounts.value.map(a => a.id)
  showTargetPopover.value = true
}

const closeTargetPopover = () => {
  showTargetPopover.value = false
}

const onPopoverClick = (e: MouseEvent) => {
  e.stopPropagation()
}

interface BatchRow {
  xyGoodId: string
  title: string
  description: string
  price: number | null
  images: ImageItem[]
  coverImageIndex: number
  noImage: boolean
  expanded: boolean
  dirty: boolean
  dragIndex: number | null
  dragOverIndex: number | null
}

const rows = ref<BatchRow[]>([])

// 解析源商品 infoPic -> ImageItem[]
const parseInfoPic = (infoPic: string): ImageItem[] => {
  const result: ImageItem[] = []
  if (!infoPic) return result
  const s = infoPic.trim()
  try {
    if (s.startsWith('[')) {
      const arr = JSON.parse(s) as any[]
      for (const it of arr) {
        const u = it.url ?? it.value
        if (u && String(u).trim()) result.push({ type: 'url', value: String(u) })
      }
      return result
    }
  } catch {
    // fallthrough
  }
  for (const part of s.split(/[,;\s]+/)) {
    if (part.trim()) result.push({ type: 'url', value: part.trim() })
  }
  return result
}

const parseSoldPrice = (p: string | number | null): number | null => {
  if (p === null || p === undefined) return null
  const n = parseFloat(String(p).replace(/[^0-9.\-]/g, ''))
  return isNaN(n) ? null : n
}

const buildRows = () => {
  rows.value = props.selectedItems.map(i => {
    const imgs = parseInfoPic(i.item.infoPic)
    // 单图兜底：coverPic 作为补图来源（仅当 infoPic 为空时）
    const fallback = i.item.coverPic ? [{ type: 'url' as const, value: i.item.coverPic }] : []
    const images = imgs.length > 0 ? imgs : fallback
    return {
      xyGoodId: i.item.xyGoodId,
      title: i.item.title || '',
      description: i.item.detailInfo || '',
      price: parseSoldPrice(i.item.soldPrice),
      images,
      coverImageIndex: 0,
      noImage: images.length === 0,
      expanded: false,
      dirty: false,
      dragIndex: null,
      dragOverIndex: null
    }
  })
}

const validRows = computed(() => rows.value.filter(r => !r.noImage))
const noImageCount = computed(() => rows.value.length - validRows.value.length)
const canSave = computed(() =>
  saving.value === false &&
  validRows.value.length > 0 &&
  !!addressKeyword.value
)

const loadAddresses = async (keyword?: string) => {
  addressesLoading.value = true
  try {
    const res = await getAddressList(keyword)
    if (res.code === 0 || res.code === 200) {
      addresses.value = res.data?.records || []
    }
  } catch {
    // silent
  } finally {
    addressesLoading.value = false
  }
}

const onAddressSearchInput = () => {
  loadAddresses(addressSearchKeyword.value)
}

const handleAddressChange = (e: Event) => {
  const input = e.target as HTMLInputElement
  const matched = addresses.value.find(a => a.name === input.value || a.searchKeyword === input.value)
  addressKeyword.value = matched ? matched.searchKeyword : input.value
  addressName.value = matched ? matched.name : input.value
}

const toggleExpand = (row: BatchRow) => {
  row.expanded = !row.expanded
}

const markDirty = (row: BatchRow) => {
  row.dirty = true
}

// 单项图片拖拽排序
const onItemDragStart = (row: BatchRow, index: number, e: DragEvent) => {
  if (!e.dataTransfer) return
  row.dragIndex = index
  e.dataTransfer.effectAllowed = 'move'
  e.dataTransfer.setData('text/plain', String(index))
}
const onItemDragOver = (row: BatchRow, index: number, e: DragEvent) => {
  e.preventDefault()
  if (e.dataTransfer) e.dataTransfer.dropEffect = 'move'
  row.dragOverIndex = index
}
const onItemDrop = (row: BatchRow, index: number, e: DragEvent) => {
  e.preventDefault()
  e.stopPropagation()
  const from = row.dragIndex
  row.dragIndex = null
  row.dragOverIndex = null
  if (from === null || from === index) return
  const list = row.images.slice()
  const removed = list.splice(from, 1)
  if (removed.length === 0) return
  const moved = removed[0]
  if (moved) list.splice(index, 0, moved)
  row.images = list
  if (row.coverImageIndex === from) row.coverImageIndex = index
  else if (from < row.coverImageIndex && index >= row.coverImageIndex) row.coverImageIndex -= 1
  else if (from > row.coverImageIndex && index <= row.coverImageIndex) row.coverImageIndex += 1
  row.dirty = true
}
const onItemDragEnd = (row: BatchRow) => {
  row.dragIndex = null
  row.dragOverIndex = null
}

const setAsCover = (row: BatchRow, index: number) => {
  row.coverImageIndex = index
  row.dirty = true
}

const handleSave = async () => {
  if (!props.sourceAccountId) {
    showError('请先选择源账号')
    return
  }
  if (!addressKeyword.value) {
    showError('请选择发货地')
    return
  }
  if (validRows.value.length === 0) {
    showError('没有可保存的商品（全部无图）')
    return
  }

  return doSaveDrafts()
}

// 组装 overrides 并调用 batchSaveDrafts，返回 draftIds
const doSaveDrafts = async (): Promise<number[]> => {
  if (!props.sourceAccountId) return []
  const overrides: Record<string, BatchSaveDraftOverride> = {}
  for (const r of validRows.value) {
    if (!r.dirty) continue
    overrides[r.xyGoodId] = {
      title: r.title,
      description: r.description,
      price: r.price,
      images: JSON.stringify(r.images),
      coverImageIndex: r.coverImageIndex
    }
  }

  saving.value = true
  try {
    const res = await batchSaveDrafts({
      sourceAccountId: props.sourceAccountId,
      goodsIds: validRows.value.map(r => r.xyGoodId),
      shippingType: shippingType.value,
      addressKeyword: addressKeyword.value,
      addressName: addressName.value,
      overrides
    })
    if (res.code === 0 || res.code === 200) {
      const ids = res.data?.draftIds || []
      return ids
    }
    throw new Error(res.msg || '保存失败')
  } finally {
    saving.value = false
  }
}

// 批量发布到闲鱼：先存草稿，再批量发布到勾选目标账号
const handleBatchPublish = async () => {
  if (!props.sourceAccountId) {
    showError('请先选择源账号')
    return
  }
  if (!addressKeyword.value) {
    showError('请选择发货地')
    return
  }
  if (validRows.value.length === 0) {
    showError('没有可发布的商品（全部无图）')
    return
  }
  if (targetAccountIds.value.length === 0) {
    showError('请至少选择一个目标账号')
    return
  }

  closeTargetPopover()
  batchPublishing.value = true
  batchProgress.value = null
  try {
    const draftIds = await doSaveDrafts()
    if (draftIds.length === 0) {
      showError('保存草稿失败，无可发布草稿')
      batchPublishing.value = false
      return
    }
    // 草稿保存成功后通知父组件刷新草稿管理
    emit('success', draftIds)
    const res = await batchPublishDrafts({
      draftIds,
      targetAccountIds: [...targetAccountIds.value]
    })
    if (res.code !== 0 && res.code !== 200) {
      throw new Error(res.msg || '创建批量发布任务失败')
    }
    const batchId = res.data?.batchId
    if (!batchId) throw new Error('未获取到批次ID')
    showSuccess(`已保存 ${draftIds.length} 条草稿，开始批量发布`)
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
        if (res.data && (res.data.status === 'completed' || res.data.status === 'failed')) {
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
  emit('update:modelValue', false)
}

const batchProgressPercent = computed(() => {
  const p = batchProgress.value
  if (!p || !p.total) return 0
  return Math.round(((p.successCount + p.failedCount) / p.total) * 100)
})

const handleClose = () => {
  if (batchPublishing.value) {
    showError('批量发布进行中，请等待完成或点击进度弹窗「后台执行」')
    return
  }
  stopPolling()
  batchProgress.value = null
  emit('update:modelValue', false)
}

const handleOverlayClick = (e: MouseEvent) => {
  if ((e.target as HTMLElement).classList.contains('batch-sync-overlay')) {
    handleClose()
  }
}

watch(() => props.modelValue, (val) => {
  if (val) {
    checkScreenSize()
    buildRows()
    loadAddresses()
  }
})

watch(() => props.selectedItems, () => {
  if (props.modelValue) buildRows()
})
</script>

<template>
  <Transition name="batch-sync">
    <div v-if="modelValue" class="batch-sync-overlay" @click="handleOverlayClick">
      <div class="batch-sync-dialog" :class="{ 'batch-sync-dialog--mobile': isMobile }" @click.stop>
        <div class="batch-sync__header">
          <span class="batch-sync__title">批量同步到其他账号</span>
          <button class="batch-sync__close" @click="handleClose">
            <svg width="14" height="14" viewBox="0 0 14 14" fill="none">
              <path d="M1 1L13 13M13 1L1 13" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>
            </svg>
          </button>
        </div>

        <div class="batch-sync__body">
          <!-- 通用项 -->
          <div class="batch-sync__common">
            <div class="batch-sync__section-title">通用项（应用到全部商品）</div>
            <div class="batch-sync__common-grid">
              <div class="batch-sync__field">
                <label>运费</label>
                <select v-model="shippingType" class="batch-sync__select">
                  <option :value="1">包邮</option>
                  <option :value="2">自付</option>
                </select>
              </div>
              <div class="batch-sync__field batch-sync__field--wide">
                <label>
                  发货地
                  <span v-if="addressesLoading" class="batch-sync__hint">加载中...</span>
                </label>
                <input
                  v-model="addressSearchKeyword"
                  type="text"
                  class="batch-sync__input"
                  list="batch-sync-address-options"
                  placeholder="搜索并选择地址"
                  @input="onAddressSearchInput"
                  @change="handleAddressChange"
                />
                <datalist id="batch-sync-address-options">
                  <option v-for="addr in addresses" :key="addr.id ?? addr.searchKeyword" :value="addr.searchKeyword">{{ addr.name }}</option>
                </datalist>
              </div>
            </div>
          </div>

          <!-- 商品列表 -->
          <div class="batch-sync__list">
            <div class="batch-sync__section-title">
              勾选商品（{{ rows.length }}）
              <span v-if="noImageCount > 0" class="batch-sync__warn">无图将跳过 {{ noImageCount }} 条</span>
            </div>

            <div v-if="rows.length === 0" class="batch-sync__empty">未勾选任何商品</div>

            <div v-for="row in rows" :key="row.xyGoodId" class="batch-row" :class="{ 'batch-row--no-image': row.noImage, 'batch-row--expanded': row.expanded }">
              <div class="batch-row__head" @click="toggleExpand(row)">
                <div class="batch-row__cover">
                  <img v-if="row.images[0]" :src="row.images[0].value" />
                  <span v-else class="batch-row__no-img">无图</span>
                </div>
                <div class="batch-row__info">
                  <div class="batch-row__title">{{ row.title || '未命名' }}</div>
                  <div class="batch-row__meta">
                    <span class="batch-row__price">¥{{ row.price ?? '--' }}</span>
                    <span class="batch-row__id">{{ row.xyGoodId }}</span>
                    <span v-if="row.noImage" class="batch-row__tag batch-row__tag--danger">无图片，将无法发布</span>
                  </div>
                </div>
                <button class="batch-row__toggle" :title="row.expanded ? '收起' : '展开微调'">
                  <svg width="16" height="16" viewBox="0 0 24 24" fill="none" :style="{ transform: row.expanded ? 'rotate(180deg)' : '' }">
                    <path d="M6 9l6 6 6-6" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
                  </svg>
                </button>
              </div>

              <div v-if="row.expanded" class="batch-row__edit">
                <div class="batch-row__field">
                  <label>标题</label>
                  <input v-model="row.title" type="text" class="batch-sync__input" maxlength="30" @input="markDirty(row)" />
                </div>
                <div class="batch-row__field">
                  <label>售价</label>
                  <input v-model.number="row.price" type="number" class="batch-sync__input" @input="markDirty(row)" />
                </div>
                <div class="batch-row__field batch-row__field--full">
                  <label>描述</label>
                  <textarea v-model="row.description" class="batch-sync__textarea" rows="2" @input="markDirty(row)"></textarea>
                </div>
                <div class="batch-row__field batch-row__field--full">
                  <label>图片（拖拽排序，点击设为封面）</label>
                  <div class="batch-row__images">
                    <div
                      v-for="(img, idx) in row.images"
                      :key="idx"
                      class="batch-row__img"
                      :class="{ 'batch-row__img--cover': idx === row.coverImageIndex }"
                      draggable="true"
                      @dragstart="onItemDragStart(row, idx, $event)"
                      @dragover="onItemDragOver(row, idx, $event)"
                      @drop="onItemDrop(row, idx, $event)"
                      @dragend="onItemDragEnd(row)"
                      @click="setAsCover(row, idx)"
                    >
                      <img :src="img.value" />
                      <span v-if="idx === row.coverImageIndex" class="batch-row__img-badge">封面</span>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>

        <div class="batch-sync__footer">
          <button class="batch-sync__btn batch-sync__btn--cancel" @click="handleClose">取消</button>
          <div class="batch-sync__footer-right">
            <button
              class="batch-sync__btn batch-sync__btn--draft"
              :disabled="!canSave || saving || batchPublishing"
              @click="handleSave"
            >
              {{ saving ? '保存中...' : `批量保存草稿 (${validRows.length})` }}
            </button>
            <button
              class="batch-sync__btn batch-sync__btn--primary"
              :disabled="!canSave || saving || batchPublishing"
              @click="openTargetPopover"
            >
              批量发布到闲鱼
            </button>
          </div>
        </div>

        <!-- 目标账号选择 popover -->
        <Transition name="popover">
          <div v-if="showTargetPopover" class="batch-target-popover" @click="onPopoverClick">
            <div class="batch-target-popover__head">
              <span>选择发布目标账号</span>
              <button class="batch-target-popover__close" @click="closeTargetPopover">×</button>
            </div>
            <div class="batch-target-popover__body">
              <div class="batch-target-popover__tip">将排除当前账号（{{ validRows.length }} 条草稿 × 勾选账号）</div>
              <label
                v-for="acc in targetAccounts"
                :key="acc.id"
                class="batch-target-popover__item"
                :class="{ 'batch-target-popover__item--on': targetAccountIds.includes(acc.id) }"
              >
                <input
                  type="checkbox"
                  :checked="targetAccountIds.includes(acc.id)"
                  @change="toggleTarget(acc.id)"
                />
                <span>{{ acc.accountNote || acc.unb }}</span>
              </label>
            </div>
            <div class="batch-target-popover__footer">
              <button class="batch-sync__btn batch-sync__btn--cancel" @click="closeTargetPopover">取消</button>
              <button
                class="batch-sync__btn batch-sync__btn--primary"
                :disabled="targetAccountIds.length === 0"
                @click="handleBatchPublish"
              >
                确认发布
              </button>
            </div>
          </div>
        </Transition>
      </div>
    </div>
  </Transition>

  <!-- 批量发布进度 -->
  <Transition name="batch-sync">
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
          <button v-if="batchProgress.status === 'running'" class="batch-sync__btn batch-sync__btn--cancel" @click="closeBatchProgress">
            后台执行
          </button>
          <button v-else class="batch-sync__btn batch-sync__btn--primary" @click="closeBatchProgress">
            完成
          </button>
        </div>
      </div>
    </div>
  </Transition>
</template>

<style scoped>
.batch-sync-overlay {
  position: fixed;
  top: 0; left: 0; right: 0; bottom: 0;
  background: rgba(0, 0, 0, 0.2);
  z-index: 900;
  backdrop-filter: blur(4px);
  -webkit-backdrop-filter: blur(4px);
  display: flex;
  align-items: center;
  justify-content: center;
}

.batch-sync-dialog {
  width: 900px;
  max-width: 90vw;
  max-height: 88vh;
  background: rgba(255, 255, 255, 0.72);
  backdrop-filter: blur(28px) saturate(1.8);
  -webkit-backdrop-filter: blur(28px) saturate(1.8);
  border: 1px solid rgba(255, 255, 255, 0.75);
  border-radius: 14px;
  box-shadow: 0 16px 48px rgba(0, 0, 0, 0.16), 0 2px 8px rgba(0, 0, 0, 0.08);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  animation: batch-in 0.25s cubic-bezier(0.25, 0.1, 0.25, 1);
}

.batch-sync-dialog--mobile {
  width: 100vw;
  max-width: 100vw;
  max-height: 100vh;
  height: 100vh;
  border-radius: 0;
}

@keyframes batch-in {
  from { opacity: 0; transform: scale(0.96) translateY(8px); }
  to { opacity: 1; transform: scale(1) translateY(0); }
}

.batch-sync__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 0.5px solid rgba(60, 60, 67, 0.12);
  flex-shrink: 0;
}

.batch-sync__title {
  font-size: 16px;
  font-weight: 600;
  color: #1c1c1e;
}

.batch-sync__close {
  width: 28px;
  height: 28px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  border: none;
  background: rgba(0, 0, 0, 0.05);
  color: rgba(28, 28, 30, 0.55);
  cursor: pointer;
  transition: all 0.2s;
}

.batch-sync__close:hover {
  background: rgba(0, 0, 0, 0.1);
  color: #1c1c1e;
}

.batch-sync__body {
  flex: 1;
  overflow-y: auto;
  padding: 16px 20px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.batch-sync__section-title {
  font-size: 13px;
  font-weight: 600;
  color: rgba(28, 28, 30, 0.7);
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}

.batch-sync__warn {
  font-size: 12px;
  font-weight: 500;
  color: #FF9F0A;
}

.batch-sync__common {
  background: rgba(255, 255, 255, 0.5);
  border: 1px solid rgba(60, 60, 67, 0.08);
  border-radius: 10px;
  padding: 14px;
}

.batch-sync__common-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.batch-sync__field {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.batch-sync__field--wide {
  grid-column: 1 / -1;
}

.batch-sync__field label {
  font-size: 12px;
  color: rgba(28, 28, 30, 0.6);
}

.batch-sync__hint {
  font-size: 11px;
  color: rgba(28, 28, 30, 0.4);
}

.batch-sync__input,
.batch-sync__select,
.batch-sync__textarea {
  height: 34px;
  padding: 0 10px;
  font-size: 13px;
  border: 1px solid rgba(60, 60, 67, 0.16);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.7);
  color: #1c1c1e;
  outline: none;
  transition: border-color 0.2s;
}

.batch-sync__textarea {
  height: auto;
  padding: 8px 10px;
  resize: vertical;
  font-family: inherit;
}

.batch-sync__input:focus,
.batch-sync__select:focus,
.batch-sync__textarea:focus {
  border-color: #0A84FF;
}

.batch-sync__empty {
  padding: 32px;
  text-align: center;
  color: rgba(142, 142, 147, 0.7);
  font-size: 13px;
}

.batch-row {
  background: rgba(255, 255, 255, 0.5);
  border: 1px solid rgba(60, 60, 67, 0.08);
  border-radius: 10px;
  overflow: hidden;
  transition: border-color 0.2s;
}

.batch-row + .batch-row {
  margin-top: 8px;
}

.batch-row--no-image {
  border-color: rgba(255, 69, 58, 0.4);
  background: rgba(255, 69, 58, 0.04);
}

.batch-row--expanded {
  border-color: rgba(10, 132, 255, 0.3);
}

.batch-row__head {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  cursor: pointer;
}

.batch-row__cover {
  width: 44px;
  height: 44px;
  border-radius: 6px;
  overflow: hidden;
  background: rgba(0, 0, 0, 0.04);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.batch-row__cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.batch-row__no-img {
  font-size: 11px;
  color: #FF453A;
}

.batch-row__info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.batch-row__title {
  font-size: 13px;
  font-weight: 500;
  color: #1c1c1e;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.batch-row__meta {
  display: flex;
  align-items: center;
  gap: 8px;
}

.batch-row__price {
  font-size: 13px;
  font-weight: 600;
  color: #FF453A;
}

.batch-row__id {
  font-size: 11px;
  color: rgba(28, 28, 30, 0.4);
  font-family: 'SF Mono', 'Menlo', monospace;
}

.batch-row__tag {
  font-size: 11px;
  padding: 2px 6px;
  border-radius: 4px;
  white-space: nowrap;
}

.batch-row__tag--danger {
  color: #FF453A;
  background: rgba(255, 69, 58, 0.1);
}

.batch-row__toggle {
  width: 28px;
  height: 28px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: none;
  background: transparent;
  color: rgba(28, 28, 30, 0.5);
  cursor: pointer;
  flex-shrink: 0;
}

.batch-row__edit {
  padding: 12px;
  border-top: 1px solid rgba(60, 60, 67, 0.08);
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.batch-row__field {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.batch-row__field--full {
  grid-column: 1 / -1;
}

.batch-row__field label {
  font-size: 12px;
  color: rgba(28, 28, 30, 0.6);
}

.batch-row__images {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.batch-row__img {
  position: relative;
  width: 60px;
  height: 60px;
  border-radius: 6px;
  overflow: hidden;
  border: 2px solid transparent;
  cursor: pointer;
  background: rgba(0, 0, 0, 0.04);
}

.batch-row__img img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.batch-row__img--cover {
  border-color: #0A84FF;
}

.batch-row__img-badge {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  font-size: 10px;
  color: #fff;
  background: rgba(10, 132, 255, 0.85);
  text-align: center;
  line-height: 16px;
}

.batch-sync__footer {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  padding: 12px 20px;
  border-top: 0.5px solid rgba(60, 60, 67, 0.12);
  flex-shrink: 0;
}

.batch-sync__btn {
  height: 38px;
  padding: 0 20px;
  font-size: 14px;
  font-weight: 500;
  border-radius: 10px;
  border: none;
  cursor: pointer;
  transition: all 0.2s;
}

.batch-sync__btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.batch-sync__btn--cancel {
  background: rgba(120, 120, 128, 0.12);
  color: rgba(28, 28, 30, 0.55);
}

.batch-sync__btn--cancel:hover:not(:disabled) {
  background: rgba(120, 120, 128, 0.2);
}

.batch-sync__btn--primary {
  background: #0A84FF;
  color: #fff;
}

.batch-sync__btn--primary:hover:not(:disabled) {
  background: #0070E0;
}

.batch-sync__btn--primary:active:not(:disabled) {
  transform: scale(0.97);
}

.batch-sync-enter-active,
.batch-sync-leave-active {
  transition: opacity 0.2s ease;
}

.batch-sync-enter-from,
.batch-sync-leave-to {
  opacity: 0;
}

@media screen and (max-width: 768px) {
  .batch-sync__common-grid {
    grid-template-columns: 1fr;
  }
  .batch-row__edit {
    grid-template-columns: 1fr;
  }
  .batch-sync__btn {
    flex: 1;
    height: 44px;
  }
  .batch-sync__footer {
    padding: 12px 16px;
    padding-bottom: max(12px, env(safe-area-inset-bottom, 12px));
  }
}

/* Footer right group */
.batch-sync__footer-right {
  display: flex;
  gap: 8px;
}

.batch-sync__btn--draft {
  background: rgba(10, 132, 255, 0.1);
  color: #0A84FF;
  border: 1px solid rgba(10, 132, 255, 0.25);
}

.batch-sync__btn--draft:hover:not(:disabled) {
  background: rgba(10, 132, 255, 0.18);
}

/* Target account popover */
.batch-target-popover {
  position: absolute;
  bottom: 64px;
  right: 20px;
  width: 260px;
  background: rgba(255, 255, 255, 0.97);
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
  from { opacity: 0; transform: translateY(6px); }
  to { opacity: 1; transform: translateY(0); }
}

.batch-target-popover__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  font-size: 13px;
  font-weight: 600;
  color: #1c1c1e;
  border-bottom: 0.5px solid rgba(60, 60, 67, 0.1);
}

.batch-target-popover__close {
  border: none;
  background: transparent;
  font-size: 18px;
  color: rgba(28, 28, 30, 0.5);
  cursor: pointer;
  line-height: 1;
}

.batch-target-popover__body {
  max-height: 220px;
  overflow-y: auto;
  padding: 6px 0;
}

.batch-target-popover__tip {
  padding: 6px 12px;
  font-size: 11px;
  color: rgba(28, 28, 30, 0.5);
}

.batch-target-popover__item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  font-size: 13px;
  color: #1c1c1e;
  cursor: pointer;
  transition: background 0.15s;
}

.batch-target-popover__item:hover {
  background: rgba(0, 0, 0, 0.03);
}

.batch-target-popover__item--on {
  background: rgba(10, 132, 255, 0.06);
}

.batch-target-popover__item input {
  width: 15px;
  height: 15px;
  accent-color: #0A84FF;
  cursor: pointer;
}

.batch-target-popover__footer {
  display: flex;
  gap: 8px;
  padding: 10px 12px;
  border-top: 0.5px solid rgba(60, 60, 67, 0.1);
}

.batch-target-popover__footer .batch-sync__btn {
  flex: 1;
  height: 32px;
  font-size: 13px;
}

.popover-enter-active,
.popover-leave-active {
  transition: opacity 0.18s ease, transform 0.18s ease;
}

.popover-enter-from,
.popover-leave-to {
  opacity: 0;
  transform: translateY(6px);
}

/* Batch progress modal */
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

.batch-progress__actions .batch-sync__btn {
  min-width: 120px;
}
</style>
