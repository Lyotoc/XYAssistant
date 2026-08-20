import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { request } from '@/utils/request'
import { getAccountList } from '@/api/account'
import { toast } from '@/utils/toast'

export type OpportunityMode = 'feed' | 'keyword' | 'shop'

export interface OpportunityItem {
  itemId: string
  title: string
  price: number | null
  originalPrice: number | null
  imageUrl: string
  imageUrls: string[]
  wantCount: number | null
  viewCount: number | null
  soldCount: number | null
  sellerSoldCount: number | null
  sellerItemCount: number | null
  city: string
  sellerId: string
  sellerToken: string
  sellerNick: string
  categoryId: string
  sourceType: OpportunityMode
  sourceChannel: string
  sourceUrl: string
  conditionName: string
}

interface FeedResponse {
  list: OpportunityItem[]
  channelId: string
  hasNextPage: boolean
  fetchedAt: string
  cached: boolean
  stale: boolean
  accountIdUsed: number | null
}

export interface OpportunityChannel {
  id: string
  label: string
  subtitle: string | null
}

export interface OpportunitySuggestion {
  keyword: string
  link: string | null
  type: 'keyword' | 'activity'
}

interface SuggestionResponse {
  suggestions: OpportunitySuggestion[]
  fetchedAt: string
  cached: boolean
}

export interface EvidenceData {
  aiSummary: string
  sampleCount: number
  totalCount: number
  minPrice: number
  priceP25: number
  priceMedian: number
  priceP75: number
  maxPrice: number
  currentPricePercentile: number | null
  wantMedian: number | null
  wantP75: number | null
  currentWantPercentile: number | null
  confidence: 'low' | 'medium' | 'high'
  partial: boolean
  analyzedAt: string
}

interface SearchItem {
  itemId?: string | null
  id?: number | null
  title?: string | null
  price?: number | null
  imageUrl?: string | null
  wantCount?: number | null
  viewCount?: number | null
  location?: string | null
  sellerId?: string | null
  sellerToken?: string | null
  sellerNick?: string | null
  sellerCredit?: string | null
  category?: string | null
  sourceUrl?: string | null
  conditionName?: string | null
}

interface SearchPage {
  list: SearchItem[]
  hasNextPage: boolean
  totalCount: number
  totalPage: number
  currentPage: number
  accountIdUsed: number | null
}

interface ItemDetail {
  itemId: string
  sellerId: string | null
  sellerNick: string | null
  viewCount: number | null
  soldCount: number | null
  sellerSoldCount: number | null
  sellerItemCount: number | null
  imageUrls: string[]
}

const COLLECTION_KEY = 'opportunity-collected-item-ids-v2'
const SEARCH_CACHE_KEY = 'opportunity-search-cache-v5'

function readCollection(): Set<string> {
  try {
    const value: unknown = JSON.parse(localStorage.getItem(COLLECTION_KEY) || '[]')
    return new Set(Array.isArray(value) ? value.filter((id): id is string => typeof id === 'string') : [])
  } catch {
    return new Set()
  }
}

function readSearchCache(): Record<string, SearchPage> {
  try {
    return JSON.parse(sessionStorage.getItem(SEARCH_CACHE_KEY) || '{}')
  } catch {
    return {}
  }
}

function extractShopUserId(input: string): string {
  const value = input.trim()
  if (/^\d{6,}$/.test(value)) return value
  return value.match(/[?&]userId=(\d+)/)?.[1] || value.match(/\/personal\/(\d+)/)?.[1] || ''
}

function numericSellerId(value: string | null | undefined): string {
  const normalized = value?.trim() || ''
  return /^\d+$/.test(normalized) ? normalized : ''
}

function normalizeSearchItem(item: SearchItem, mode: 'keyword' | 'shop'): OpportunityItem | null {
  const itemId = item.itemId || (item.id == null ? '' : String(item.id))
  if (!itemId) return null
  return {
    itemId,
    title: item.title?.trim() || '未命名商品',
    price: typeof item.price === 'number' ? item.price : null,
    originalPrice: null,
    imageUrl: item.imageUrl || '',
    imageUrls: item.imageUrl ? [item.imageUrl] : [],
    wantCount: typeof item.wantCount === 'number' ? item.wantCount : null,
    viewCount: typeof item.viewCount === 'number' ? item.viewCount : null,
    soldCount: null,
    sellerSoldCount: null,
    sellerItemCount: null,
    city: item.location || '',
    sellerId: numericSellerId(item.sellerId),
    sellerToken: item.sellerToken || '',
    sellerNick: item.sellerNick || item.sellerCredit || '',
    categoryId: item.category || '',
    sourceType: mode,
    sourceChannel: '',
    sourceUrl: item.sourceUrl || `https://www.goofish.com/item?id=${itemId}`,
    conditionName: item.conditionName || ''
  }
}

function normalizeFeedItem(item: OpportunityItem): OpportunityItem {
  return {
    ...item,
    imageUrls: Array.isArray(item.imageUrls) ? item.imageUrls : [],
    viewCount: typeof item.viewCount === 'number' ? item.viewCount : null,
    soldCount: typeof item.soldCount === 'number' ? item.soldCount : null,
    sellerSoldCount: typeof item.sellerSoldCount === 'number' ? item.sellerSoldCount : null,
    sellerItemCount: typeof item.sellerItemCount === 'number' ? item.sellerItemCount : null,
    sellerId: numericSellerId(item.sellerId),
    sellerToken: item.sellerToken || '',
    sourceType: 'feed'
  }
}

export function useOpportunity() {
  const route = useRoute()
  const router = useRouter()
  const initialMode = ['feed', 'keyword', 'shop'].includes(String(route.query.mode))
    ? route.query.mode as OpportunityMode
    : 'feed'

  const mode = ref<OpportunityMode>(initialMode)
  const query = ref(typeof route.query.q === 'string' ? route.query.q : '')
  const loading = ref(false)
  const list = ref<OpportunityItem[]>([])
  const selectedItemId = ref<string | null>(null)
  const detailLoading = ref(false)
  const detailRequestedIds = new Set<string>()
  const activeDataAccountId = ref<number | null>(null)
  const accounts = ref<any[]>([])
  const selectedAccountId = ref<number | undefined>(undefined)
  const publishTargetAccountIds = ref<number[]>([])
  const collectedIds = ref(readCollection())

  const currentPage = ref(Math.max(1, Number(route.query.page) || 1))
  const totalPage = ref(1)
  const totalCount = ref(0)
  const hasNextPage = ref(false)

  const feedMeta = ref<FeedResponse | null>(null)
  const activeChannel = ref('')
  const channels = ref<OpportunityChannel[]>([])
  const channelsLoaded = ref(false)
  const suggestions = ref<OpportunitySuggestion[]>([])
  const suggestionLoading = ref(false)

  const evidence = ref<EvidenceData | null>(null)
  const evidenceLoading = ref(false)
  const researchKeyword = ref('')

  const showPublishDialog = ref(false)
  const searchCache = readSearchCache()

  const selected = computed(() =>
    list.value.find(item => item.itemId === selectedItemId.value) || null
  )
  const collectedCount = computed(() =>
    list.value.filter(item => collectedIds.value.has(item.itemId)).length
  )
  const currentWantMedian = computed(() => {
    const values = list.value
      .map(item => item.wantCount)
      .filter((value): value is number => typeof value === 'number')
      .sort((a, b) => a - b)
    if (!values.length) return null
    const middle = Math.floor(values.length / 2)
    return values.length % 2
      ? values[middle]!
      : (values[middle - 1]! + values[middle]!) / 2
  })

  const publishPrefill = computed(() => {
    if (!selected.value) return null
    // categoryId 只是商机侧类目标记，不能当作闲鱼发布 categoryName；
    // 交给发布器按标题/图片自动推荐分类更稳妥。
    return {
      title: selected.value.title,
      description: '',
      price: selected.value.price,
      categoryName: '',
      conditionName: selected.value.conditionName,
      imageUrl: selected.value.imageUrl,
      imageUrls: selected.value.imageUrls.length
        ? selected.value.imageUrls
        : selected.value.imageUrl ? [selected.value.imageUrl] : []
    }
  })
  const currentAccountId = computed(() =>
    publishTargetAccountIds.value[0] ?? selectedAccountId.value ?? accounts.value[0]?.id ?? null
  )
  const shopAnalysisUrl = computed(() => {
    const sellerId = numericSellerId(selected.value?.sellerId)
    if (!sellerId) return ''
    return router.resolve({
      name: 'opportunity-discovery',
      query: { mode: 'shop', q: sellerId }
    }).href
  })

  const syncUrl = () => {
    const nextQuery: Record<string, string> = { mode: mode.value }
    if (query.value.trim()) nextQuery.q = query.value.trim()
    if (mode.value !== 'feed' && currentPage.value > 1) nextQuery.page = String(currentPage.value)
    if (mode.value === 'feed' && activeChannel.value) nextQuery.channel = activeChannel.value
    void router.replace({ query: nextQuery })
  }

  const clearSelection = () => {
    selectedItemId.value = null
    evidence.value = null
    researchKeyword.value = ''
  }

  const loadAccounts = async () => {
    const response = await getAccountList()
    if (response.code === 200 && response.data?.accounts) {
      accounts.value = response.data.accounts
      if (accounts.value.length && !publishTargetAccountIds.value.length) {
        publishTargetAccountIds.value = [accounts.value[0].id]
      }
    }
  }

  const loadFeed = async (refresh = false, channelId = activeChannel.value) => {
    loading.value = true
    clearSelection()
    try {
      const response = await request<FeedResponse>({
        url: '/opportunity/feed',
        method: 'post',
        data: { accountId: selectedAccountId.value, channelId, refresh }
      })
      if (response.code === 200 && response.data) {
        feedMeta.value = response.data
        activeDataAccountId.value =
          response.data.accountIdUsed ?? selectedAccountId.value ?? null
        activeChannel.value = response.data.channelId || ''
        list.value = (response.data.list || []).map(normalizeFeedItem)
        totalCount.value = list.value.length
        currentPage.value = 1
        totalPage.value = 1
        hasNextPage.value = false
        syncUrl()
      }
    } catch (error) {
      toast.error(`推荐加载失败：${(error as Error).message}`)
      list.value = []
    } finally {
      loading.value = false
    }
  }

  const cacheKey = (page: number) =>
    `${mode.value}:${selectedAccountId.value ?? 'auto'}:${query.value.trim().toLowerCase()}:${page}`

  const search = async (page = 1) => {
    const input = query.value.trim()
    if (!input) {
      toast.warning(mode.value === 'shop' ? '请粘贴闲鱼店铺链接' : '请输入商品关键词')
      return
    }
    const userId = mode.value === 'shop' ? extractShopUserId(input) : ''
    if (mode.value === 'shop' && !userId) {
      toast.error('店铺链接中未找到 userId，请粘贴完整的闲鱼个人主页链接')
      return
    }

    loading.value = true
    clearSelection()
    try {
      const key = cacheKey(page)
      let pageData = searchCache[key]
      if (!pageData) {
        const response = await request<SearchPage>({
          url: '/opportunity/search',
          method: 'post',
          data: {
            keyword: mode.value === 'shop' ? userId : input,
            sourceType: mode.value === 'shop' ? 'shop' : '',
            userId: mode.value === 'shop' ? userId : undefined,
            accountId: selectedAccountId.value,
            pageNum: page,
            // 店铺 xyh.item.list 对每页数量更严；关键词搜索沿用 PC HAR 的 30
            pageSize: mode.value === 'shop' ? 20 : 30
          }
        })
        if (response.code !== 200 || !response.data) return
        pageData = response.data
        searchCache[key] = pageData
        sessionStorage.setItem(SEARCH_CACHE_KEY, JSON.stringify(searchCache))
      }
      list.value = (pageData.list || [])
        .map(item => normalizeSearchItem(item, mode.value as 'keyword' | 'shop'))
        .filter((item): item is OpportunityItem => item !== null)
      currentPage.value = pageData.currentPage || page
      totalPage.value = pageData.totalPage || 1
      totalCount.value = pageData.totalCount || list.value.length
      hasNextPage.value = Boolean(pageData.hasNextPage)
      activeDataAccountId.value =
        pageData.accountIdUsed ?? selectedAccountId.value ?? null
      syncUrl()
    } catch (error) {
      toast.error(`搜索失败：${(error as Error).message}`)
      list.value = []
    } finally {
      loading.value = false
    }
  }

  const switchMode = async (nextMode: OpportunityMode) => {
    if (mode.value === nextMode) return
    mode.value = nextMode
    list.value = []
    currentPage.value = 1
    clearSelection()
    syncUrl()
    if (nextMode === 'feed') await loadFeed()
  }

  const loadChannels = async () => {
    if (channelsLoaded.value) return
    try {
      const response = await request<OpportunityChannel[]>({
        url: '/opportunity/channels',
        method: 'get',
        params: { accountId: selectedAccountId.value }
      })
      channels.value = response.data || []
      channelsLoaded.value = true
    } catch (error) {
      toast.error(`频道加载失败：${(error as Error).message}`)
    }
  }

  const chooseChannel = async (channelId: string) => {
    activeChannel.value = channelId
    await loadFeed(false, channelId)
  }

  const loadSuggestions = async (refresh = false) => {
    suggestionLoading.value = true
    try {
      const response = await request<SuggestionResponse>({
        url: '/opportunity/suggestions',
        method: 'post',
        data: { accountId: selectedAccountId.value, refresh }
      })
      suggestions.value = response.data?.suggestions || []
    } catch (error) {
      toast.error(`搜索灵感加载失败：${(error as Error).message}`)
    } finally {
      suggestionLoading.value = false
    }
  }

  const useSuggestion = async (keyword: string) => {
    mode.value = 'keyword'
    query.value = keyword
    currentPage.value = 1
    await search(1)
  }

  const loadItemDetail = async (itemId: string) => {
    detailLoading.value = true
    try {
      const response = await request<ItemDetail>({
        url: '/opportunity/item-detail',
        method: 'get',
        params: {
          itemId,
          accountId: selectedAccountId.value ?? activeDataAccountId.value
        }
      })
      if (response.code !== 200 || !response.data) return
      const index = list.value.findIndex(item => item.itemId === itemId)
      if (index < 0) return
      const current = list.value[index]!
      list.value[index] = {
        ...current,
        sellerId: numericSellerId(response.data.sellerId) || current.sellerId,
        sellerNick: response.data.sellerNick || current.sellerNick,
        viewCount: typeof response.data.viewCount === 'number'
          ? response.data.viewCount : current.viewCount,
        soldCount: typeof response.data.soldCount === 'number'
          ? response.data.soldCount : current.soldCount,
        sellerSoldCount: typeof response.data.sellerSoldCount === 'number'
          ? response.data.sellerSoldCount : current.sellerSoldCount,
        sellerItemCount: typeof response.data.sellerItemCount === 'number'
          ? response.data.sellerItemCount : current.sellerItemCount,
        imageUrls: response.data.imageUrls?.length
          ? response.data.imageUrls
          : current.imageUrls
      }
    } catch {
      // 补充详情失败不影响卡片已有数据的展示。
    } finally {
      if (selectedItemId.value === itemId) detailLoading.value = false
    }
  }

  const selectItem = (itemId: string) => {
    selectedItemId.value = itemId
    evidence.value = null
    researchKeyword.value = mode.value === 'keyword' ? query.value.trim() : selected.value?.title || ''
    detailLoading.value = false
    const needsRemoteDetail = !numericSellerId(selected.value?.sellerId)
      || selected.value?.viewCount == null
      || selected.value?.soldCount == null
    if (needsRemoteDetail && !detailRequestedIds.has(itemId)) {
      detailRequestedIds.add(itemId)
      void loadItemDetail(itemId)
    }
  }

  const toggleCollect = (itemId: string) => {
    const next = new Set(collectedIds.value)
    next.has(itemId) ? next.delete(itemId) : next.add(itemId)
    collectedIds.value = next
    localStorage.setItem(COLLECTION_KEY, JSON.stringify([...next]))
  }

  const analyzeSelected = async () => {
    if (!selected.value || !researchKeyword.value.trim()) return
    evidenceLoading.value = true
    evidence.value = null
    try {
      const response = await request<EvidenceData>({
        url: '/opportunity/analyze',
        method: 'post',
        data: {
          itemId: selected.value.itemId,
          accountId: selectedAccountId.value,
          researchKeyword: researchKeyword.value.trim(),
          title: selected.value.title,
          price: selected.value.price,
          wantCount: selected.value.wantCount,
          imageUrl: selected.value.imageUrl,
          category: selected.value.categoryId,
          location: selected.value.city
        }
      })
      if (response.code === 200 && response.data) evidence.value = response.data
    } catch (error) {
      toast.error(`市场证据分析失败：${(error as Error).message}`)
    } finally {
      evidenceLoading.value = false
    }
  }

  const togglePublishTarget = (accountId: number) => {
    const next = new Set(publishTargetAccountIds.value)
    next.has(accountId) ? next.delete(accountId) : next.add(accountId)
    publishTargetAccountIds.value = [...next]
  }

  const openPublish = () => {
    if (!selected.value) return
    if (!accounts.value.length) {
      toast.error('请先添加闲鱼账号')
      return
    }
    if (!publishTargetAccountIds.value.length) {
      toast.warning('请至少选择一个发布账号')
      return
    }
    showPublishDialog.value = true
  }

  watch(selectedAccountId, async () => {
    detailRequestedIds.clear()
    activeDataAccountId.value = selectedAccountId.value ?? null
    channelsLoaded.value = false
    channels.value = []
    suggestions.value = []
    if (mode.value === 'feed') await loadFeed()
    else if (query.value.trim()) await search(1)
  })

  onMounted(async () => {
    try {
      await loadAccounts()
    } catch (error) {
      toast.error(`账号加载失败：${(error as Error).message}`)
    }
    if (mode.value === 'feed') await loadFeed()
    else if (query.value.trim()) await search(currentPage.value)
  })

  return {
    mode,
    query,
    loading,
    list,
    selected,
    selectedItemId,
    detailLoading,
    accounts,
    selectedAccountId,
    publishTargetAccountIds,
    collectedIds,
    collectedCount,
    currentWantMedian,
    currentPage,
    totalPage,
    totalCount,
    hasNextPage,
    feedMeta,
    activeChannel,
    channels,
    channelsLoaded,
    suggestions,
    suggestionLoading,
    evidence,
    evidenceLoading,
    researchKeyword,
    showPublishDialog,
    publishPrefill,
    currentAccountId,
    shopAnalysisUrl,
    switchMode,
    loadFeed,
    search,
    loadChannels,
    chooseChannel,
    loadSuggestions,
    useSuggestion,
    selectItem,
    toggleCollect,
    analyzeSelected,
    togglePublishTarget,
    openPublish
  }
}
