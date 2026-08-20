<script setup lang="ts">
import { ref, watch, computed, onMounted, onBeforeUnmount } from 'vue'
import {
  saveDraft as apiSaveDraft,
  getDraftList,
  getDraft,
  deleteDraft as apiDeleteDraft,
  publishFromDraftAsync,
  uploadImage,
  uploadImageFromUrl,
  getRemoteAddressList,
  batchPublishDrafts,
  getBatchPublishProgress,
  aiOptimize,
  type XianyuPoiAddress,
  type ImageItem,
  type PublishSpecGroup,
  type PublishDraft,
  type BatchStatusResp,
  type AiOptimizeResp
} from '@/api/publish-draft'
import { getTask } from '@/api/tasks'
import { getAccountList } from '@/api/account'
import { showSuccess, showError, showWarning, showConfirm } from '@/utils'
import type { Account } from '@/types'

export interface PublishPrefill {
  title?: string
  description?: string
  price?: number | null
  categoryName?: string
  conditionName?: string
  imageUrl?: string
  imageUrls?: string[]
}

interface Props {
  modelValue: boolean
  accountId: number | null
  /** 商机发现场景传入的 AI 预填数据 */
  prefill?: PublishPrefill | null
  /**
   * 额外目标账号（不含当前 accountId）。
   * 仅当存在“除当前账号以外”的目标时才走批量发布；
   * 商机发现即使只选当前账号，也应走单草稿发布路径。
   */
  defaultTargetAccountIds?: number[]
  /** 编辑已有草稿ID（草稿管理子页点击编辑时传入） */
  editDraftId?: number | null
}

interface Emits {
  (e: 'update:modelValue', value: boolean): void
  (e: 'publish-success', result: { itemUrl?: string; itemId?: string }): void
  (e: 'saved'): void
}

const props = defineProps<Props>()
const emit = defineEmits<Emits>()

const isMobile = ref(false)
const checkScreenSize = () => {
  isMobile.value = window.innerWidth < 768
}

const cities = [
  '北京', '上海', '广州', '深圳', '杭州',
  '南京', '成都', '武汉', '西安', '苏州'
]

// 地址池（复用后端 /api/publish/addresses）
const addresses = ref<XianyuPoiAddress[]>([])
const addressesLoading = ref(false)

const title = ref('')
const description = ref('')
const price = ref<number | null>(null)
const originalPrice = ref<number | null>(null)
const images = ref<ImageItem[]>([])
const coverImageIndex = ref(0)
const categoryId = ref('')
const categoryName = ref('')
const brand = ref('')
const shippingType = ref(1)
const addressKeyword = ref('')
const addressName = ref('')
const addressSnapshot = ref<XianyuPoiAddress | null>(null)
const remark = ref('')
const specGroups = ref<PublishSpecGroup[]>([])
const specTypeOptions = ['颜色', '尺码', '容量', '份数', '大小', '高度', '总量']
const specImageConfirmIndex = ref<number | null>(null)
const specImageInputRef = ref<HTMLInputElement | null>(null)
const specImageTarget = ref<{ groupIndex: number; valueIndex: number } | null>(null)

const draftList = ref<PublishDraft[]>([])
const selectedDraftId = ref<number | null>(null)
const saving = ref(false)
const publishing = ref(false)
const uploading = ref(false)
const isDirty = ref(false)
const fileInputRef = ref<HTMLInputElement | null>(null)

// 图片拖拽排序
const dragIndex = ref<number | null>(null)
const dragOverIndex = ref<number | null>(null)

// 大图预览
const previewSrc = ref('')

// URL 图片输入
const urlInput = ref('')
const urlAdding = ref(false)

// 多账号发布：目标账号 + 批量进度
const accounts = ref<Account[]>([])
const targetAccountIds = ref<number[]>([])
const batchProgress = ref<BatchStatusResp | null>(null)
const batchPollingTimer = ref<number | null>(null)
const batchPublishing = ref(false)

// AI 优化
const aiOptimizing = ref(false)
const aiResult = ref<AiOptimizeResp | null>(null)

const titleLength = computed(() => title.value.length)

const resetForm = () => {
  title.value = ''
  description.value = ''
  price.value = null
  originalPrice.value = null
  images.value = []
  coverImageIndex.value = 0
  categoryId.value = ''
  categoryName.value = ''
  brand.value = ''
  shippingType.value = 1
  addressKeyword.value = ''
  addressName.value = ''
  addressSnapshot.value = null
  remark.value = ''
  specGroups.value = []
  selectedDraftId.value = null
  isDirty.value = false
  previewSrc.value = ''
  urlInput.value = ''
}

const validate = (): string | null => {
  if (props.accountId === null || props.accountId <= 0) return '请先选择闲鱼账号'
  if (!title.value.trim()) return '请输入商品标题'
  if (title.value.length > 30) return '标题不能超过30字'
  if (price.value === null || price.value <= 0) return '请输入有效的售价'
  if (images.value.length === 0) return '请至少上传一张图片'
  if (!addressKeyword.value) return '请选择发货地'
  const usedNames = new Set<string>()
  for (const group of specGroups.value) {
    if (!group.name) return '请选择规格类型'
    if (usedNames.has(group.name)) return '规格类型不能重复'
    usedNames.add(group.name)
    if (!group.values.some(value => value.trim())) return `请至少填写一个${group.name}规格值`
  }
  return null
}

const getFormData = (): PublishDraft => ({
  id: selectedDraftId.value ?? undefined,
  xianyuAccountId: props.accountId ?? 0,
  title: title.value.trim(),
  description: description.value,
  price: price.value,
  originalPrice: originalPrice.value,
  images: images.value,
  coverImageIndex: coverImageIndex.value,
  categoryId: categoryId.value,
  categoryName: categoryName.value,
  brand: brand.value,
  shippingType: shippingType.value,
  addressKeyword: addressKeyword.value,
  addressName: addressName.value,
  addressSnapshot: addressSnapshot.value,
  remark: remark.value,
  specGroups: specGroups.value.map(group => {
    const kept = group.values.map((value, index) => ({ value: value.trim(), image: group.valueImages[index] || null })).filter(item => item.value)
    return { ...group, values: kept.map(item => item.value), valueImages: kept.map(item => item.image) }
  })
})

const loadDrafts = async () => {
  try {
    if (props.accountId === null) return
    const res = await getDraftList(props.accountId, 0)
    if (res.code === 0 || res.code === 200) {
      draftList.value = res.data?.list || []
    }
  } catch {
    // silent
  }
}

// 草稿切换前若有未保存改动需二次确认（PRD 3.8.1）
const loadDraft = async (draft: PublishDraft) => {
  if (isDirty.value) {
    try {
      await showConfirm('有未保存的更改，确定切换草稿吗？', '切换确认')
    } catch {
      return
    }
  }
  selectedDraftId.value = draft.id ?? null
  title.value = draft.title
  description.value = draft.description
  price.value = draft.price
  originalPrice.value = draft.originalPrice
  images.value = [...draft.images]
  coverImageIndex.value = draft.coverImageIndex
  categoryId.value = draft.categoryId
  categoryName.value = draft.categoryName
  brand.value = draft.brand
  shippingType.value = draft.shippingType
  addressKeyword.value = draft.addressKeyword
  addressName.value = draft.addressName
  addressSnapshot.value = draft.addressSnapshot || null
  remark.value = draft.remark
  specGroups.value = (draft.specGroups || []).map(group => ({ ...group, values: [...group.values], valueImages: [...(group.valueImages || group.values.map(() => null))] }))
  isDirty.value = false
}

const saveDraft = async () => {
  const err = validate()
  if (err) {
    showError(err)
    return
  }
  saving.value = true
  try {
    const data = getFormData()
    const res = await apiSaveDraft(data)
    if (res.code === 0 || res.code === 200) {
      showSuccess('草稿已保存')
      isDirty.value = false
      await loadDrafts()
      selectedDraftId.value = res.data ?? selectedDraftId.value
      emit('saved')
    } else {
      throw new Error(res.msg || '保存失败')
    }
  } catch (e: any) {
    showError('保存失败: ' + e.message)
  } finally {
    saving.value = false
  }
}

/**
 * 解析实际发布目标：
 * - 弹窗 chips 里的 targetAccountIds 是“额外账号”
 * - 当前 props.accountId 始终是主账号
 * 只有存在额外账号时才走 batch；否则单发主账号。
 */
const resolvePublishTargets = (): number[] => {
  const main = props.accountId
  const extras = targetAccountIds.value.filter(id => id !== main)
  if (main == null || main <= 0) return extras
  if (extras.length === 0) return [main]
  // 批量：主账号 + 额外账号，保持主账号优先
  return [main, ...extras]
}

const handlePublish = async () => {
  const err = validate()
  if (err) {
    showError(err)
    return
  }
  publishing.value = true
  try {
    // 无论新建还是编辑，都先保存当前表单，避免发布数据库中的旧版本。
    const saveRes = await apiSaveDraft(getFormData())
    if (saveRes.code !== 0 && saveRes.code !== 200) {
      throw new Error(saveRes.msg || '保存草稿失败')
    }
    const draftId = saveRes.data!
    selectedDraftId.value = draftId

    const targets = resolvePublishTargets()
    // 多账号（主账号 + 额外账号）-> 批量；单账号 -> 单草稿发布，对齐草稿箱重发成功路径
    if (targets.length > 1) {
      publishing.value = false
      await loadDrafts()
      await startBatchPublish([draftId!], targets)
      return
    }

    // 单账号 -> 现有发布流
    const res = await publishFromDraftAsync(draftId)
    if (res.code === 0 || res.code === 200) {
      const task = await waitForPublishTask(res.data!)
      if (task.status !== 'completed') {
        throw new Error(task.errorMessage || '发布失败')
      }
      showSuccess('发布成功')
      isDirty.value = false
      emit('publish-success', { itemUrl: task.resultData || undefined })
      handleClose()
      await loadDrafts()
    } else {
      throw new Error(res.msg || '发布失败')
    }
  } catch (e: any) {
    showError('发布失败: ' + e.message)
    await loadDrafts()
  } finally {
    publishing.value = false
  }
}

const waitForPublishTask = async (taskId: string) => {
  const deadline = Date.now() + 10 * 60 * 1000
  while (Date.now() < deadline) {
    const res = await getTask(taskId)
    if (res.code !== 0 && res.code !== 200) {
      throw new Error(res.msg || '查询发布任务失败')
    }
    if (res.data && ['completed', 'failed', 'interrupted'].includes(res.data.status)) {
      return res.data
    }
    await new Promise(resolve => window.setTimeout(resolve, 2000))
  }
  throw new Error('发布任务等待超时，请到任务中心查看结果')
}

const handleDeleteDraft = async (draftId: number) => {
  try {
    await showConfirm('确定要删除这个草稿吗？', '删除确认')
    const res = await apiDeleteDraft(draftId)
    if (res.code === 0 || res.code === 200) {
      showSuccess('草稿已删除')
      if (selectedDraftId.value === draftId) {
        resetForm()
      }
      await loadDrafts()
    } else {
      throw new Error(res.msg || '删除失败')
    }
  } catch (e: any) {
    if (e === 'cancel') return
    showError('删除失败: ' + e.message)
  }
}

const handleAddressChange = (e: Event) => {
  const select = e.target as HTMLSelectElement
  const matched = addresses.value.find(a => (a.poiId || `${a.poi}|${a.address}`) === select.value)
  addressKeyword.value = matched?.poi || ''
  addressName.value = matched ? `${matched.poi}｜${matched.address}` : ''
  addressSnapshot.value = matched || null
  isDirty.value = true
}

const selectedAddressKey = computed(() => {
  const matched = addresses.value.find(a => a.poi === addressKeyword.value)
  return matched ? (matched.poiId || `${matched.poi}|${matched.address}`) : ''
})

const groupedAddresses = computed(() => {
  const order = ['当前选中', '常用地址', '附近地址', '地址池', '默认地址']
  const groups = new Map<string, XianyuPoiAddress[]>()
  for (const address of addresses.value) {
    const group = address.group || '其他地址'
    if (!groups.has(group)) groups.set(group, [])
    groups.get(group)!.push(address)
  }
  return [...groups.entries()]
    .sort(([a], [b]) => {
      const ai = order.indexOf(a)
      const bi = order.indexOf(b)
      return (ai < 0 ? order.length : ai) - (bi < 0 ? order.length : bi)
    })
    .map(([group, items]) => ({ group, items }))
})

const addSpecGroup = () => {
  if (specGroups.value.length >= 2) return
  specGroups.value.push({ name: '', values: [''], imageEnabled: false, valueImages: [null] })
  markDirty()
}

const removeSpecGroup = (index: number) => {
  specGroups.value.splice(index, 1)
  markDirty()
}

const addSpecValue = (index: number) => {
  const group = specGroups.value[index]
  if (!group || group.values.length >= 20) return
  group.values.push('')
  group.valueImages.push(null)
  markDirty()
}

const removeSpecValue = (groupIndex: number, valueIndex: number) => {
  const group = specGroups.value[groupIndex]
  if (!group) return
  group.values.splice(valueIndex, 1)
  group.valueImages.splice(valueIndex, 1)
  if (group.values.length === 0) { group.values.push(''); group.valueImages.push(null) }
  markDirty()
}

const requestSpecImages = (index: number) => {
  if (specGroups.value[index]?.imageEnabled) {
    specGroups.value[index].imageEnabled = false
    markDirty()
    return
  }
  specImageConfirmIndex.value = index
}

const availableSpecTypes = (groupIndex: number) => {
  const used = new Set(specGroups.value.map((group, index) => index === groupIndex ? '' : group.name))
  return specTypeOptions.filter(option => !used.has(option))
}

const triggerSpecImage = (groupIndex: number, valueIndex: number) => {
  specImageTarget.value = { groupIndex, valueIndex }
  specImageInputRef.value?.click()
}

const handleSpecImageUpload = async (event: Event) => {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  const target = specImageTarget.value
  if (!file || !target) return
  try {
    const prepared = await compressImage(file)
    const res = await uploadImage(prepared)
    if ((res.code === 0 || res.code === 200) && res.data) {
      specGroups.value[target.groupIndex]!.valueImages[target.valueIndex] = res.data
      markDirty()
    } else showError(`规格图片上传失败: ${res.msg || '未知错误'}`)
  } finally {
    input.value = ''
    specImageTarget.value = null
  }
}

const confirmSpecImages = () => {
  if (specImageConfirmIndex.value === null) return
  specGroups.value.forEach((group, index) => { group.imageEnabled = index === specImageConfirmIndex.value })
  specImageConfirmIndex.value = null
  markDirty()
}

// 从闲鱼发布 POI 接口加载当前账号的已选、常用和附近地址。
const loadAddresses = async () => {
  if (!props.accountId) return
  addressesLoading.value = true
  try {
    const res = await getRemoteAddressList(props.accountId)
    if (res.code === 0 || res.code === 200) {
      addresses.value = res.data || []
      if (!addressKeyword.value) {
        const initial = addresses.value.find(a => a.selected) || addresses.value[0]
        if (initial) {
          addressKeyword.value = initial.poi
          addressName.value = `${initial.poi}｜${initial.address}`
          addressSnapshot.value = initial
        }
      }
    }
  } catch (e: any) {
    showError(e.message || '闲鱼地址加载失败')
  } finally {
    addressesLoading.value = false
  }
}

const handleImageUpload = async (e: Event) => {
  const input = e.target as HTMLInputElement
  const files = input.files
  if (!files?.length) return
  uploading.value = true
  try {
    for (const file of Array.from(files).slice(0, 1)) {
      const prepared = await compressImage(file)
      const res = await uploadImage(prepared)
      if ((res.code === 0 || res.code === 200) && res.data) {
        images.value = [{ type: 'local', value: res.data }]
        isDirty.value = true
      } else {
        showError(`上传失败: ${res.msg || '未知错误'}`)
      }
    }
  } finally {
    uploading.value = false
    if (fileInputRef.value) fileInputRef.value.value = ''
  }
}

const removeImage = (index: number) => {
  images.value.splice(index, 1)
  if (coverImageIndex.value >= images.value.length) {
    coverImageIndex.value = Math.max(0, images.value.length - 1)
  }
  isDirty.value = true
}

const setAsCover = (index: number) => {
  coverImageIndex.value = index
  isDirty.value = true
}

const triggerFileInput = () => {
  fileInputRef.value?.click()
}

const handleDragOver = (e: DragEvent) => {
  e.preventDefault()
  e.stopPropagation()
}

const handleDrop = async (e: DragEvent) => {
  e.preventDefault()
  e.stopPropagation()
  const files = e.dataTransfer?.files
  if (!files?.length) return
  uploading.value = true
  try {
    for (const file of Array.from(files).slice(0, 1)) {
      if (!file.type.startsWith('image/')) continue
      const prepared = await compressImage(file)
      const res = await uploadImage(prepared)
      if ((res.code === 0 || res.code === 200) && res.data) {
        images.value = [{ type: 'local', value: res.data }]
        isDirty.value = true
      }
    }
  } finally {
    uploading.value = false
  }
}

// 图片拖拽排序（HTML5 DnD，PRD 3.2.1 / Story 6）
const onItemDragStart = (index: number, e: DragEvent) => {
  if (!e.dataTransfer) return
  dragIndex.value = index
  e.dataTransfer.effectAllowed = 'move'
  e.dataTransfer.setData('text/plain', String(index))
}

const onItemDragOver = (index: number, e: DragEvent) => {
  e.preventDefault()
  if (e.dataTransfer) e.dataTransfer.dropEffect = 'move'
  dragOverIndex.value = index
}

const onItemDrop = (index: number, e: DragEvent) => {
  e.preventDefault()
  e.stopPropagation()
  const from = dragIndex.value
  dragIndex.value = null
  dragOverIndex.value = null
  if (from === null || from === index) return
  const list = images.value.slice()
  const removed = list.splice(from, 1)
  if (removed.length === 0) return
  const moved = removed[0]
  if (moved) list.splice(index, 0, moved)
  images.value = list
  // 同步移动封面索引
  if (coverImageIndex.value === from) {
    coverImageIndex.value = index
  } else if (from < coverImageIndex.value && index >= coverImageIndex.value) {
    coverImageIndex.value -= 1
  } else if (from > coverImageIndex.value && index <= coverImageIndex.value) {
    coverImageIndex.value += 1
  }
  isDirty.value = true
}

const onItemDragEnd = () => {
  dragIndex.value = null
  dragOverIndex.value = null
}

// 大图预览（PRD 3.2.1）
const openPreview = (src: string) => {
  previewSrc.value = src
}

const closePreview = () => {
  previewSrc.value = ''
}

const onPreviewKeydown = (e: KeyboardEvent) => {
  if (e.key === 'Escape') closePreview()
}

// URL 图片输入（PRD 3.2 / Story 7）
const addImageFromUrl = async () => {
  const url = urlInput.value.trim()
  if (!url) {
    showError('请输入图片 URL')
    return
  }
  if (images.value.length >= 1) {
    showError('当前仅支持上传1张图片，请先删除现有图片')
    return
  }
  urlAdding.value = true
  try {
    const res = await uploadImageFromUrl(url)
    if ((res.code === 0 || res.code === 200) && res.data) {
      images.value = [{ type: 'local', value: res.data }]
      urlInput.value = ''
      isDirty.value = true
    } else {
      throw new Error(res.msg || '下载失败')
    }
  } catch (e: any) {
    showError('添加图片失败: ' + e.message)
  } finally {
    urlAdding.value = false
  }
}

// 图片压缩（Story 14 P2）：超过 2MB 或长边超过 1920px 时用 canvas 压缩
const compressImage = (file: File): Promise<File> => {
  return new Promise(resolve => {
    const MAX_SIZE = 2 * 1024 * 1024
    const MAX_EDGE = 1920
    const MIN_QUALITY = 0.8
    if (!file.type.startsWith('image/') || file.size <= MAX_SIZE) {
      resolve(file)
      return
    }
    const reader = new FileReader()
    reader.onload = () => {
      const img = new Image()
      img.onload = () => {
        let { width, height } = img
        if (width > MAX_EDGE || height > MAX_EDGE) {
          const scale = Math.min(MAX_EDGE / width, MAX_EDGE / height)
          width = Math.round(width * scale)
          height = Math.round(height * scale)
        }
        const canvas = document.createElement('canvas')
        canvas.width = width
        canvas.height = height
        const ctx = canvas.getContext('2d')
        if (!ctx) {
          resolve(file)
          return
        }
        ctx.drawImage(img, 0, 0, width, height)
        const mime = file.type === 'image/png' ? 'image/png' : 'image/jpeg'
        canvas.toBlob(
          blob => {
            if (blob && blob.size < file.size) {
              const compressed = new File([blob], file.name.replace(/\.\w+$/, mime === 'image/png' ? '.png' : '.jpg'), { type: mime })
              resolve(compressed)
            } else {
              resolve(file)
            }
          },
          mime,
          MIN_QUALITY
        )
      }
      img.onerror = () => resolve(file)
      img.src = reader.result as string
    }
    reader.onerror = () => resolve(file)
    reader.readAsDataURL(file)
  })
}

const markDirty = () => {
  isDirty.value = true
}

// 加载账号列表（用于目标账号多选）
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

const targetAccounts = computed(() =>
  accounts.value.filter(a => a.id !== props.accountId)
)

const toggleTarget = (id: number) => {
  const idx = targetAccountIds.value.indexOf(id)
  if (idx >= 0) targetAccountIds.value.splice(idx, 1)
  else targetAccountIds.value.push(id)
}

// 应用预填数据（商机发现场景）
const applyPrefill = async () => {
  if (!props.prefill) return
  selectedDraftId.value = null
  title.value = props.prefill.title || ''
  description.value = props.prefill.description || ''
  price.value = props.prefill.price ?? null
  // 商机侧 categoryId 不是闲鱼类目名，避免把数字 ID 塞进 categoryName
  categoryName.value = props.prefill.categoryName || ''
  const prefillImages = (props.prefill.imageUrls || []).filter(Boolean).slice(0, 1)
  const remoteUrl = prefillImages[0] || props.prefill.imageUrl || ''
  if (remoteUrl) {
    // 先展示远程图，后台转本地，降低 stream-upload 风控概率
    images.value = [{ type: 'url', value: remoteUrl }]
    coverImageIndex.value = 0
    try {
      uploading.value = true
      const res = await uploadImageFromUrl(remoteUrl)
      if ((res.code === 0 || res.code === 200) && res.data) {
        images.value = [{ type: 'local', value: res.data }]
        coverImageIndex.value = 0
      } else {
        showWarning(res.msg || '商机图片转本地失败，将尝试直接使用远程图发布')
      }
    } catch (e: any) {
      showWarning(e?.message || '商机图片转本地失败，将尝试直接使用远程图发布')
    } finally {
      uploading.value = false
    }
  }
  isDirty.value = false
  aiResult.value = null
}

// 加载已有草稿到表单（草稿管理子页编辑场景）
const loadEditDraft = async (draftId: number) => {
  try {
    const res = await getDraft(draftId)
    if (res.code === 0 || res.code === 200) {
      const draft = res.data
      if (draft) {
        await loadDraft(draft)
      }
    }
  } catch (e: any) {
    showError(e?.message || '加载草稿失败')
  }
}

// AI 优化：基于当前表单生成优化标题/描述与推荐售价
const handleAiOptimize = async () => {
  if (!title.value.trim()) {
    showError('请先输入标题再进行 AI 优化')
    return
  }
  aiOptimizing.value = true
  aiResult.value = null
  try {
    const res = await aiOptimize({
      title: title.value.trim(),
      description: description.value,
      price: price.value,
      originalPrice: originalPrice.value,
      categoryName: categoryName.value,
      brand: brand.value,
      conditionName: props.prefill?.conditionName,
      imageUrls: images.value.map(i => i.value)
    })
    if (res.code === 0 || res.code === 200) {
      aiResult.value = res.data ?? null
      if (aiResult.value?.fallback) {
        showWarning(aiResult.value.notice || 'AI 暂时不可用，当前展示的是本地保守建议')
      } else {
        showSuccess('AI 优化完成，可点击应用填入表单')
      }
    } else {
      throw new Error(res.msg || 'AI 优化失败')
    }
  } catch (e: any) {
    showError('AI 优化失败: ' + (e?.message || '未知错误'))
  } finally {
    aiOptimizing.value = false
  }
}

const applyAiResult = () => {
  if (!aiResult.value) return
  if (aiResult.value.rewrittenTitle) title.value = aiResult.value.rewrittenTitle
  if (aiResult.value.rewrittenDesc) description.value = aiResult.value.rewrittenDesc
  if (aiResult.value.recommendedPrice && aiResult.value.recommendedPrice > 0) {
    price.value = aiResult.value.recommendedPrice
  }
  isDirty.value = true
  showSuccess('已应用 AI 优化结果')
}

const priceConfidenceText = (confidence: AiOptimizeResp['priceConfidence']) =>
  confidence === 'medium' ? '中等' : '较低'

// 批量发布到多个目标账号 + 进度轮询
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
          if (fail === 0) {
            showSuccess(`批量发布完成，成功 ${ok} 条`)
          } else {
            showError(`批量发布完成：成功 ${ok} 条，失败 ${fail} 条`)
          }
          if (ok > 0) emit('publish-success', {})
          isDirty.value = false
          await loadDrafts()
          return
        }
      } else if (res.msg && res.msg.includes('不存在')) {
        stopPolling()
        batchPublishing.value = false
        showError('批量任务已过期，请重新发起')
        return
      }
    } catch (e) {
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

// DraftList 触发的批量发布（草稿已存在）
const handleBatchPublishFromList = (payload: { draftIds: number[]; targetAccountIds: number[] }) => {
  startBatchPublish(payload.draftIds, payload.targetAccountIds)
}

const batchProgressPercent = computed(() => {
  const p = batchProgress.value
  if (!p || !p.total) return 0
  return Math.round(((p.successCount + p.failedCount) / p.total) * 100)
})

const handleClose = async () => {
  if (isDirty.value) {
    try {
      await showConfirm('您有未保存的更改，确定要关闭吗？', '未保存提醒')
    } catch {
      return
    }
  }
  emit('update:modelValue', false)
}

const handleOverlayClick = (e: MouseEvent) => {
  if ((e.target as HTMLElement).classList.contains('publish-overlay')) {
    handleClose()
  }
}

watch(() => props.modelValue, async (val) => {
  if (val) {
    loadAccounts()
    aiResult.value = null
    if (props.editDraftId) {
      // 编辑已有草稿
      await loadEditDraft(props.editDraftId)
      targetAccountIds.value = []
    } else if (props.prefill) {
      // 商机发现预填：仅把“额外账号”放进 target chips，当前账号走单发
      resetForm()
      await applyPrefill()
      const main = props.accountId
      targetAccountIds.value = (props.defaultTargetAccountIds || [])
        .filter(id => id != null && id !== main)
    } else {
      // 新建草稿
      resetForm()
      targetAccountIds.value = []
    }
    loadAddresses()
  }
})

watch(() => props.editDraftId, (val) => {
  if (props.modelValue && val) {
    loadEditDraft(val)
    aiResult.value = null
  }
})

watch(() => props.prefill, () => {
  if (props.modelValue && props.prefill && !props.editDraftId) {
    void applyPrefill()
  }
})

onMounted(() => {
  checkScreenSize()
  window.addEventListener('resize', checkScreenSize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', checkScreenSize)
  stopPolling()
})
</script>

<template>
  <Transition name="publish-dialog">
    <div v-if="modelValue" class="publish-overlay" @click="handleOverlayClick">
      <!-- Mobile: Full-screen -->
      <div v-if="isMobile" class="publish-mobile" @click.stop>
        <div class="publish-mobile__header">
          <button class="publish-mobile__back" @click="handleClose">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none">
              <path d="M15 18l-6-6 6-6" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
            </svg>
            <span>返回</span>
          </button>
          <span class="publish-mobile__title">发布商品</span>
          <div style="width: 60px"></div>
        </div>

        <div class="publish-mobile__body">
          <div class="publish-form">
            <!-- AI 智能优化 -->
            <div class="publish-form__section publish-ai">
              <div class="publish-ai__head">
                <span class="publish-ai__title">AI 智能优化</span>
                <button class="publish-btn publish-btn--ai" :disabled="aiOptimizing" @click="handleAiOptimize">
                  {{ aiOptimizing ? 'AI 优化中...' : 'AI 生成标题/描述/定价' }}
                </button>
              </div>
              <div v-if="aiResult" class="publish-ai__result">
                <div v-if="aiResult.notice" class="publish-ai__notice" :class="{ 'publish-ai__notice--fallback': aiResult.fallback }">
                  {{ aiResult.notice }}
                </div>
                <div class="publish-ai__row">
                  <span class="publish-ai__label">优化标题：</span>
                  <span class="publish-ai__text">{{ aiResult.rewrittenTitle }}</span>
                </div>
                <div class="publish-ai__row">
                  <span class="publish-ai__label">优化描述：</span>
                  <span class="publish-ai__text">{{ aiResult.rewrittenDesc }}</span>
                </div>
                <div class="publish-ai__row">
                  <span class="publish-ai__label">推荐售价：</span>
                  <span class="publish-ai__text">¥{{ aiResult.recommendedPrice }}（区间 ¥{{ aiResult.minPrice }}-¥{{ aiResult.maxPrice }}）</span>
                </div>
                <div class="publish-ai__row">
                  <span class="publish-ai__label">定价置信度：</span>
                  <span class="publish-ai__text">{{ priceConfidenceText(aiResult.priceConfidence) }}</span>
                </div>
                <div v-if="aiResult.missingPriceFactors?.length" class="publish-ai__row">
                  <span class="publish-ai__label">待补充：</span>
                  <span class="publish-ai__text">{{ aiResult.missingPriceFactors.join('、') }}</span>
                </div>
                <div v-if="aiResult.summary" class="publish-ai__row">
                  <span class="publish-ai__label">分析：</span>
                  <span class="publish-ai__text">{{ aiResult.summary }}</span>
                </div>
                <div v-if="aiResult.priceReason" class="publish-ai__row">
                  <span class="publish-ai__label">定价依据：</span>
                  <span class="publish-ai__text">{{ aiResult.priceReason }}</span>
                </div>
                <button class="publish-btn publish-btn--primary publish-ai__apply" @click="applyAiResult">应用到表单</button>
              </div>
            </div>

            <!-- Image Upload -->
            <div class="publish-form__section">
              <label class="publish-form__label">商品图片</label>
              <div class="publish-images">
                <div
                  v-for="(img, idx) in images"
                  :key="idx"
                  class="publish-images__item"
                  :class="{ 'publish-images__item--cover': idx === coverImageIndex }"
                >
                  <img
                    :src="img.value"
                    draggable="true"
                    @click="openPreview(img.value)"
                    @dragstart="onItemDragStart(idx, $event)"
                    @dragover="onItemDragOver(idx, $event)"
                    @drop="onItemDrop(idx, $event)"
                    @dragend="onItemDragEnd"
                  />
                  <div class="publish-images__actions">
                    <button v-if="idx !== coverImageIndex" @click="setAsCover(idx)" title="设为封面">封面</button>
                    <button @click="removeImage(idx)" title="删除" class="publish-images__delete">删除</button>
                  </div>
                  <span v-if="idx === coverImageIndex" class="publish-images__badge">封面</span>
                </div>
                <div
                  class="publish-images__upload"
                  @click="triggerFileInput"
                  @dragover="handleDragOver"
                  @drop="handleDrop"
                  v-if="images.length < 1"
                >
                  <svg width="24" height="24" viewBox="0 0 24 24" fill="none">
                    <path d="M12 5v14M5 12h14" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>
                  </svg>
                  <span>{{ uploading ? '上传中...' : '添加图片' }}</span>
                </div>
              </div>
              <!-- URL 图片输入（PRD 3.2 / Story 7） -->
              <div class="publish-images__url-row">
                <input
                  v-model="urlInput"
                  type="text"
                  class="publish-form__input"
                  placeholder="或粘贴图片 URL（http(s):// 开头）"
                  @keydown.enter.prevent="addImageFromUrl"
                />
                <button class="publish-btn publish-btn--secondary" @click="addImageFromUrl" :disabled="urlAdding || uploading">
                  {{ urlAdding ? '添加中...' : '添加' }}
                </button>
              </div>
              <input
                ref="fileInputRef"
                type="file"
                accept="image/*"
                style="display: none"
                @change="handleImageUpload"
              />
            </div>

            <!-- Title -->
            <div class="publish-form__section">
              <label class="publish-form__label">
                标题
                <span class="publish-form__counter" :class="{ 'publish-form__counter--warn': titleLength > 30 }">{{ titleLength }}/30</span>
              </label>
              <input
                v-model="title"
                type="text"
                class="publish-form__input"
                placeholder="请输入商品标题"
                maxlength="30"
                @input="markDirty"
              />
            </div>

            <!-- Description -->
            <div class="publish-form__section">
              <label class="publish-form__label">描述</label>
              <textarea
                v-model="description"
                class="publish-form__textarea"
                placeholder="请描述商品详情"
                rows="3"
                @input="markDirty"
              ></textarea>
            </div>

            <!-- Price -->
            <div class="publish-form__row">
              <div class="publish-form__section publish-form__section--half">
                <label class="publish-form__label">售价（元）</label>
                <input
                  v-model.number="price"
                  type="number"
                  class="publish-form__input"
                  placeholder="0.00"
                  min="0"
                  step="0.01"
                  @input="markDirty"
                />
              </div>
              <div class="publish-form__section publish-form__section--half">
                <label class="publish-form__label">原价（元）</label>
                <input
                  v-model.number="originalPrice"
                  type="number"
                  class="publish-form__input"
                  placeholder="0.00"
                  min="0"
                  step="0.01"
                  @input="markDirty"
                />
              </div>
            </div>

            <!-- Shipping -->
            <div class="publish-form__section">
              <label class="publish-form__label">运费</label>
              <div class="publish-form__radio-group">
                <label class="publish-form__radio">
                  <input type="radio" v-model.number="shippingType" :value="1" @change="markDirty" />
                  <span>包邮</span>
                </label>
                <label class="publish-form__radio">
                  <input type="radio" v-model.number="shippingType" :value="2" @change="markDirty" />
                  <span>自付</span>
                </label>
              </div>
            </div>

            <!-- Address -->
            <div class="publish-form__section">
              <label class="publish-form__label">
                发货地
                <span v-if="addressesLoading" class="publish-form__hint">加载中...</span>
              </label>
              <select
                :value="selectedAddressKey"
                class="publish-form__select"
                :disabled="addressesLoading"
                @change="handleAddressChange"
              >
                <option value="">请选择闲鱼地址</option>
                <optgroup v-for="group in groupedAddresses" :key="group.group" :label="`${group.group}（${group.items.length}）`">
                  <option v-for="addr in group.items" :key="addr.poiId || `${addr.poi}|${addr.address}`" :value="addr.poiId || `${addr.poi}|${addr.address}`">{{ addr.poi }} · {{ addr.prov }}{{ addr.city }}{{ addr.area }} {{ addr.address }}</option>
                </optgroup>
              </select>
            </div>

            <!-- Remark -->
            <div class="publish-form__section publish-mobile-specs">
              <label class="publish-form__label">商品规格（{{ specGroups.length }}/2）</label>
              <div v-for="(group, groupIndex) in specGroups" :key="groupIndex" class="publish-spec-group">
                <div class="publish-spec-content">
                  <div class="publish-spec-head">
                    <select v-model="group.name" class="publish-form__select" @change="markDirty"><option value="" disabled>请选择规格类型</option><option v-for="option in availableSpecTypes(groupIndex)" :key="option" :value="option">{{ option }}</option></select>
                    <button type="button" class="publish-spec-remove" @click="removeSpecGroup(groupIndex)">×</button>
                  </div>
                  <label v-if="group.name" class="publish-spec-switch"><button type="button" :class="{ on: group.imageEnabled }" @click="requestSpecImages(groupIndex)"><i></i></button>支持添加图片</label>
                  <div v-if="group.name" class="publish-spec-values">
                    <div v-for="(_, valueIndex) in group.values" :key="valueIndex" class="publish-spec-value"><input v-model="group.values[valueIndex]" class="publish-form__input" :placeholder="`请输入${group.name}`" @input="markDirty" /><button v-if="group.imageEnabled" type="button" class="publish-spec-image" @click="triggerSpecImage(groupIndex, valueIndex)"><img v-if="group.valueImages[valueIndex]" :src="group.valueImages[valueIndex]!" alt="" /><span v-else>▧</span></button><button type="button" @click="removeSpecValue(groupIndex, valueIndex)">×</button></div>
                    <button type="button" class="publish-spec-add-value" @click="addSpecValue(groupIndex)">＋ 添加{{ group.name }}</button>
                  </div>
                </div>
              </div>
              <button type="button" class="publish-spec-add" :disabled="specGroups.length >= 2" @click="addSpecGroup">＋ 添加规格类型</button>
              <input ref="specImageInputRef" type="file" accept="image/*" hidden @change="handleSpecImageUpload" />
            </div>

            <!-- Remark -->
            <div class="publish-form__section">
              <label class="publish-form__label">备注</label>
              <textarea
                v-model="remark"
                class="publish-form__textarea"
                placeholder="内部备注（选填）"
                rows="2"
                @input="markDirty"
              ></textarea>
            </div>
          </div>
        </div>

        <div class="publish-mobile__target">
          <span class="publish-target__label">目标账号</span>
          <div class="publish-target__chips publish-target__chips--scroll">
            <label
              v-for="acc in targetAccounts"
              :key="acc.id"
              class="publish-target__chip"
              :class="{ 'publish-target__chip--on': targetAccountIds.includes(acc.id) }"
            >
              <input
                type="checkbox"
                :checked="targetAccountIds.includes(acc.id)"
                @change="toggleTarget(acc.id)"
              />
              <span>{{ acc.accountNote || acc.unb }}</span>
            </label>
            <span v-if="targetAccounts.length === 0" class="publish-target__empty">无其他可用账号</span>
          </div>
        </div>

        <div class="publish-mobile__footer">
          <button class="publish-btn publish-btn--draft" @click="saveDraft" :disabled="saving">
            {{ saving ? '保存中...' : '保存草稿' }}
          </button>
          <button class="publish-btn publish-btn--primary" @click="handlePublish" :disabled="publishing || batchPublishing">
            {{ (publishing || batchPublishing) ? '发布中...' : '发布到闲鱼' }}
          </button>
        </div>
      </div>

      <!-- Desktop: Goofish-inspired publishing sheet -->
      <div v-else class="publish-dialog" @click.stop>
        <div class="publish-dialog__header">
          <div>
            <h2 class="publish-dialog__title">发闲置</h2>
          </div>
          <button class="publish-dialog__close" @click="handleClose">
            <svg width="14" height="14" viewBox="0 0 14 14" fill="none">
              <path d="M1 1L13 13M13 1L1 13" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>
            </svg>
          </button>
        </div>

        <div class="publish-dialog__body">
          <div class="publish-dialog__content">
            <div class="publish-sheet">
              <section class="publish-sheet__media">
                <div class="publish-section-title"><span>基础信息</span></div>
                <label class="publish-prototype-label">宝贝图片 <i>*</i></label>
                <div class="publish-images publish-images--desktop">
                  <div v-for="(img, idx) in images" :key="idx" class="publish-images__item" :class="{ 'publish-images__item--cover': idx === coverImageIndex }">
                    <img :src="img.value" draggable="true" @click="openPreview(img.value)" @dragstart="onItemDragStart(idx, $event)" @dragover="onItemDragOver(idx, $event)" @drop="onItemDrop(idx, $event)" @dragend="onItemDragEnd" />
                    <div class="publish-images__actions">
                      <button v-if="idx !== coverImageIndex" @click="setAsCover(idx)">设为封面</button>
                      <button class="publish-images__delete" @click="removeImage(idx)">删除</button>
                    </div>
                    <span v-if="idx === coverImageIndex" class="publish-images__badge">封面</span>
                  </div>
                  <button v-if="images.length < 1" type="button" class="publish-images__upload" @click="triggerFileInput" @dragover="handleDragOver" @drop="handleDrop">
                    <svg width="28" height="28" viewBox="0 0 24 24" fill="none"><path d="M12 5v14M5 12h14" stroke="currentColor" stroke-width="1.5" stroke-linecap="round"/></svg>
                    <strong>{{ uploading ? '上传中...' : '＋ 添加首图' }}</strong>
                  </button>
                </div>
                <div class="publish-images__url-row">
                  <input v-model="urlInput" type="text" class="publish-form__input" placeholder="粘贴图片链接，快速添加网络图片" @keydown.enter.prevent="addImageFromUrl" />
                  <button class="publish-btn publish-btn--secondary" @click="addImageFromUrl" :disabled="urlAdding || uploading">{{ urlAdding ? '添加中' : '添加' }}</button>
                </div>
                <input ref="fileInputRef" type="file" accept="image/*" style="display:none" @change="handleImageUpload" />
              </section>

              <section class="publish-sheet__details">
                <label class="publish-prototype-label">宝贝描述 <i>*</i></label>
                <div class="publish-description-box">
                  <div class="publish-title-line">
                    <input v-model="title" type="text" placeholder="宝贝标题（最多30字）" maxlength="30" @input="markDirty" />
                    <span :class="{ warn: titleLength > 30 }">{{ titleLength }}/30</span>
                  </div>
                  <textarea v-model="description" rows="7" maxlength="1500" placeholder="描述一下宝贝的品牌型号、货品来源..." @input="markDirty"></textarea>
                  <button class="publish-ai-trigger" :disabled="aiOptimizing" @click="handleAiOptimize">
                    <span>✦</span>{{ aiOptimizing ? '正在帮你优化...' : 'AI 帮我润色并估价' }}
                  </button>
                </div>
                <div v-if="aiResult" class="publish-ai__result">
                  <div v-if="aiResult.notice" class="publish-ai__notice" :class="{ 'publish-ai__notice--fallback': aiResult.fallback }">
                    {{ aiResult.notice }}
                  </div>
                  <div class="publish-ai__row"><span class="publish-ai__label">推荐标题</span><span class="publish-ai__text">{{ aiResult.rewrittenTitle }}</span></div>
                  <div class="publish-ai__row"><span class="publish-ai__label">推荐描述</span><span class="publish-ai__text">{{ aiResult.rewrittenDesc }}</span></div>
                  <div class="publish-ai__row"><span class="publish-ai__label">推荐价格</span><span class="publish-ai__text">¥{{ aiResult.recommendedPrice }}（¥{{ aiResult.minPrice }}–{{ aiResult.maxPrice }}）</span></div>
                  <div class="publish-ai__row"><span class="publish-ai__label">定价置信度</span><span class="publish-ai__text">{{ priceConfidenceText(aiResult.priceConfidence) }}</span></div>
                  <div v-if="aiResult.missingPriceFactors?.length" class="publish-ai__row"><span class="publish-ai__label">待补充</span><span class="publish-ai__text">{{ aiResult.missingPriceFactors.join('、') }}</span></div>
                  <div v-if="aiResult.summary" class="publish-ai__row"><span class="publish-ai__label">分析</span><span class="publish-ai__text">{{ aiResult.summary }}</span></div>
                  <div v-if="aiResult.priceReason" class="publish-ai__row"><span class="publish-ai__label">定价依据</span><span class="publish-ai__text">{{ aiResult.priceReason }}</span></div>
                  <button class="publish-btn publish-btn--primary publish-ai__apply" @click="applyAiResult">应用推荐内容</button>
                </div>
              </section>

              <section class="publish-sheet__specs">
                <div class="publish-section-title"><span>商品规格</span></div>
                <div v-for="(group, groupIndex) in specGroups" :key="groupIndex" class="publish-spec-group">
                  <span class="publish-spec-drag">⠿</span>
                  <div class="publish-spec-content">
                    <div class="publish-spec-head">
                      <select v-model="group.name" class="publish-form__select" @change="markDirty">
                        <option value="" disabled>请选择规格类型</option>
                        <option v-for="option in availableSpecTypes(groupIndex)" :key="option" :value="option">{{ option }}</option>
                      </select>
                      <label v-if="group.name" class="publish-spec-switch">
                        <button type="button" :class="{ on: group.imageEnabled }" @click="requestSpecImages(groupIndex)"><i></i></button>
                        支持添加图片
                      </label>
                    </div>
                    <div v-if="group.name" class="publish-spec-values">
                      <div v-for="(_, valueIndex) in group.values" :key="valueIndex" class="publish-spec-value">
                        <input v-model="group.values[valueIndex]" class="publish-form__input" :placeholder="`请输入具体的${group.name}`" @input="markDirty" />
                        <button v-if="group.imageEnabled" type="button" class="publish-spec-image" title="添加规格图片" @click="triggerSpecImage(groupIndex, valueIndex)">
                          <img v-if="group.valueImages[valueIndex]" :src="group.valueImages[valueIndex]!" alt="规格图片" /><span v-else>▧</span>
                        </button>
                        <button type="button" title="删除规格值" @click="removeSpecValue(groupIndex, valueIndex)">×</button>
                      </div>
                      <button v-if="group.values.length < 20" type="button" class="publish-spec-add-value" @click="addSpecValue(groupIndex)">＋ 添加{{ group.name }}</button>
                    </div>
                  </div>
                  <button type="button" class="publish-spec-remove" title="删除规格类型" @click="removeSpecGroup(groupIndex)">⌫</button>
                </div>
                <button type="button" class="publish-spec-add" :disabled="specGroups.length >= 2" @click="addSpecGroup">＋ 添加规格类型　({{ specGroups.length }}/2)</button>
                <input ref="specImageInputRef" type="file" accept="image/*" hidden @change="handleSpecImageUpload" />
              </section>

              <section class="publish-sheet__trade">
                <div class="publish-section-title"><span>价格</span></div>
                <div class="publish-trade-grid">
                  <label class="publish-field publish-field--price"><span>价格</span><div class="publish-price-input"><b>¥</b><input v-model.number="price" type="number" placeholder="0.00" min="0" step="0.01" @input="markDirty" /></div></label>
                  <label class="publish-field"><span>原价 <i>选填</i></span><div class="publish-price-input publish-price-input--muted"><b>¥</b><input v-model.number="originalPrice" type="number" placeholder="0.00" min="0" step="0.01" @input="markDirty" /></div></label>
                  <div class="publish-field"><span>运费</span><div class="publish-form__radio-group"><label class="publish-form__radio"><input type="radio" v-model.number="shippingType" :value="1" @change="markDirty" /><span>包邮</span></label><label class="publish-form__radio"><input type="radio" v-model.number="shippingType" :value="2" @change="markDirty" /><span>买家付邮费</span></label></div></div>
                  <label class="publish-field publish-field--wide"><span>宝贝所在地 <i v-if="addressesLoading">加载中...</i></span><select :value="selectedAddressKey" class="publish-form__select" :disabled="addressesLoading" @change="handleAddressChange"><option value="">请选择闲鱼地址</option><optgroup v-for="group in groupedAddresses" :key="group.group" :label="`${group.group}（${group.items.length}）`"><option v-for="addr in group.items" :key="addr.poiId || `${addr.poi}|${addr.address}`" :value="addr.poiId || `${addr.poi}|${addr.address}`">{{ addr.poi }} · {{ addr.prov }}{{ addr.city }}{{ addr.area }} {{ addr.address }}</option></optgroup></select></label>
                  <label class="publish-field publish-field--wide"><span>内部备注 <i>不会展示给买家</i></span><textarea v-model="remark" class="publish-form__textarea" placeholder="选填，仅供自己管理商品" rows="2" @input="markDirty"></textarea></label>
                </div>
              </section>
            </div>
            <div class="publish-form publish-form--legacy" aria-hidden="true">
              <!-- AI 智能优化 -->
              <div class="publish-form__section publish-ai">
                <div class="publish-ai__head">
                  <span class="publish-ai__title">AI 智能优化</span>
                  <button class="publish-btn publish-btn--ai" :disabled="aiOptimizing" @click="handleAiOptimize">
                    {{ aiOptimizing ? 'AI 优化中...' : 'AI 生成标题/描述/定价' }}
                  </button>
                </div>
                <div v-if="aiResult" class="publish-ai__result">
                  <div v-if="aiResult.notice" class="publish-ai__notice" :class="{ 'publish-ai__notice--fallback': aiResult.fallback }">
                    {{ aiResult.notice }}
                  </div>
                  <div class="publish-ai__row">
                    <span class="publish-ai__label">优化标题：</span>
                    <span class="publish-ai__text">{{ aiResult.rewrittenTitle }}</span>
                  </div>
                  <div class="publish-ai__row">
                    <span class="publish-ai__label">优化描述：</span>
                    <span class="publish-ai__text">{{ aiResult.rewrittenDesc }}</span>
                  </div>
                  <div class="publish-ai__row">
                    <span class="publish-ai__label">推荐售价：</span>
                    <span class="publish-ai__text">¥{{ aiResult.recommendedPrice }}（区间 ¥{{ aiResult.minPrice }}-¥{{ aiResult.maxPrice }}）</span>
                  </div>
                  <div class="publish-ai__row">
                    <span class="publish-ai__label">定价置信度：</span>
                    <span class="publish-ai__text">{{ priceConfidenceText(aiResult.priceConfidence) }}</span>
                  </div>
                  <div v-if="aiResult.missingPriceFactors?.length" class="publish-ai__row">
                    <span class="publish-ai__label">待补充：</span>
                    <span class="publish-ai__text">{{ aiResult.missingPriceFactors.join('、') }}</span>
                  </div>
                  <div v-if="aiResult.summary" class="publish-ai__row">
                    <span class="publish-ai__label">分析：</span>
                    <span class="publish-ai__text">{{ aiResult.summary }}</span>
                  </div>
                  <div v-if="aiResult.priceReason" class="publish-ai__row">
                    <span class="publish-ai__label">定价依据：</span>
                    <span class="publish-ai__text">{{ aiResult.priceReason }}</span>
                  </div>
                  <button class="publish-btn publish-btn--primary publish-ai__apply" @click="applyAiResult">应用到表单</button>
                </div>
              </div>

              <!-- Image Upload -->
              <div class="publish-form__section">
              <label class="publish-form__label">商品图片</label>
              <div class="publish-images">
                <div
                  v-for="(img, idx) in images"
                  :key="idx"
                  class="publish-images__item"
                  :class="{ 'publish-images__item--cover': idx === coverImageIndex }"
                >
                  <img
                    :src="img.value"
                    draggable="true"
                    @click="openPreview(img.value)"
                    @dragstart="onItemDragStart(idx, $event)"
                    @dragover="onItemDragOver(idx, $event)"
                    @drop="onItemDrop(idx, $event)"
                    @dragend="onItemDragEnd"
                  />
                  <div class="publish-images__actions">
                    <button v-if="idx !== coverImageIndex" @click="setAsCover(idx)" title="设为封面">封面</button>
                    <button @click="removeImage(idx)" title="删除" class="publish-images__delete">删除</button>
                  </div>
                  <span v-if="idx === coverImageIndex" class="publish-images__badge">封面</span>
                </div>
                <div
                  class="publish-images__upload"
                  @click="triggerFileInput"
                  @dragover="handleDragOver"
                  @drop="handleDrop"
                  v-if="images.length < 9"
                >
                  <svg width="24" height="24" viewBox="0 0 24 24" fill="none">
                    <path d="M12 5v14M5 12h14" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>
                  </svg>
                  <span>{{ uploading ? '上传中...' : '添加图片' }}</span>
                </div>
              </div>
              <!-- URL 图片输入（PRD 3.2 / Story 7） -->
              <div class="publish-images__url-row">
                <input
                  v-model="urlInput"
                  type="text"
                  class="publish-form__input"
                  placeholder="或粘贴图片 URL（http(s):// 开头）"
                  @keydown.enter.prevent="addImageFromUrl"
                />
                <button class="publish-btn publish-btn--secondary" @click="addImageFromUrl" :disabled="urlAdding || uploading">
                  {{ urlAdding ? '添加中...' : '添加' }}
                </button>
              </div>
              <input
                ref="fileInputRef"
                type="file"
                accept="image/*"
                style="display: none"
                @change="handleImageUpload"
              />
            </div>

            <!-- Title -->
              <div class="publish-form__section">
                <label class="publish-form__label">
                  标题
                  <span class="publish-form__counter" :class="{ 'publish-form__counter--warn': titleLength > 30 }">{{ titleLength }}/30</span>
                </label>
                <input
                  v-model="title"
                  type="text"
                  class="publish-form__input"
                  placeholder="请输入商品标题"
                  maxlength="30"
                  @input="markDirty"
                />
              </div>

              <!-- Description -->
              <div class="publish-form__section">
                <label class="publish-form__label">描述</label>
                <textarea
                  v-model="description"
                  class="publish-form__textarea"
                  placeholder="请描述商品详情"
                  rows="3"
                  @input="markDirty"
                ></textarea>
              </div>

              <!-- Price Row -->
              <div class="publish-form__row">
                <div class="publish-form__section publish-form__section--half">
                  <label class="publish-form__label">售价（元）</label>
                  <input
                    v-model.number="price"
                    type="number"
                    class="publish-form__input"
                    placeholder="0.00"
                    min="0"
                    step="0.01"
                    @input="markDirty"
                  />
                </div>
                <div class="publish-form__section publish-form__section--half">
                  <label class="publish-form__label">原价（元）</label>
                  <input
                    v-model.number="originalPrice"
                    type="number"
                    class="publish-form__input"
                    placeholder="0.00"
                    min="0"
                    step="0.01"
                    @input="markDirty"
                  />
                </div>
              </div>

              <!-- Shipping -->
              <div class="publish-form__section">
                <label class="publish-form__label">运费</label>
                <div class="publish-form__radio-group">
                  <label class="publish-form__radio">
                    <input type="radio" v-model.number="shippingType" :value="1" @change="markDirty" />
                    <span>包邮</span>
                  </label>
                  <label class="publish-form__radio">
                    <input type="radio" v-model.number="shippingType" :value="2" @change="markDirty" />
                    <span>自付</span>
                  </label>
                </div>
              </div>

              <!-- Address -->
              <div class="publish-form__section">
                <label class="publish-form__label">
                  发货地
                  <span v-if="addressesLoading" class="publish-form__hint">加载中...</span>
                </label>
                <select
                  :value="selectedAddressKey"
                  class="publish-form__select"
                  :disabled="addressesLoading"
                  @change="handleAddressChange"
                >
                  <option value="">请选择闲鱼地址</option>
                  <optgroup v-for="group in groupedAddresses" :key="group.group" :label="`${group.group}（${group.items.length}）`">
                    <option v-for="addr in group.items" :key="addr.poiId || `${addr.poi}|${addr.address}`" :value="addr.poiId || `${addr.poi}|${addr.address}`">{{ addr.poi }} · {{ addr.prov }}{{ addr.city }}{{ addr.area }} {{ addr.address }}</option>
                  </optgroup>
                </select>
              </div>

              <!-- Remark -->
              <div class="publish-form__section">
                <label class="publish-form__label">备注</label>
                <textarea
                  v-model="remark"
                  class="publish-form__textarea"
                  placeholder="内部备注（选填）"
                  rows="2"
                  @input="markDirty"
                ></textarea>
              </div>
            </div>
          </div>
        </div>

        <div class="publish-dialog__footer">
          <div class="publish-dialog__footer-left">
            <span class="publish-target__label">目标账号</span>
            <div class="publish-target__chips">
              <label
                v-for="acc in targetAccounts"
                :key="acc.id"
                class="publish-target__chip"
                :class="{ 'publish-target__chip--on': targetAccountIds.includes(acc.id) }"
              >
                <input
                  type="checkbox"
                  :checked="targetAccountIds.includes(acc.id)"
                  @change="toggleTarget(acc.id)"
                />
                <span>{{ acc.accountNote || acc.unb }}</span>
              </label>
              <span v-if="targetAccounts.length === 0" class="publish-target__empty">无其他可用账号</span>
            </div>
          </div>
          <div class="publish-dialog__footer-right">
            <button class="publish-btn publish-btn--cancel" @click="handleClose">取消</button>
            <button class="publish-btn publish-btn--draft" @click="saveDraft" :disabled="saving">
              {{ saving ? '保存中...' : '保存草稿' }}
            </button>
            <button class="publish-btn publish-btn--primary" @click="handlePublish" :disabled="publishing || batchPublishing">
              {{ (publishing || batchPublishing) ? '发布中...' : '发布到闲鱼' }}
            </button>
          </div>
        </div>
     </div>
   </div>
  </Transition>

  <Transition name="publish-preview">
    <div v-if="specImageConfirmIndex !== null" class="spec-confirm-overlay" @click.self="specImageConfirmIndex = null">
      <div class="spec-confirm">
        <button class="spec-confirm__close" @click="specImageConfirmIndex = null">×</button>
        <h3>仅支持1组规格添加图片</h3>
        <p>开启后，其它规格将不支持添加图片</p>
        <div><button class="publish-btn publish-btn--cancel" @click="specImageConfirmIndex = null">取消</button><button class="publish-btn publish-btn--primary" @click="confirmSpecImages">确定开启</button></div>
      </div>
    </div>
  </Transition>

  <!-- 批量发布进度 -->
  <Transition name="publish-preview">
    <div v-if="batchProgress" class="batch-progress-overlay" @click.stop>
      <div class="batch-progress-modal">
        <div class="batch-progress__title">批量发布进度</div>
        <div class="batch-progress__bar-wrap">
          <div class="batch-progress__bar" :style="{ width: `${batchProgressPercent}%` }"></div>
        </div>
        <div class="batch-progress__stats">
          <span class="batch-progress__stat">总数 {{ batchProgress.total }}</span>
          <span class="batch-progress__stat batch-progress__stat--ok">成功 {{ batchProgress.successCount }}</span>
          <span class="batch-progress__stat batch-progress__stat--fail">失败 {{ batchProgress.failedCount }}</span>
          <span class="batch-progress__stat">待发 {{ batchProgress.pendingCount }}</span>
        </div>
        <div class="batch-progress__status">
          状态：{{ batchProgress.status === 'running' ? '进行中...' : batchProgress.status }}
        </div>
        <div class="batch-progress__actions">
          <button
            v-if="batchProgress.status === 'running'"
            class="publish-btn publish-btn--cancel"
            @click="closeBatchProgress"
          >
            后台执行
          </button>
          <button
            v-else
            class="publish-btn publish-btn--primary"
            @click="closeBatchProgress"
          >
            完成
          </button>
        </div>
      </div>
    </div>
  </Transition>

  <!-- 大图预览（PRD 3.2.1） -->
  <Transition name="publish-preview">
    <div v-if="previewSrc" class="publish-preview" @click="closePreview" @keydown="onPreviewKeydown" tabindex="0">
      <img :src="previewSrc" class="publish-preview__img" />
      <button class="publish-preview__close" @click.stop="closePreview" title="关闭">
        <svg width="20" height="20" viewBox="0 0 14 14" fill="none">
          <path d="M1 1L13 13M13 1L1 13" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>
        </svg>
      </button>
    </div>
  </Transition>
</template>

<style scoped>
/* ============================================================
   Overlay
   ============================================================ */
.publish-overlay {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.2);
  z-index: 900;
  backdrop-filter: blur(4px);
  -webkit-backdrop-filter: blur(4px);
  display: flex;
  align-items: center;
  justify-content: center;
}

/* ============================================================
   Desktop Dialog
   ============================================================ */
.publish-dialog {
  width: 800px;
  max-width: 90vw;
  max-height: 90vh;
  background: rgba(255, 255, 255, 0.55);
  backdrop-filter: blur(28px) saturate(1.8);
  -webkit-backdrop-filter: blur(28px) saturate(1.8);
  border: 1px solid rgba(255, 255, 255, 0.75);
  border-radius: 14px;
  box-shadow: 0 16px 48px rgba(0, 0, 0, 0.16), 0 2px 8px rgba(0, 0, 0, 0.08);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  animation: dialog-in 0.25s cubic-bezier(0.25, 0.1, 0.25, 1);
}

@keyframes dialog-in {
  from { opacity: 0; transform: scale(0.96) translateY(8px); }
  to { opacity: 1; transform: scale(1) translateY(0); }
}

.publish-dialog__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 0.5px solid rgba(60, 60, 67, 0.12);
  flex-shrink: 0;
}

.publish-dialog__title {
  font-size: 16px;
  font-weight: 600;
  color: #1c1c1e;
}

.publish-dialog__close {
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
  transition: all 0.2s cubic-bezier(0.25, 0.1, 0.25, 1);
}

@media (hover: hover) {
  .publish-dialog__close:hover {
    background: rgba(0, 0, 0, 0.1);
    color: #1c1c1e;
  }
}

.publish-dialog__body {
  display: flex;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.publish-dialog__sidebar {
  width: 220px;
  flex-shrink: 0;
  border-right: 0.5px solid rgba(60, 60, 67, 0.12);
  padding: 12px;
  overflow-y: auto;
  -webkit-overflow-scrolling: touch;
}

.publish-dialog__content {
  flex: 1;
  min-width: 0;
  overflow-y: auto;
  padding: 16px 20px;
  -webkit-overflow-scrolling: touch;
  scrollbar-width: thin;
  scrollbar-color: rgba(0, 0, 0, 0.12) transparent;
}

.publish-dialog__content::-webkit-scrollbar {
  width: 5px;
}

.publish-dialog__content::-webkit-scrollbar-track {
  background: transparent;
}

.publish-dialog__content::-webkit-scrollbar-thumb {
  background: rgba(0, 0, 0, 0.12);
  border-radius: 3px;
}

.publish-dialog__footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 20px;
  border-top: 0.5px solid rgba(60, 60, 67, 0.12);
  flex-shrink: 0;
}

.publish-dialog__footer-right {
  display: flex;
  gap: 8px;
}

/* ============================================================
   Mobile Full-screen
   ============================================================ */
.publish-mobile {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(255, 255, 255, 0.72);
  backdrop-filter: blur(28px) saturate(1.8);
  -webkit-backdrop-filter: blur(28px) saturate(1.8);
  z-index: 901;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  animation: mobile-slide-in 0.3s cubic-bezier(0.25, 0.1, 0.25, 1);
}

@keyframes mobile-slide-in {
  from { transform: translateX(100%); }
  to { transform: translateX(0); }
}

.publish-mobile__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 12px;
  padding-top: max(8px, env(safe-area-inset-top, 8px));
  border-bottom: 1px solid rgba(255, 255, 255, 0.75);
  flex-shrink: 0;
  height: 48px;
}

.publish-mobile__back {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  height: 36px;
  padding: 0 8px;
  font-size: 16px;
  font-weight: 500;
  color: #0A84FF;
  background: none;
  border: none;
  cursor: pointer;
  -webkit-tap-highlight-color: transparent;
}

.publish-mobile__title {
  font-size: 16px;
  font-weight: 600;
  color: #1c1c1e;
}

.publish-mobile__body {
  flex: 1;
  overflow-y: auto;
  min-height: 0;
  -webkit-overflow-scrolling: touch;
}

.publish-mobile__drafts {
  padding: 12px;
  border-bottom: 0.5px solid rgba(60, 60, 67, 0.12);
}

.publish-mobile__footer {
  display: flex;
  gap: 8px;
  padding: 12px 16px;
  padding-bottom: max(12px, env(safe-area-inset-bottom, 12px));
  border-top: 0.5px solid rgba(60, 60, 67, 0.12);
  flex-shrink: 0;
}

/* ============================================================
   Form Styles
   ============================================================ */
.publish-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.publish-form__section {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.publish-form__section--half {
  flex: 1;
  min-width: 0;
}

.publish-form__row {
  display: flex;
  gap: 12px;
}

.publish-form__label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  font-weight: 500;
  color: rgba(28, 28, 30, 0.55);
}

.publish-form__counter {
  font-size: 12px;
  font-weight: 400;
  color: rgba(142, 142, 147, 0.8);
}

.publish-form__counter--warn {
  color: #FF453A;
}

.publish-form__input,
.publish-form__textarea,
.publish-form__select {
  width: 100%;
  height: 38px;
  padding: 0 12px;
  font-size: 14px;
  color: #1c1c1e;
  background: rgba(255, 255, 255, 0.65);
  border: 1px solid rgba(60, 60, 67, 0.12);
  border-radius: 10px;
  outline: none;
  transition: all 0.2s cubic-bezier(0.25, 0.1, 0.25, 1);
  box-sizing: border-box;
}

.publish-form__textarea {
  height: auto;
  padding: 10px 12px;
  resize: vertical;
  min-height: 72px;
  font-family: inherit;
}

.publish-form__select {
  appearance: none;
  background-image: url("data:image/svg+xml,%3Csvg width='12' height='8' viewBox='0 0 12 8' fill='none' xmlns='http://www.w3.org/2000/svg'%3E%3Cpath d='M1 1.5L6 6.5L11 1.5' stroke='%238e8e93' stroke-width='1.5' stroke-linecap='round' stroke-linejoin='round'/%3E%3C/svg%3E");
  background-repeat: no-repeat;
  background-position: right 12px center;
  padding-right: 32px;
  cursor: pointer;
}

.publish-form__input:focus,
.publish-form__textarea:focus,
.publish-form__select:focus {
  border-color: #0A84FF;
  background: rgba(255, 255, 255, 0.85);
  box-shadow: 0 0 0 3px rgba(10, 132, 255, 0.12);
}

.publish-form__input::placeholder,
.publish-form__textarea::placeholder {
  color: rgba(142, 142, 147, 0.6);
}

.publish-form__radio-group {
  display: flex;
  gap: 16px;
}

.publish-form__radio {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  color: #1c1c1e;
  cursor: pointer;
}

.publish-form__radio input[type="radio"] {
  width: 16px;
  height: 16px;
  accent-color: #0A84FF;
  cursor: pointer;
}

/* ============================================================
   Image Upload
   ============================================================ */
.publish-images {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.publish-images__item {
  position: relative;
  width: 80px;
  height: 80px;
  border-radius: 10px;
  overflow: hidden;
  border: 2px solid transparent;
  transition: border-color 0.2s;
}

.publish-images__item--cover {
  border-color: #0A84FF;
}

.publish-images__item img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.publish-images__actions {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  display: flex;
  opacity: 0;
  transition: opacity 0.2s;
  background: linear-gradient(transparent, rgba(0, 0, 0, 0.5));
  padding: 4px;
  gap: 4px;
  justify-content: center;
}

.publish-images__item:hover .publish-images__actions {
  opacity: 1;
}

.publish-images__actions button {
  height: 22px;
  padding: 0 6px;
  font-size: 11px;
  font-weight: 500;
  color: #fff;
  background: rgba(255, 255, 255, 0.2);
  border: none;
  border-radius: 6px;
  cursor: pointer;
  backdrop-filter: blur(8px);
}

.publish-images__actions button:hover {
  background: rgba(255, 255, 255, 0.35);
}

.publish-images__delete {
  color: #FF453A !important;
}

.publish-images__badge {
  position: absolute;
  top: 4px;
  left: 4px;
  font-size: 10px;
  font-weight: 600;
  color: #fff;
  background: #0A84FF;
  padding: 2px 6px;
  border-radius: 6px;
  line-height: 1;
}

.publish-images__upload {
  width: 80px;
  height: 80px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  border: 1.5px dashed rgba(60, 60, 67, 0.2);
  border-radius: 10px;
  cursor: pointer;
  color: rgba(142, 142, 147, 0.7);
  transition: all 0.2s;
  background: rgba(255, 255, 255, 0.4);
}

.publish-images__upload:hover {
  border-color: #0A84FF;
  color: #0A84FF;
  background: rgba(10, 132, 255, 0.04);
}

.publish-images__upload span {
  font-size: 11px;
}

/* ============================================================
   Buttons
   ============================================================ */
.publish-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 38px;
  padding: 0 20px;
  font-size: 14px;
  font-weight: 500;
  border-radius: 10px;
  border: none;
  cursor: pointer;
  transition: all 0.2s cubic-bezier(0.25, 0.1, 0.25, 1);
  -webkit-tap-highlight-color: transparent;
  white-space: nowrap;
}

.publish-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.publish-btn--primary {
  background: #0A84FF;
  color: #fff;
}

@media (hover: hover) {
  .publish-btn--primary:hover:not(:disabled) {
    background: #0070E0;
  }
}

.publish-btn--primary:active:not(:disabled) {
  transform: scale(0.97);
}

.publish-btn--draft {
  background: rgba(10, 132, 255, 0.1);
  color: #0A84FF;
}

@media (hover: hover) {
  .publish-btn--draft:hover:not(:disabled) {
    background: rgba(10, 132, 255, 0.18);
  }
}

.publish-btn--draft:active:not(:disabled) {
  transform: scale(0.97);
}

.publish-btn--cancel {
  background: rgba(120, 120, 128, 0.12);
  color: rgba(28, 28, 30, 0.55);
}

@media (hover: hover) {
  .publish-btn--cancel:hover:not(:disabled) {
    background: rgba(120, 120, 128, 0.2);
  }
}

/* ============================================================
   Transition
   ============================================================ */
.publish-dialog-enter-active,
.publish-dialog-leave-active {
  transition: opacity 0.2s ease;
}

.publish-dialog-enter-from,
.publish-dialog-leave-to {
  opacity: 0;
}

/* ============================================================
   Responsive
   ============================================================ */
@media screen and (max-width: 768px) {
  .publish-form__row {
    flex-direction: column;
    gap: 16px;
  }

  .publish-images__item {
    width: 72px;
    height: 72px;
  }

  .publish-images__upload {
    width: 72px;
    height: 72px;
  }

  .publish-btn {
    flex: 1;
    height: 44px;
  }
}

/* URL 图片输入行 */
.publish-images__url-row {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-top: 8px;
}

.publish-images__url-row .publish-form__input {
  flex: 1;
}

.publish-btn--secondary {
  flex: none;
  padding: 0 16px;
  height: 36px;
  border-radius: 8px;
  border: 1px solid rgba(0, 122, 255, 0.4);
  background: rgba(0, 122, 255, 0.08);
  color: #007aff;
  font-size: 13px;
  cursor: pointer;
  transition: background .15s;
}

.publish-btn--secondary:hover:not(:disabled) {
  background: rgba(0, 122, 255, 0.16);
}

.publish-btn--secondary:disabled {
  opacity: .5;
  cursor: not-allowed;
}

/* 拖拽排序视觉反馈 */
.publish-images__item[draggable="true"] img {
  cursor: grab;
}

.publish-images__item.dragging img {
  opacity: .5;
}

/* 加载提示 */
.publish-form__hint {
  font-size: 12px;
  color: #8e8e93;
  font-weight: normal;
  margin-left: 6px;
}

/* 大图预览 */
.publish-preview {
  position: fixed;
  inset: 0;
  z-index: 2000;
  background: rgba(0, 0, 0, 0.86);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 48px;
  cursor: zoom-out;
}

.publish-preview__img {
  max-width: 92vw;
  max-height: 90vh;
  object-fit: contain;
  border-radius: 8px;
  box-shadow: 0 8px 40px rgba(0, 0, 0, 0.5);
}

.publish-preview__close {
  position: absolute;
  top: 24px;
  right: 24px;
  width: 40px;
  height: 40px;
  border: none;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.18);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: background .15s;
}

.publish-preview__close:hover {
  background: rgba(255, 255, 255, 0.3);
}

.publish-preview-enter-active,
.publish-preview-leave-active {
  transition: opacity .2s ease;
}

.publish-preview-enter-from,
.publish-preview-leave-to {
  opacity: 0;
}

/* ============================================================
   Target Account Multi-Select (多账号发布)
   ============================================================ */
.publish-dialog__footer-left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  flex: 1;
  overflow: hidden;
}

.publish-target__label {
  font-size: 12px;
  color: rgba(28, 28, 30, 0.6);
  white-space: nowrap;
  flex-shrink: 0;
}

.publish-target__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  min-width: 0;
}

.publish-target__chips--scroll {
  flex-wrap: nowrap;
  overflow-x: auto;
  -webkit-overflow-scrolling: touch;
  scrollbar-width: none;
}

.publish-target__chips--scroll::-webkit-scrollbar {
  display: none;
}

.publish-target__chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 10px;
  font-size: 12px;
  color: rgba(28, 28, 30, 0.7);
  background: rgba(255, 255, 255, 0.6);
  border: 1px solid rgba(60, 60, 67, 0.16);
  border-radius: 14px;
  cursor: pointer;
  white-space: nowrap;
  transition: all 0.2s;
  -webkit-tap-highlight-color: transparent;
}

.publish-target__chip input {
  width: 13px;
  height: 13px;
  accent-color: #0A84FF;
  margin: 0;
  cursor: pointer;
}

.publish-target__chip--on {
  color: #0A84FF;
  background: rgba(10, 132, 255, 0.1);
  border-color: rgba(10, 132, 255, 0.4);
}

.publish-target__empty {
  font-size: 12px;
  color: rgba(142, 142, 147, 0.7);
}

.publish-mobile__target {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 16px;
  border-top: 0.5px solid rgba(60, 60, 67, 0.08);
  flex-shrink: 0;
}

/* ============================================================
   Batch Progress Modal
   ============================================================ */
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
  background: rgba(255, 255, 255, 0.9);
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
}

.batch-progress__stat {
  font-size: 12px;
  color: rgba(28, 28, 30, 0.7);
}

.batch-progress__stat--ok {
  color: #34C759;
  font-weight: 600;
}

.batch-progress__stat--fail {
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

.batch-progress__actions .publish-btn {
  min-width: 120px;
}

/* ============================================================
   AI 智能优化
   ============================================================ */
.publish-ai {
  background: linear-gradient(135deg, rgba(10, 132, 255, 0.06), rgba(175, 82, 222, 0.06));
  border: 1px solid rgba(10, 132, 255, 0.18);
  border-radius: 10px;
  padding: 12px;
}

.publish-ai__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.publish-ai__title {
  font-size: 13px;
  font-weight: 600;
  color: #0A84FF;
}

.publish-btn--ai {
  height: 30px;
  padding: 0 14px;
  font-size: 12px;
  font-weight: 500;
  border-radius: 8px;
  border: 1px solid rgba(10, 132, 255, 0.4);
  background: rgba(10, 132, 255, 0.1);
  color: #0A84FF;
  cursor: pointer;
  transition: all 0.2s;
  white-space: nowrap;
}

.publish-btn--ai:hover:not(:disabled) {
  background: rgba(10, 132, 255, 0.18);
}

.publish-btn--ai:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.publish-ai__result {
  margin-top: 10px;
  padding: 10px;
  background: rgba(255, 255, 255, 0.6);
  border: 1px solid rgba(60, 60, 67, 0.1);
  border-radius: 8px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.publish-ai__notice {
  padding: 7px 9px;
  border-radius: 6px;
  background: rgba(10, 132, 255, 0.08);
  color: #0068d6;
  font-size: 12px;
  line-height: 1.45;
}

.publish-ai__notice--fallback {
  background: rgba(255, 149, 0, 0.12);
  color: #9a5b00;
}

.publish-ai__row {
  display: flex;
  gap: 6px;
  font-size: 12px;
  line-height: 1.5;
}

.publish-ai__label {
  color: rgba(28, 28, 30, 0.55);
  flex-shrink: 0;
  white-space: nowrap;
}

.publish-ai__text {
  color: #1c1c1e;
  flex: 1;
  min-width: 0;
  word-break: break-word;
}

.publish-ai__apply {
  align-self: flex-end;
  height: 30px;
  padding: 0 16px;
  margin-top: 4px;
}

/* Goofish-inspired desktop publishing sheet */
.publish-dialog { width: min(1120px, 94vw); max-height: 94vh; border-radius: 20px; background: #fff; border: 1px solid #e9e9e6; box-shadow: 0 28px 90px rgba(30, 31, 27, .18); }
.publish-dialog__header { min-height: 72px; padding: 14px 28px; background: #fff; border-bottom: 1px solid #eeeeea; }
.publish-dialog__header > div:first-child { display: flex; align-items: baseline; gap: 12px; }
.publish-dialog__eyebrow { color: #aaa99f; font: 600 9px/1.2 ui-monospace, SFMono-Regular, Menlo, monospace; letter-spacing: .16em; }
.publish-dialog__title { margin: 0; color: #171813; font-family: "Noto Serif SC", "Songti SC", serif; font-size: 23px; font-weight: 800; }
.publish-dialog__header-note { margin-left: auto; margin-right: 18px; color: #8a8a83; font-size: 12px; }
.publish-dialog__header-note i { display: inline-block; width: 7px; height: 7px; margin-right: 6px; border-radius: 50%; background: #d7ff18; box-shadow: 0 0 0 4px rgba(215,255,24,.18); }
.publish-dialog__content { padding: 0; background: #f7f7f4; }
.publish-sheet { display: grid; grid-template-columns: 40% 60%; }
.publish-sheet section { padding: 28px; background: #fff; }
.publish-sheet__media { grid-row: span 2; border-right: 1px solid #e9e9e4; }
.publish-sheet__details { border-bottom: 1px solid #e9e9e4; }
.publish-sheet__trade { grid-column: 1 / -1; border-top: 8px solid #f4f4f0; }
.publish-section-title { display: flex; align-items: center; gap: 10px; margin-bottom: 18px; color: #181914; }
.publish-section-title b { display: grid; place-items: center; width: 27px; height: 27px; border-radius: 50%; color: #181914; background: #dfff22; font: 800 11px/1 ui-monospace, monospace; }
.publish-section-title span { font-size: 16px; font-weight: 750; }
.publish-section-title em { margin-left: auto; color: #aaa9a1; font-size: 11px; font-style: normal; font-weight: 400; }
.publish-images--desktop { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; }
.publish-images--desktop .publish-images__item, .publish-images--desktop .publish-images__upload { width: 100%; height: auto; aspect-ratio: 1; border-radius: 9px; }
.publish-images--desktop .publish-images__item--cover { border-color: #1e1f1a; }
.publish-images--desktop .publish-images__upload { border: 1px dashed #c6c6bd; background: #fafaf7; color: #77776f; }
.publish-images--desktop .publish-images__upload strong { font-size: 12px; }
.publish-images--desktop .publish-images__upload small { color: #aaa99f; font-size: 10px; }
.publish-media-tip { margin-top: 14px; color: #9a9990; font-size: 11px; }
.publish-media-tip span { margin-right: 6px; padding: 2px 5px; color: #3a3b35; background: #e9e9e3; border-radius: 3px; font: 700 9px ui-monospace, monospace; }
.publish-description-box { position: relative; overflow: hidden; border: 1px solid #deded8; border-radius: 12px; transition: .2s; }
.publish-description-box:focus-within { border-color: #9fa11b; box-shadow: 0 0 0 3px rgba(215,255,24,.18); }
.publish-title-line { display: flex; align-items: center; border-bottom: 1px solid #ecece7; }
.publish-title-line input { flex: 1; min-width: 0; padding: 15px 16px; border: 0; outline: 0; color: #20211c; font: 700 15px inherit; }
.publish-title-line span { padding-right: 14px; color: #aaa99f; font-size: 11px; }
.publish-title-line span.warn { color: #e34f35; }
.publish-description-box textarea { display: block; width: 100%; min-height: 142px; padding: 14px 16px 46px; resize: vertical; border: 0; outline: 0; box-sizing: border-box; color: #44453e; font: 13px/1.8 inherit; }
.publish-ai-trigger { position: absolute; right: 10px; bottom: 9px; padding: 7px 11px; border: 0; border-radius: 7px; background: #20211c; color: #fff; cursor: pointer; font-size: 11px; }
.publish-ai-trigger span { margin-right: 5px; color: #dfff22; }
.publish-trade-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 18px 20px; }
.publish-field { display: flex; flex-direction: column; gap: 7px; min-width: 0; color: #696961; font-size: 12px; }
.publish-field > span { font-weight: 650; }
.publish-field i { color: #adaca4; font-size: 10px; font-style: normal; font-weight: 400; }
.publish-field--wide { grid-column: span 2; }
.publish-field .publish-form__input, .publish-field .publish-form__select, .publish-field .publish-form__textarea { border-radius: 8px; background-color: #fafaf7; border-color: #dfdfd9; }
.publish-field--price .publish-price-input { border-color: #b7b89c; background: #fffff9; }
.publish-price-input { display: flex; align-items: center; height: 38px; overflow: hidden; border: 1px solid #dfdfd9; border-radius: 8px; background: #fafaf7; }
.publish-price-input b { padding-left: 12px; color: #f05a39; font-family: Georgia, serif; font-size: 17px; }
.publish-price-input input { width: 100%; min-width: 0; padding: 0 10px; border: 0; outline: 0; background: transparent; color: #22231e; font-size: 15px; font-weight: 700; }
.publish-price-input--muted b { color: #888880; }
.publish-form--legacy { display: none; }
.publish-dialog__footer { padding: 14px 28px; background: #fff; border-top: 1px solid #e8e8e2; }
.publish-btn { border-radius: 8px; }
.publish-btn--primary { min-width: 130px; background: #dfff22; color: #181914; font-weight: 750; box-shadow: inset 0 0 0 1px rgba(50,52,20,.08); }
.publish-btn--primary:hover:not(:disabled) { background: #d3f51f; }
.publish-btn--draft { background: #f1f1ed; color: #44453e; }
.publish-target__chip--on { border-color: #b7cc18; background: #f7ffd2; color: #343715; }

@media screen and (max-width: 960px) {
  .publish-sheet { grid-template-columns: 1fr; }
  .publish-sheet__media { grid-row: auto; border-right: 0; border-bottom: 1px solid #e9e9e4; }
  .publish-sheet__trade { grid-column: auto; }
  .publish-trade-grid { grid-template-columns: repeat(2, 1fr); }
}

/* Prototype alignment: spacious, single-column native Goofish form */
.publish-overlay { background: rgba(34, 36, 38, .18); backdrop-filter: none; }
.publish-dialog { width: min(1040px, 94vw); max-height: 95vh; border-radius: 18px; background: #f4f6f8; box-shadow: 0 18px 60px rgba(0,0,0,.14); }
.publish-dialog__header { min-height: 68px; padding: 10px 24px; }
.publish-dialog__header > div:first-child { display: block; }
.publish-dialog__title { font-family: inherit; font-size: 24px; font-weight: 700; }
.publish-dialog__body { background: #f4f6f8; }
.publish-dialog__content { padding: 16px 24px 28px; background: #f4f6f8; }
.publish-sheet { display: block; overflow: hidden; border-radius: 16px; background: #fff; }
.publish-sheet section { padding: 26px 24px; }
.publish-sheet__media { border: 0; padding-bottom: 10px !important; }
.publish-sheet__details { border: 0; padding-top: 8px !important; }
.publish-sheet__trade { border: 0; padding-top: 18px !important; }
.publish-section-title { margin: 0 0 22px; }
.publish-section-title b, .publish-section-title em { display: none; }
.publish-section-title span { font-size: 18px; font-weight: 700; }
.publish-prototype-label { display: block; margin: 0 0 12px; color: #55564f; font-size: 13px; }
.publish-prototype-label i { color: #ef4f42; font-style: normal; }
.publish-images--desktop { display: flex; }
.publish-images--desktop .publish-images__item,
.publish-images--desktop .publish-images__upload { width: 96px; height: 96px; aspect-ratio: auto; border: 0; border-radius: 9px; background: #f7f7f7; }
.publish-images--desktop .publish-images__upload { color: #b3b4b5; }
.publish-images__url-row { max-width: 490px; }
.publish-description-box { border-radius: 5px; box-shadow: none !important; }
.publish-title-line input { font-weight: 400; }
.publish-description-box textarea { min-height: 130px; }
.publish-ai-trigger { background: #fff7cc; color: #7a6500; border: 1px solid #f1d600; }
.publish-ai-trigger span { color: #dfb900; }
.publish-trade-grid { grid-template-columns: repeat(2, minmax(0, 236px)); gap: 28px 16px; }
.publish-field--wide { grid-column: span 2; max-width: 500px; }
.publish-field:nth-child(1), .publish-field:nth-child(2), .publish-field:nth-child(3) { max-width: 236px; }
.publish-field:nth-child(6) { grid-column: 1 / -1; }
.publish-field .publish-form__input, .publish-field .publish-form__select,
.publish-field .publish-form__textarea, .publish-price-input { background: #fff; border-radius: 5px; }
.publish-form__radio-group { min-height: 38px; align-items: center; }
.publish-form__radio input[type="radio"] { accent-color: #ffdc00; }
.publish-dialog__footer { justify-content: center; min-height: 72px; padding: 10px 24px; }
.publish-dialog__footer-left, .publish-btn--cancel { display: none; }
.publish-dialog__footer-right { width: 100%; justify-content: center; }
.publish-btn--primary { min-width: 240px; height: 48px; border-radius: 24px; background: #ffe10b; font-size: 16px; font-weight: 500; }
.publish-btn--primary:hover:not(:disabled) { background: #f6d900; }
.publish-btn--draft { position: absolute; right: 30px; background: transparent; color: #777; }
.publish-sheet__specs { border-top: 1px solid #f0f0ec; }
.publish-spec-group { display: flex; align-items: flex-start; gap: 12px; margin-bottom: 16px; padding: 16px 12px; border-radius: 9px; background: #f7f7f7; }
.publish-spec-drag { padding-top: 8px; color: #777; cursor: grab; }
.publish-spec-content { flex: 1; min-width: 0; }
.publish-spec-head { display: flex; align-items: center; gap: 14px; }
.publish-spec-head .publish-form__select { width: 236px; background-color: #fff; border-radius: 5px; }
.publish-spec-switch { display: flex; align-items: center; gap: 7px; color: #555; font-size: 12px; }
.publish-spec-switch button { width: 34px; height: 19px; padding: 2px; border: 0; border-radius: 12px; background: #d8d9dc; cursor: pointer; transition: .2s; }
.publish-spec-switch button i { display: block; width: 15px; height: 15px; border-radius: 50%; background: #fff; transition: .2s; }
.publish-spec-switch button.on { background: #ffdc00; }
.publish-spec-switch button.on i { transform: translateX(15px); }
.publish-spec-values { display: flex; flex-wrap: wrap; gap: 10px; margin-top: 12px; }
.publish-spec-value { display: flex; width: 236px; }
.publish-spec-value input { border-radius: 5px 0 0 5px; background: #fff; }
.publish-spec-value > button { width: 34px; border: 1px solid #ddd; border-left: 0; border-radius: 0 5px 5px 0; background: #fff; color: #aaa; cursor: pointer; }
.publish-spec-value .publish-spec-image { flex: 0 0 38px; height: 38px; padding: 3px; border-radius: 0; color: #888; }
.publish-spec-image img { width: 100%; height: 100%; border-radius: 3px; object-fit: cover; }
.publish-spec-add-value { height: 38px; padding: 0 14px; border: 1px dashed #d1d1cc; border-radius: 5px; background: transparent; color: #777; cursor: pointer; }
.publish-spec-remove { margin-left: auto; border: 0; background: transparent; color: #aaa; cursor: pointer; font-size: 18px; }
.publish-spec-add { min-width: 250px; height: 36px; border: 0; border-radius: 20px; background: #f7f7f7; color: #777; cursor: pointer; }
.publish-spec-add:disabled { opacity: .55; cursor: not-allowed; }
.spec-confirm-overlay { position: fixed; inset: 0; z-index: 2100; display: grid; place-items: center; background: rgba(0,0,0,.42); }
.spec-confirm { position: relative; width: 350px; padding: 26px; border-radius: 16px; background: #fff; text-align: center; box-shadow: 0 18px 50px rgba(0,0,0,.2); }
.spec-confirm h3 { margin: 0 0 8px; font-size: 18px; }
.spec-confirm p { margin: 0 0 24px; color: #888; font-size: 13px; }
.spec-confirm > div { display: flex; justify-content: center; gap: 12px; }
.spec-confirm .publish-btn { min-width: 112px; }
.spec-confirm .publish-btn--cancel { display: inline-flex; }
.spec-confirm__close { position: absolute; top: 12px; right: 14px; border: 0; background: transparent; font-size: 24px; cursor: pointer; }
@media screen and (max-width: 767px) {
  .publish-mobile .publish-btn--draft { position: static; background: rgba(10,132,255,.1); color: #0a84ff; }
  .publish-mobile .publish-btn--primary { min-width: 0; height: 44px; border-radius: 10px; }
  .publish-mobile-specs { padding: 14px 0; }
  .publish-mobile-specs .publish-spec-group { padding: 12px; }
  .publish-mobile-specs .publish-spec-head { align-items: center; }
  .publish-mobile-specs .publish-spec-head .publish-form__select { width: auto; flex: 1; }
  .publish-mobile-specs .publish-spec-switch { margin-top: 10px; }
  .publish-mobile-specs .publish-spec-value { width: 100%; }
  .publish-mobile-specs .publish-spec-add { width: 100%; }
}
</style>
