import { request } from '@/utils/request';
import type { ApiResponse } from '@/types';

// ============ 基础消息接口 ============

// 消息信息
export interface ChatMessage {
  id: number;
  xianyuAccountId: number;
  lwp: string;
  pnmId: string;
  sid: string;
  sId: string;
  contentType: number;
  msgContent: string;
  senderUserName: string | null;
  senderUserId: string;
  senderAppV: string;
  senderOsType: string;
  reminderUrl: string;
  xyGoodsId: string;
  completeMsg: string;
  messageTime: string | number;
  createTime: string;
  isNew?: boolean;
  isSelf?: boolean;
  accountId?: number;
  imageWidth?: number;
  imageHeight?: number;
}

// 消息列表响应
export interface MessageListResponse {
  list: ChatMessage[];
  totalCount: number;
  totalPage: number;
  pageNum: number;
  pageSize: number;
}

// 获取消息列表
export function getMessageList(data: {
  xianyuAccountId: number;
  xyGoodsId?: string;
  conversationId?: string;
  pageNum?: number;
  pageSize?: number;
  filterCurrentAccount?: boolean;
}) {
  return request<MessageListResponse>({
    url: '/message/list',
    method: 'POST',
    data
  });
}

// 根据会话ID获取上下文消息
export function getContextMessages(data: {
  accountId: number;
  sid: string;
  limit?: number;
  offset?: number;
}) {
  return request<ChatMessage[]>({
    url: '/message/context',
    method: 'POST',
    data: { accountId: data.accountId, sid: data.sid, limit: data.limit || 20, offset: data.offset || 0 }
  });
}

// 发送消息
export function sendMessage(data: {
  xianyuAccountId: number;
  cid: string;
  toId: string;
  text: string;
  xyGoodsId?: string;
}) {
  return request<string>({
    url: '/websocket/sendMessage',
    method: 'POST',
    data
  });
}

// ============ 会话接口 ============

// 会话信息
export interface Conversation {
  cid: string;
  pnmId: string;
  sId: string;
  accountId: number;
  accountNote: string;
  buyerUserId: string;
  buyerUserName: string | null;
  buyerAvatar: string;
  xyGoodsId: string;
  goodsTitle: string;
  lastMessage: string;
  lastContentType: number;
  lastMessageTime: number;
  unreadCount: number;
  totalCount: number;
  lastMessageId?: string;
  sessionType?: number;
  pinned?: boolean;
  visible?: boolean;
}

// 买家订单信息
export interface BuyerOrder {
  orderId: string;
  xyGoodsId: string;
  goodsTitle: string;
  orderAmount: number;
  orderAmountText: string;
  orderStatus: number;
  orderStatusText: string;
  orderCreateTime: string;
  orderPayTime: string;
  orderDeliveryTime: string;
  orderCompleteTime: string;
}

// 会话列表响应
export interface ConversationListResponse {
  list: Conversation[];
  totalCount: number;
  totalPage: number;
  pageNum: number;
  pageSize: number;
  nextCursor?: number;
  hasMore?: boolean;
  profileWarning?: string;
}

// 会话消息列表响应
export interface ChatMessageListResponse {
  list: ChatMessage[];
  totalCount: number;
  totalPage: number;
  pageNum: number;
  pageSize: number;
  conversation: Conversation;
  nextCursor?: number;
  hasMore?: boolean;
  historyAvailable?: boolean;
  historyMessage?: string;
}

// 买家订单列表响应
export interface BuyerOrderListResponse {
  list: BuyerOrder[];
  totalCount: number;
  totalPage: number;
  pageNum: number;
  pageSize: number;
}

// 轮询新消息响应
export interface PollMessagesResponse {
  messages: ChatMessage[];
  latestMessageTime: number;
  latestEventId?: number;
  hasNewMessages: boolean;
}

// 获取会话列表
export function getConversations(data: {
  accountId?: number;
  pageNum?: number;
  pageSize?: number;
  cursor?: number;
}) {
  return request<ConversationListResponse>({
    url: '/message/conversations',
    method: 'POST',
    data
  });
}

// 获取会话的消息列表
export function getChatMessages(data: {
  cid: string;
  pnmId?: string;
  accountId?: number;
  pageNum?: number;
  pageSize?: number;
  cursor?: number;
}) {
  return request<ChatMessageListResponse>({
    url: '/message/chat-messages',
    method: 'POST',
    data
  });
}

export function markConversationRead(data: {
  accountId: number;
  cid: string;
  lastMessageId: string;
}) {
  return request<boolean>({
    url: '/message/mark-read',
    method: 'POST',
    data
  });
}

// 发送文本消息
export function sendTextMessage(data: {
  accountId: number;
  cid: string;
  toId: string;
  text: string;
  pnmId?: string;
}) {
  return request<boolean>({
    url: '/message/sendText',
    method: 'POST',
    data
  });
}

// 发送图片消息
export function sendImageMessage(data: {
  accountId: number;
  cid: string;
  toId: string;
  imageUrl: string;
  width: number;
  height: number;
  pnmId?: string;
}) {
  return request<boolean>({
    url: '/message/sendImage',
    method: 'POST',
    data
  });
}

// 撤回消息
export function recallMessage(data: {
  accountId: number;
  messageId: string;
}) {
  return request<boolean>({
    url: '/message/recall',
    method: 'POST',
    data
  });
}

// 拉黑用户
export function blockUser(data: {
  accountId: number;
  userId: string;
}) {
  return request<boolean>({
    url: '/message/blockUser',
    method: 'POST',
    data
  });
}

// 轮询新消息
export function pollNewMessages(data: {
  accountId: number;
  lastMessageTime: number;
  lastEventId?: number;
}) {
  return request<PollMessagesResponse>({
    url: '/message/poll',
    method: 'POST',
    data
  });
}

// 获取买家订单列表
export function getBuyerOrders(data: {
  accountId: number;
  buyerUserId: string;
  pageNum?: number;
  pageSize?: number;
}) {
  return request<BuyerOrderListResponse>({
    url: '/message/buyerOrders',
    method: 'POST',
    data
  });
}
