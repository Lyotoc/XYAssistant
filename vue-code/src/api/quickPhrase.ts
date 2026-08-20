import { request } from '@/utils/request';
import type { ApiResponse } from '@/types';

// 快捷短语信息
export interface QuickPhrase {
  id: number;
  accountId: number;
  content: string;
  category: string;
  sortOrder: number;
  createdAt: string;
  updatedAt: string;
}

// 获取快捷短语列表
export function getQuickPhrases(accountId: number, category?: string) {
  return request<QuickPhrase[]>({
    url: '/quick-phrase/list',
    method: 'GET',
    params: { accountId, category }
  });
}

// 创建快捷短语
export function createQuickPhrase(data: {
  accountId: number;
  content: string;
  category?: string;
  sortOrder?: number;
}) {
  return request<QuickPhrase>({
    url: '/quick-phrase/create',
    method: 'POST',
    data
  });
}

// 更新快捷短语
export function updateQuickPhrase(data: {
  id: number;
  content: string;
  category?: string;
  sortOrder?: number;
}) {
  return request<QuickPhrase>({
    url: '/quick-phrase/update',
    method: 'POST',
    data
  });
}

// 删除快捷短语
export function deleteQuickPhrase(id: number) {
  return request<boolean>({
    url: `/quick-phrase/delete/${id}`,
    method: 'DELETE'
  });
}