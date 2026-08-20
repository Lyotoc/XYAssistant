<script setup lang="ts">
import { onMounted, onBeforeUnmount, ref, computed } from 'vue'
import { useMessageManager } from './useMessageManager'
import './messages.css'

import IconMessage from '@/components/icons/IconMessage.vue'
import IconRefresh from '@/components/icons/IconRefresh.vue'
import IconChevronDown from '@/components/icons/IconChevronDown.vue'
import IconChevronLeft from '@/components/icons/IconChevronLeft.vue'
import IconChevronRight from '@/components/icons/IconChevronRight.vue'
import IconImage from '@/components/icons/IconImage.vue'

// 商品模式组件
import GoodsSidebar from './components/GoodsSidebar.vue'
import MessageList from './components/MessageList.vue'

// 会话模式组件
import ConversationList from './components/ConversationList.vue'
import ChatWindow from './components/ChatWindow.vue'
import { displayBuyerName } from './messageDisplay'

// 会话模式API
import {
  getConversations,
  getChatMessages,
  markConversationRead,
  sendTextMessage,
  sendImageMessage,
  pollNewMessages
} from '@/api/message'
import { uploadImage } from '@/api/image'
import type { Conversation, ChatMessage } from '@/api/message'
import { toast } from '@/utils/toast'

const {
  loading,
  silentLoading,
  accounts,
  selectedAccountId,
  goodsIdFilter,
  conversationIdFilter,
  messageList,
  currentPage,
  pageSize,
  total,
  totalPages,
  filterCurrentAccount,
  goodsList,
  goodsTotal,
  goodsLoading,
  goodsHasMore,
  isMobile,
  mobileView,
  selectedGoodsForMobile,
  getCurrentAccountUnb,
  loadAccounts,
  loadMessages,
  loadGoodsList,
  loadMoreGoods,
  handleAccountChange,
  selectGoods,
  goBackToGoods,
  clearFilter,
  setConversationFilter,
  clearConversationFilter,
  handlePageChange,
  isUserMessage,
  getContentTypeText,
  getContentTypeColor,
  getContentTypeBg,
  formatMessageTime
} = useMessageManager()

// 视图模式：conversation=会话模式，goods=商品模式
const viewMode = ref<'conversation' | 'goods'>('conversation')

// 会话模式状态
const conversations = ref<Conversation[]>([])
const selectedConversation = ref<Conversation | null>(null)
const chatMessages = ref<ChatMessage[]>([])
const chatMessagesLoading = ref(false)
const conversationsLoading = ref(false)
const conversationsLoadingMore = ref(false)
const conversationsCursor = ref<number | undefined>()
const conversationsHasMore = ref(false)
const messagesLoadingMore = ref(false)
const messagesCursor = ref<number | undefined>()
const messagesHasMore = ref(false)
const historyAvailable = ref(true)
const historyMessage = ref('')
const sendInFlight = ref(false)
const lastMessageTime = ref(0)
const lastEventId = ref(0)
const pollCursorInitialized = ref(false)
const pollTimer = ref<number | null>(null)
const POLL_INTERVAL = 3000

// 分页按钮
const getPageButtons = () => {
  const buttons: number[] = []
  const maxVisible = 5
  let start = Math.max(1, currentPage.value - Math.floor(maxVisible / 2))
  const end = Math.min(totalPages.value, start + maxVisible - 1)
  start = Math.max(1, end - maxVisible + 1)
  for (let i = start; i <= end; i++) {
    buttons.push(i)
  }
  return buttons
}

// 手机端商品列表滚动容器
const mobileGoodsRef = ref<HTMLElement | null>(null)
// 商品侧栏折叠状态：默认展开（避免页面打开时看到一条空白的窄条）
const SIDEBAR_COLLAPSED_KEY = 'messages_sidebar_collapsed'
const sidebarCollapsed = ref(localStorage.getItem(SIDEBAR_COLLAPSED_KEY) === '1')
const toggleSidebarCollapsed = () => {
  sidebarCollapsed.value = !sidebarCollapsed.value
  window.localStorage.setItem(SIDEBAR_COLLAPSED_KEY, sidebarCollapsed.value ? '1' : '0')
}

const handleMobileGoodsScroll = () => {
  if (!mobileGoodsRef.value || goodsLoading.value) return
  const { scrollTop, scrollHeight, clientHeight } = mobileGoodsRef.value
  if (scrollTop + clientHeight >= scrollHeight - 50) {
    if (goodsList.value.length < goodsTotal.value) {
      loadMoreGoods()
    }
  }
}

const handleImgError = (e: Event) => {
  const img = e.target as HTMLImageElement
  img.style.display = 'none'
}

// ============ 会话模式方法 ============

// 加载会话列表
const loadConversations = async (append = false) => {
  if (!selectedAccountId.value || conversationsLoading.value || conversationsLoadingMore.value) return
  if (append && !conversationsHasMore.value) return
  append ? (conversationsLoadingMore.value = true) : (conversationsLoading.value = true)
  try {
    const res = await getConversations({
      accountId: selectedAccountId.value,
      pageNum: 1,
      pageSize: 30,
      cursor: append ? conversationsCursor.value : undefined
    })
    if (res.code === 200 && res.data) {
      const incoming = res.data.list || []
      if (append) {
        const existing = new Set(conversations.value.map(item => item.cid))
        conversations.value.push(...incoming.filter(item => !existing.has(item.cid)))
      } else {
        conversations.value = incoming
      }
      if (!append && !pollCursorInitialized.value) {
        const latestRemoteMessageTime = incoming.reduce(
          (latest, item) => Math.max(latest, Number(item.lastMessageTime) || 0),
          0
        )
        lastMessageTime.value = latestRemoteMessageTime || Date.now()
        lastEventId.value = 0
        pollCursorInitialized.value = true
      }
      conversationsCursor.value = res.data.nextCursor
      conversationsHasMore.value = Boolean(res.data.hasMore)
      if (res.data.profileWarning) {
        toast.warning(res.data.profileWarning)
      }
    }
  } catch (error) {
    console.error('加载会话列表失败:', error)
  } finally {
    conversationsLoading.value = false
    conversationsLoadingMore.value = false
  }
}

// 加载会话消息
const loadChatMessages = async (cid: string, append = false): Promise<boolean> => {
  if (!selectedAccountId.value || chatMessagesLoading.value || messagesLoadingMore.value) return false
  if (append && !messagesHasMore.value) return false
  append ? (messagesLoadingMore.value = true) : (chatMessagesLoading.value = true)
  try {
    const res = await getChatMessages({
      cid,
      accountId: selectedAccountId.value,
      pageNum: 1,
      pageSize: 20,
      cursor: append ? messagesCursor.value : undefined
    })
    if (res.code === 200 && res.data) {
      historyAvailable.value = res.data.historyAvailable !== false
      historyMessage.value = res.data.historyMessage || ''
      const incoming = res.data.list || []
      if (append) {
        const existing = new Set(chatMessages.value.map(item => item.pnmId))
        chatMessages.value = [
          ...incoming.filter(item => !existing.has(item.pnmId)),
          ...chatMessages.value
        ]
      } else {
        chatMessages.value = incoming
      }
      messagesCursor.value = res.data.nextCursor
      messagesHasMore.value = Boolean(res.data.hasMore)
      return true
    }
    return false
  } catch (error) {
    console.error('加载消息列表失败:', error)
    return false
  } finally {
    chatMessagesLoading.value = false
    messagesLoadingMore.value = false
  }
}

// 选择会话
const handleSelectConversation = async (conversation: Conversation) => {
  selectedConversation.value = conversation
  chatMessages.value = []
  messagesCursor.value = undefined
  messagesHasMore.value = false
  historyAvailable.value = true
  historyMessage.value = ''
  const loaded = await loadChatMessages(conversation.cid)
  if (loaded && historyAvailable.value
      && conversation.unreadCount > 0 && conversation.lastMessageId && selectedAccountId.value) {
    try {
      const result = await markConversationRead({
        accountId: selectedAccountId.value,
        cid: conversation.cid,
        lastMessageId: conversation.lastMessageId
      })
      if (result.code === 200) {
        conversation.unreadCount = 0
      }
    } catch (error) {
      console.error('标记会话已读失败:', error)
    }
  }
}

// 发送文本消息
const handleSendText = async (text: string) => {
  if (!selectedConversation.value || !selectedAccountId.value || sendInFlight.value) return
  
  sendInFlight.value = true
  try {
    const res = await sendTextMessage({
      accountId: selectedAccountId.value,
      cid: selectedConversation.value.cid,
      toId: selectedConversation.value.buyerUserId,
      text,
      pnmId: undefined
    })
    
    if (res.code === 200) {
      await loadChatMessages(selectedConversation.value.cid)
    } else {
      alert('发送失败: ' + res.message)
    }
  } catch (error) {
    console.error('发送消息失败:', error)
    alert('发送消息失败')
  } finally {
    sendInFlight.value = false
  }
}

// 发送图片消息
const handleSendImage = async (file: File) => {
  if (!selectedConversation.value || !selectedAccountId.value || sendInFlight.value) return
  
  sendInFlight.value = true
  try {
    const uploadRes = await uploadImage(selectedAccountId.value, file)
    
    if (uploadRes.code !== 200 || !uploadRes.data) {
      alert('图片上传失败: ' + (uploadRes.message || '未知错误'))
      return
    }
    
    const imageUrl = uploadRes.data
    
    const res = await sendImageMessage({
      accountId: selectedAccountId.value,
      cid: selectedConversation.value.cid,
      toId: selectedConversation.value.buyerUserId,
      imageUrl,
      width: 0,
      height: 0,
      pnmId: undefined
    })
    
    if (res.code === 200) {
      await loadChatMessages(selectedConversation.value.cid)
    } else {
      alert('发送失败: ' + res.message)
    }
  } catch (error) {
    console.error('发送图片失败:', error)
    alert('发送图片失败')
  } finally {
    sendInFlight.value = false
  }
}

// 轮询新消息
const startPolling = () => {
  if (pollTimer.value) {
    clearInterval(pollTimer.value)
  }
  
  pollTimer.value = window.setInterval(async () => {
    if (!selectedAccountId.value || !pollCursorInitialized.value) return
    
    try {
      const res = await pollNewMessages({
        accountId: selectedAccountId.value,
        lastMessageTime: lastMessageTime.value,
        lastEventId: lastEventId.value
      })
      
      if (res.code === 200 && res.data) {
        const { messages: newMessages, latestMessageTime, latestEventId, hasNewMessages } = res.data
        lastMessageTime.value = latestMessageTime
        lastEventId.value = latestEventId ?? lastEventId.value
        
        if (hasNewMessages && newMessages && newMessages.length > 0) {
          await loadConversations()
          
          if (selectedConversation.value) {
            const hasNewMessageForCurrentConversation = newMessages.some(
              (msg: ChatMessage) => msg.sId === selectedConversation.value?.cid
            )
            if (hasNewMessageForCurrentConversation) {
              await loadChatMessages(selectedConversation.value.cid)
            }
          }
        }
      }
    } catch (error) {
      console.error('轮询新消息失败:', error)
    }
  }, POLL_INTERVAL)
}

const stopPolling = () => {
  if (pollTimer.value) {
    clearInterval(pollTimer.value)
    pollTimer.value = null
  }
}

// 切换视图模式
const switchViewMode = (mode: 'conversation' | 'goods') => {
  viewMode.value = mode
  if (mode === 'conversation') {
    loadConversations()
    startPolling()
  } else {
    stopPolling()
    setConversationFilter(selectedConversation.value?.cid || '')
    loadMessages()
  }
}

// 账号变更处理
const handleAccountChangeForConversation = () => {
  lastMessageTime.value = 0
  lastEventId.value = 0
  pollCursorInitialized.value = false
  selectedConversation.value = null
  chatMessages.value = []
  conversationsCursor.value = undefined
  conversationsHasMore.value = false
  messagesCursor.value = undefined
  messagesHasMore.value = false
  historyAvailable.value = true
  historyMessage.value = ''
  loadConversations()
}

let refreshTimer: ReturnType<typeof setInterval> | null = null

onMounted(async () => {
  checkScreenSize()
  window.addEventListener('resize', checkScreenSize)
  await loadAccounts()
  
  // 默认加载会话模式
  if (viewMode.value === 'conversation') {
    loadConversations()
    startPolling()
  } else {
    refreshTimer = setInterval(() => {
      if (selectedAccountId.value) {
        loadMessages(true)
      }
    }, 3000)
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', checkScreenSize)
  stopPolling()
  if (refreshTimer) {
    clearInterval(refreshTimer)
    refreshTimer = null
  }
})

const checkScreenSize = () => {
  isMobile.value = window.innerWidth < 768
  if (!isMobile.value) {
    mobileView.value = 'goods'
  }
}
</script>

<template>
  <div class="messages">
    <!-- ========== 顶部工具栏 ========== -->
    <div class="messages__toolbar">
      <div class="messages__toolbar-left">
        <div class="messages__title-row">
          <div class="messages__title-icon">
            <IconMessage />
          </div>
          <h1 class="messages__title">消息管理</h1>
        </div>
        
        <!-- 视图切换按钮 -->
        <div class="messages__view-switcher">
          <button 
            class="messages__view-btn" 
            :class="{ 'messages__view-btn--active': viewMode === 'conversation' }"
            @click="switchViewMode('conversation')"
          >
            会话模式
          </button>
          <button 
            class="messages__view-btn" 
            :class="{ 'messages__view-btn--active': viewMode === 'goods' }"
            @click="switchViewMode('goods')"
          >
            商品模式
          </button>
        </div>
      </div>
      
      <div class="messages__toolbar-right">
        <!-- 账号选择 -->
        <div class="messages__select-wrap">
          <select
            v-model="selectedAccountId"
            class="messages__select"
            @change="viewMode === 'conversation' ? handleAccountChangeForConversation() : handleAccountChange()"
          >
            <option :value="null" disabled>选择账号</option>
            <option v-for="acc in accounts" :key="acc.id" :value="acc.id">
              {{ acc.accountNote || acc.unb }}
            </option>
          </select>
          <span class="messages__select-icon">
            <IconChevronDown />
          </span>
        </div>
        
        <!-- 商品模式下的过滤按钮 -->
        <button
          v-if="viewMode === 'goods'"
          class="messages__toggle"
          :class="{ 'messages__toggle--on': filterCurrentAccount }"
          @click="filterCurrentAccount = !filterCurrentAccount; currentPage = 1; loadMessages()"
          title="隐藏我发送的"
        >
          <span class="messages__toggle-track">
            <span class="messages__toggle-thumb"></span>
          </span>
        </button>
        
        <!-- 刷新按钮 -->
        <button
          class="messages__refresh-btn"
          :class="{ 'messages__refresh-btn--loading': loading || conversationsLoading }"
          :disabled="loading || conversationsLoading"
          @click="viewMode === 'conversation' ? loadConversations() : loadMessages()"
        >
          <IconRefresh />
        </button>
      </div>
    </div>

    <!-- ========== Desktop Layout ========== -->
    <template v-if="!isMobile">
      <!-- 会话模式 -->
      <div v-if="viewMode === 'conversation'" class="messages__conversation-view">
        <div class="chat-container">
          <!-- 左侧会话列表 -->
          <div class="chat-sidebar">
            <ConversationList
              :conversations="conversations"
              :loading="conversationsLoading"
              :selected-cid="selectedConversation?.cid"
              @select="handleSelectConversation"
            />
            <button
              v-if="conversationsHasMore"
              class="conversation-load-more"
              :disabled="conversationsLoadingMore"
              @click="loadConversations(true)"
            >
              {{ conversationsLoadingMore ? '加载中…' : '加载更多会话' }}
            </button>
          </div>
          
          <!-- 右侧聊天窗口 -->
          <div class="chat-main">
            <ChatWindow
              v-if="selectedConversation"
              :conversation="selectedConversation"
              :messages="chatMessages"
              :loading="chatMessagesLoading"
              :has-more="messagesHasMore"
              :loading-more="messagesLoadingMore"
              :sending="sendInFlight"
              :history-available="historyAvailable"
              :history-message="historyMessage"
              @load-more="loadChatMessages(selectedConversation.cid, true)"
              @send="handleSendText"
              @send-image="handleSendImage"
            />
            <div v-else class="chat-placeholder">
              <div class="placeholder-content">
                <div class="placeholder-icon">💬</div>
                <p>请选择一个会话开始聊天</p>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- 商品模式 -->
      <div v-else class="messages__goods-view">
        <div class="messages__content">
          <!-- Goods Sidebar -->
          <div class="messages__sidebar" :class="{ 'messages__sidebar--collapsed': sidebarCollapsed }">
            <template v-if="!sidebarCollapsed">
              <GoodsSidebar
                :goods-list="goodsList"
                :goods-total="goodsTotal"
                :goods-loading="goodsLoading"
                :goods-has-more="goodsHasMore"
                :goods-id-filter="goodsIdFilter"
                @select="selectGoods"
                @clear-filter="clearFilter"
                @load-more="loadMoreGoods"
              />
            </template>
            <template v-else>
              <div class="messages__sidebar-icons">
                <div
                  v-for="goods in goodsList"
                  :key="goods.item.id"
                  class="messages__sidebar-icon-item"
                  :class="{ 'messages__sidebar-icon-item--active': goodsIdFilter === goods.item.xyGoodId }"
                  :title="goods.item.title"
                  @click="selectGoods(goods.item.xyGoodId, goods)"
                >
                  <img
                    v-if="goods.item.coverPic"
                    :src="goods.item.coverPic"
                    class="messages__sidebar-icon-img"
                    @error="handleImgError"
                  />
                  <div v-else class="messages__sidebar-icon-placeholder">
                    <IconImage />
                  </div>
                </div>
                <div
                  v-if="goodsList.length === 0 && !goodsLoading"
                  class="messages__sidebar-icons-empty"
                  title="暂无商品，点击展开查看"
                >
                  <IconImage />
                </div>
                <button
                  v-if="goodsHasMore"
                  class="messages__sidebar-icons-more"
                  title="加载更多商品"
                  :disabled="goodsLoading"
                  @click="loadMoreGoods"
                >
                  {{ goodsLoading ? '…' : '+' }}
                </button>
              </div>
            </template>
            <button
              class="messages__sidebar-toggle"
              :title="sidebarCollapsed ? '展开商品列表' : '折叠商品列表'"
              @click="toggleSidebarCollapsed"
            >
              <svg v-if="sidebarCollapsed" xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><path d="M9 18l6-6-6-6"/></svg>
              <svg v-else xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><path d="M15 18l-6-6 6-6"/></svg>
            </button>
          </div>

          <!-- Message Main -->
          <div class="messages__main">
            <div v-if="conversationIdFilter" class="messages__active-filter">
              <span>当前会话：{{ displayBuyerName(selectedConversation?.buyerUserName) }}</span>
              <span v-if="goodsIdFilter">商品：{{ goodsIdFilter }}</span>
              <button @click="clearConversationFilter">查看全部会话</button>
            </div>
            <div class="messages__table-wrap">
              <MessageList
                :message-list="messageList"
                :loading="loading"
                :xianyu-account-id="selectedAccountId || undefined"
                :goods-list="goodsList"
                :current-account-unb="getCurrentAccountUnb"
              />
            </div>

            <!-- Pagination -->
            <div v-if="totalPages > 1" class="messages__pagination">
              <button
                class="messages__page-btn"
                :class="{ 'messages__page-btn--disabled': currentPage <= 1 }"
                @click="handlePageChange(currentPage - 1)"
              >
                <IconChevronLeft />
              </button>
              <template v-for="page in getPageButtons()" :key="page">
                <button
                  class="messages__page-btn"
                  :class="{ 'messages__page-btn--active': page === currentPage }"
                  @click="handlePageChange(page)"
                >
                  {{ page }}
                </button>
              </template>
              <button
                class="messages__page-btn"
                :class="{ 'messages__page-btn--disabled': currentPage >= totalPages }"
                @click="handlePageChange(currentPage + 1)"
              >
                <IconChevronRight />
              </button>
              <span class="messages__page-info">{{ currentPage }} / {{ totalPages }}</span>
            </div>
          </div>
        </div>
      </div>
    </template>

    <!-- ========== Mobile Layout ========== -->
    <template v-else>
      <!-- Mobile: 会话模式 -->
      <div v-if="viewMode === 'conversation'" class="mobile-conversation">
        <div class="mobile-conversation-list">
          <ConversationList
            :conversations="conversations"
            :loading="conversationsLoading"
            :selected-cid="selectedConversation?.cid"
            @select="handleSelectConversation"
          />
          <button
            v-if="conversationsHasMore"
            class="conversation-load-more"
            :disabled="conversationsLoadingMore"
            @click="loadConversations(true)"
          >
            {{ conversationsLoadingMore ? '加载中…' : '加载更多会话' }}
          </button>
        </div>
        
        <!-- 移动端聊天窗口（全屏覆盖） -->
        <div v-if="selectedConversation" class="mobile-chat-overlay">
          <div class="mobile-chat-header">
            <button class="mobile-chat-back" @click="selectedConversation = null">
              <IconChevronLeft />
              <span>返回</span>
            </button>
            <span class="mobile-chat-title">{{ displayBuyerName(selectedConversation.buyerUserName) }}</span>
            <button class="mobile-chat-refresh" @click="loadChatMessages(selectedConversation.cid)">
              <IconRefresh />
            </button>
          </div>
          <div class="mobile-chat-body">
            <ChatWindow
              :conversation="selectedConversation"
              :messages="chatMessages"
              :loading="chatMessagesLoading"
              :has-more="messagesHasMore"
              :loading-more="messagesLoadingMore"
              :sending="sendInFlight"
              :history-available="historyAvailable"
              :history-message="historyMessage"
              @load-more="loadChatMessages(selectedConversation.cid, true)"
              @send="handleSendText"
              @send-image="handleSendImage"
            />
          </div>
        </div>
      </div>

      <!-- Mobile: 商品模式 -->
      <div v-else>
        <!-- Mobile: Goods View -->
        <div v-show="mobileView === 'goods'" class="mobile-goods">
          <div class="mobile-goods__title-bar">
            <span>选择商品查看消息</span>
            <span class="mobile-goods__count">{{ goodsTotal }} 件</span>
          </div>

          <div
            ref="mobileGoodsRef"
            class="mobile-goods__list"
            @scroll="handleMobileGoodsScroll"
          >
            <div
              v-for="goods in goodsList"
              :key="goods.item.id"
              class="mobile-goods__item"
              :class="{ 'mobile-goods__item--active': goodsIdFilter === goods.item.xyGoodId }"
              @click="selectGoods(goods.item.xyGoodId, goods)"
            >
              <div class="mobile-goods__thumb">
                <img
                  v-if="goods.item.coverPic"
                  :src="goods.item.coverPic"
                  :alt="goods.item.title"
                  @error="handleImgError"
                />
                <div v-else class="mobile-goods__placeholder">
                  <IconImage />
                </div>
              </div>
              <div class="mobile-goods__info">
                <div class="mobile-goods__name">{{ goods.item.title }}</div>
                <div class="mobile-goods__id">{{ goods.item.xyGoodId }}</div>
              </div>
            </div>

            <div v-if="goodsLoading" class="mobile-goods__loading">
              <div class="mobile-goods__spinner"></div>
              <span>加载中...</span>
            </div>

            <button
              v-if="goodsList.length > 0 && goodsHasMore"
              class="mobile-goods__load-more"
              :disabled="goodsLoading"
              @click="loadMoreGoods"
            >
              {{ goodsLoading ? '加载中…' : '加载更多' }}
            </button>

            <div
              v-if="!goodsLoading && goodsList.length > 0 && goodsList.length >= goodsTotal"
              class="mobile-goods__end"
            >
              已加载全部
            </div>
          </div>
        </div>

        <!-- Mobile: Messages View -->
        <div v-show="mobileView === 'messages'" class="mobile-messages">
          <div class="mobile-messages__header">
            <button class="mobile-messages__back" @click="goBackToGoods">
              <IconChevronLeft />
              <span>返回</span>
            </button>
            <div v-if="selectedGoodsForMobile" class="mobile-messages__goods">
              <img
                v-if="selectedGoodsForMobile.item.coverPic"
                :src="selectedGoodsForMobile.item.coverPic"
                class="mobile-messages__goods-img"
              />
              <span class="mobile-messages__goods-name">{{ selectedGoodsForMobile.item.title }}</span>
            </div>
            <button class="mobile-messages__refresh" @click="loadMessages()">
              <IconRefresh />
            </button>
            <button
              v-if="goodsIdFilter"
              class="mobile-messages__clear"
              @click="clearFilter"
            >
              清除筛选
            </button>
          </div>

          <div class="mobile-messages__body">
             <MessageList
              :message-list="messageList"
              :loading="loading"
              :xianyu-account-id="selectedAccountId || undefined"
              :goods-list="goodsList"
              :current-account-unb="getCurrentAccountUnb"
            />
          </div>

          <!-- Mobile Pagination -->
          <div v-if="totalPages > 1" class="messages__pagination" style="flex-shrink: 0;">
            <button
              class="messages__page-btn"
              :class="{ 'messages__page-btn--disabled': currentPage <= 1 }"
              @click="handlePageChange(currentPage - 1)"
            >
              <IconChevronLeft />
            </button>
            <template v-for="page in getPageButtons()" :key="page">
              <button
                class="messages__page-btn"
                :class="{ 'messages__page-btn--active': page === currentPage }"
                @click="handlePageChange(page)"
              >
                {{ page }}
              </button>
            </template>
            <button
              class="messages__page-btn"
              :class="{ 'messages__page-btn--disabled': currentPage >= totalPages }"
              @click="handlePageChange(currentPage + 1)"
            >
              <IconChevronRight />
            </button>
            <span class="messages__page-info">{{ currentPage }} / {{ totalPages }}</span>
          </div>
        </div>
      </div>
    </template>

  </div>
</template>

<style scoped>
/* ============================================================
   工具栏样式
   ============================================================ */
.messages {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.messages__toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  background: white;
  border-bottom: 1px solid rgba(0, 0, 0, 0.06);
  flex-shrink: 0;
}

.messages__toolbar-left {
  display: flex;
  align-items: center;
  gap: 16px;
}

.messages__toolbar-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.messages__title-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.messages__title-icon {
  width: 24px;
  height: 24px;
  color: var(--apple-text, #1c1c1e);
}

.messages__title-icon svg {
  width: 100%;
  height: 100%;
}

.messages__title {
  font-size: 18px;
  font-weight: 600;
  color: var(--apple-text, #1c1c1e);
  margin: 0;
}

/* 视图切换按钮 */
.messages__view-switcher {
  display: flex;
  gap: 4px;
  background: rgba(0, 0, 0, 0.05);
  border-radius: 8px;
  padding: 4px;
}

.messages__view-btn {
  padding: 6px 12px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: rgba(28, 28, 30, 0.55);
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
  white-space: nowrap;
}

.messages__view-btn--active {
  background: white;
  color: #1c1c1e;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1);
}

.messages__view-btn:hover:not(.messages__view-btn--active) {
  color: #1c1c1e;
}

/* 账号选择 */
.messages__select-wrap {
  position: relative;
  display: inline-flex;
  align-items: center;
  min-width: 120px;
}

.messages__select {
  appearance: none;
  -webkit-appearance: none;
  height: 32px;
  padding: 0 24px 0 8px;
  font-size: 12px;
  font-weight: 500;
  color: #1a1a1a;
  background: #fff;
  border: 1px solid #d4d4d4;
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.2s;
  outline: none;
  width: 100%;
}

.messages__select:hover {
  border-color: #999;
}

.messages__select:focus {
  border-color: #1a1a1a;
  box-shadow: 0 0 0 2px rgba(26, 26, 26, 0.1);
}

.messages__select-icon {
  position: absolute;
  right: 6px;
  pointer-events: none;
  color: #666;
  display: flex;
  width: 12px;
  height: 12px;
}

/* 刷新按钮 */
.messages__refresh-btn {
  width: 32px;
  height: 32px;
  border: 1px solid #d4d4d4;
  background: #fff;
  border-radius: 6px;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.2s;
  flex-shrink: 0;
}

.messages__refresh-btn:hover:not(:disabled) {
  border-color: #999;
}

.messages__refresh-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.messages__refresh-btn svg {
  width: 16px;
  height: 16px;
  color: #1a1a1a;
}

.messages__refresh-btn--loading svg {
  animation: spin 0.8s linear infinite;
}

@keyframes spin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}

/* 过滤按钮 */
.messages__toggle {
  width: 44px;
  height: 26px;
  background: none;
  border: none;
  cursor: pointer;
  padding: 0;
}

.messages__toggle-track {
  width: 44px;
  height: 26px;
  border-radius: 13px;
  background: rgba(0, 0, 0, 0.12);
  position: relative;
  display: block;
  transition: background 0.2s ease;
}

.messages__toggle--on .messages__toggle-track {
  background: #34c759;
}

.messages__toggle-thumb {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: #fff;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.2);
  position: absolute;
  top: 2px;
  left: 2px;
  transition: transform 0.2s ease;
  display: block;
}

.messages__toggle--on .messages__toggle-thumb {
  transform: translateX(18px);
}

/* ============================================================
   会话模式样式
   ============================================================ */
.messages__conversation-view {
  flex: 1;
  min-height: 0;
  display: flex;
  overflow: hidden;
}

.chat-container {
  display: flex;
  flex: 1;
  min-width: 0;
  min-height: 0;
  height: 100%;
  background: #f5f5f5;
  overflow: hidden;
}

.chat-sidebar {
  width: 320px;
  background: #fff;
  border-right: 1px solid #e0e0e0;
  display: flex;
  flex-direction: column;
  overflow-y: auto;
}

.conversation-load-more {
  width: calc(100% - 24px);
  margin: 8px 12px 12px;
  padding: 7px 12px;
  border: 1px solid #d9d9d9;
  border-radius: 16px;
  background: #fff;
  color: #666;
  cursor: pointer;
}

.conversation-load-more:disabled {
  cursor: wait;
  opacity: 0.65;
}

.messages__active-filter {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 16px;
  color: #4b5563;
  background: #f0f7ff;
  border-bottom: 1px solid #dbeafe;
  font-size: 12px;
}

.messages__active-filter button {
  margin-left: auto;
  border: 0;
  color: #007aff;
  background: transparent;
  cursor: pointer;
}

.chat-main {
  flex: 1;
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.chat-placeholder {
  flex: 1;
  display: flex;
  justify-content: center;
  align-items: center;
  background: #fff;
}

.placeholder-content {
  text-align: center;
  color: #999;
}

.placeholder-icon {
  font-size: 64px;
  margin-bottom: 16px;
}

.placeholder-content p {
  font-size: 16px;
  margin: 0;
}

/* ============================================================
   商品模式样式
   ============================================================ */
.messages__goods-view {
  flex: 1;
  display: flex;
  overflow: hidden;
}

.messages__content {
  display: flex;
  flex: 1;
  overflow: hidden;
}

.messages__sidebar {
  width: 280px;
  background: #fff;
  border-right: 1px solid rgba(0, 0, 0, 0.06);
  display: flex;
  flex-direction: column;
  position: relative;
  transition: width 0.3s ease;
}

.messages__sidebar--collapsed {
  width: 60px;
}

.messages__sidebar-icons {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 8px;
  overflow-y: auto;
}

.messages__sidebar-icons-empty {
  width: 44px;
  height: 44px;
  border-radius: 8px;
  background: rgba(0, 0, 0, 0.04);
  color: rgba(0, 0, 0, 0.25);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: all 0.2s;
  flex-shrink: 0;
}

.messages__sidebar-icons-empty:hover {
  background: rgba(0, 0, 0, 0.07);
  color: rgba(0, 0, 0, 0.5);
}

.messages__sidebar-icons-empty svg {
  width: 20px;
  height: 20px;
}

.messages__sidebar-icons-more {
  width: 32px;
  min-height: 32px;
  margin: 4px auto;
  border: 1px solid rgba(0, 122, 255, 0.25);
  border-radius: 8px;
  color: #007aff;
  background: rgba(0, 122, 255, 0.04);
  cursor: pointer;
}

.messages__sidebar-icons-more:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.messages__sidebar-icon-item {
  width: 44px;
  height: 44px;
  border-radius: 8px;
  overflow: hidden;
  cursor: pointer;
  transition: all 0.2s;
}

.messages__sidebar-icon-item:hover {
  opacity: 0.8;
}

.messages__sidebar-icon-item--active {
  box-shadow: 0 0 0 2px #007aff;
}

.messages__sidebar-icon-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.messages__sidebar-icon-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(0, 0, 0, 0.05);
}

.messages__sidebar-icon-placeholder svg {
  width: 20px;
  height: 20px;
  color: rgba(0, 0, 0, 0.3);
}

.messages__sidebar-toggle {
  position: absolute;
  right: -12px;
  top: 50%;
  transform: translateY(-50%);
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: white;
  border: 1px solid rgba(0, 0, 0, 0.1);
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 10;
}

.messages__sidebar-toggle svg {
  width: 14px;
  height: 14px;
  color: #666;
}

.messages__main {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.messages__table-wrap {
  flex: 1;
  overflow-y: auto;
}

.messages__pagination {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 12px;
  border-top: 1px solid rgba(0, 0, 0, 0.06);
  background: white;
}

.messages__page-btn {
  width: 32px;
  height: 32px;
  border: 1px solid #d4d4d4;
  background: #fff;
  border-radius: 6px;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.2s;
}

.messages__page-btn:hover:not(:disabled) {
  border-color: #999;
}

.messages__page-btn--active {
  background: #007aff;
  border-color: #007aff;
  color: #fff;
}

.messages__page-btn--disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.messages__page-btn svg {
  width: 14px;
  height: 14px;
}

.messages__page-info {
  font-size: 12px;
  color: #666;
  margin: 0 8px;
}

/* ============================================================
   Mobile Conversation View
   ============================================================ */
.mobile-conversation {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.mobile-conversation-list {
  flex: 1;
  overflow-y: auto;
}

.mobile-chat-overlay {
  position: fixed;
  inset: 0;
  background: white;
  z-index: 100;
  display: flex;
  flex-direction: column;
}

.mobile-chat-header {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border-bottom: 1px solid rgba(0, 0, 0, 0.06);
  background: rgba(248, 248, 248, 0.95);
  backdrop-filter: blur(20px);
  -webkit-backdrop-filter: blur(20px);
}

.mobile-chat-back {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  height: 34px;
  padding: 0 6px;
  font-size: 15px;
  font-weight: 500;
  color: #007aff;
  background: none;
  border: none;
  cursor: pointer;
}

.mobile-chat-back svg {
  width: 18px;
  height: 18px;
}

.mobile-chat-title {
  flex: 1;
  font-size: 16px;
  font-weight: 600;
  color: #1d1d1f;
  text-align: center;
}

.mobile-chat-refresh {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  border: none;
  background: rgba(0, 0, 0, 0.06);
  color: #1d1d1f;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.mobile-chat-refresh svg {
  width: 16px;
  height: 16px;
}

.mobile-chat-body {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

/* ============================================================
   Mobile Goods View
   ============================================================ */
.mobile-goods {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.mobile-goods__title-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 16px;
  font-size: 12px;
  font-weight: 500;
  color: var(--d-text-tertiary, #86868b);
  background: rgba(0, 0, 0, 0.02);
  border-bottom: 1px solid rgba(0, 0, 0, 0.05);
  flex-shrink: 0;
}

.mobile-goods__count {
  font-size: 12px;
  color: var(--d-text-tertiary, #86868b);
  background: rgba(0, 0, 0, 0.05);
  padding: 2px 8px;
  border-radius: 10px;
}

.mobile-goods__list {
  flex: 1;
  overflow-y: auto;
  -webkit-overflow-scrolling: touch;
  scrollbar-width: none;
}

.mobile-goods__list::-webkit-scrollbar {
  display: none;
}

.mobile-goods__item {
  display: flex;
  gap: 12px;
  padding: 12px 16px;
  cursor: pointer;
  transition: background 0.15s ease;
  border-bottom: 1px solid rgba(0, 0, 0, 0.05);
}

.mobile-goods__item:nth-child(even) {
  background: rgba(0, 0, 0, 0.018);
}

.mobile-goods__item:active {
  background: rgba(0, 122, 255, 0.06);
}

.mobile-goods__item--active {
  background: rgba(0, 122, 255, 0.07) !important;
  border-bottom-color: rgba(0, 122, 255, 0.12);
  box-shadow: inset 3px 0 0 #007aff;
}

.mobile-goods__thumb {
  width: 46px;
  height: 46px;
  border-radius: 8px;
  overflow: hidden;
  flex-shrink: 0;
  background: rgba(0, 0, 0, 0.04);
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.08);
}

.mobile-goods__thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.mobile-goods__placeholder svg {
  width: 18px;
  height: 18px;
  color: rgba(0, 0, 0, 0.2);
}

.mobile-goods__info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.mobile-goods__name {
  font-size: 13px;
  font-weight: 500;
  color: #1d1d1f;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  margin-bottom: 3px;
}

.mobile-goods__id {
  font-size: 11px;
  color: #86868b;
  font-family: 'SF Mono', 'Menlo', monospace;
}

.mobile-goods__loading {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 16px;
  font-size: 12px;
  color: #86868b;
}

.mobile-goods__spinner {
  width: 16px;
  height: 16px;
  border: 2px solid rgba(0, 0, 0, 0.06);
  border-top-color: #007aff;
  border-radius: 50%;
  animation: spin 0.6s linear infinite;
}

.mobile-goods__end {
  text-align: center;
  padding: 12px;
  font-size: 12px;
  color: #86868b;
  opacity: 0.6;
}

.mobile-goods__load-more {
  display: block;
  width: calc(100% - 32px);
  margin: 12px 16px;
  padding: 10px;
  border: 1px solid rgba(0, 122, 255, 0.25);
  border-radius: 8px;
  color: #007aff;
  background: rgba(0, 122, 255, 0.04);
}

.mobile-goods__load-more:disabled {
  opacity: 0.55;
}

.mobile-messages__clear {
  border: 0;
  color: #007aff;
  background: transparent;
  white-space: nowrap;
}

/* ============================================================
   Mobile Messages View
   ============================================================ */
.mobile-messages {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.mobile-messages__header {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border-bottom: 1px solid rgba(0, 0, 0, 0.06);
  flex-shrink: 0;
  background: rgba(248, 248, 248, 0.95);
  backdrop-filter: blur(20px);
  -webkit-backdrop-filter: blur(20px);
}

.mobile-messages__back {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  height: 34px;
  padding: 0 6px;
  font-size: 15px;
  font-weight: 500;
  color: #007aff;
  background: none;
  border: none;
  cursor: pointer;
  flex-shrink: 0;
}

.mobile-messages__back svg {
  width: 18px;
  height: 18px;
}

.mobile-messages__goods {
  flex: 1;
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.mobile-messages__goods-img {
  width: 30px;
  height: 30px;
  border-radius: 6px;
  object-fit: cover;
  flex-shrink: 0;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1);
}

.mobile-messages__goods-name {
  font-size: 14px;
  font-weight: 600;
  color: #1d1d1f;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.mobile-messages__body {
  flex: 1;
  overflow-y: auto;
  min-height: 0;
  scrollbar-width: none;
}

.mobile-messages__body::-webkit-scrollbar {
  display: none;
}

.mobile-messages__refresh {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  border: none;
  background: rgba(0, 0, 0, 0.06);
  color: #1d1d1f;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  flex-shrink: 0;
}

.mobile-messages__refresh svg {
  width: 16px;
  height: 16px;
}

/* ============================================================
   响应式适配
   ============================================================ */
@media (max-width: 768px) {
  .messages__toolbar {
    flex-direction: column;
    gap: 12px;
    padding: 12px 16px;
  }
  
  .messages__toolbar-left {
    width: 100%;
    justify-content: space-between;
  }
  
  .messages__toolbar-right {
    width: 100%;
    justify-content: space-between;
  }
  
  .messages__select-wrap {
    flex: 1;
  }
}
</style>
