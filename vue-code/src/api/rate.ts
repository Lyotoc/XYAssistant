import { request } from '@/utils/request';
import type { ApiResponse } from '@/types';

// 评价记录信息
export interface RateRecord {
  id: number;
  accountId: number;
  orderId: string;
  buyerUserId: string;
  content: string;
  status: number;
  statusText: string;
  error: string;
  sentAt: string;
  createdAt: string;
}

// 评价记录列表响应
export interface RateRecordListResponse {
  list: RateRecord[];
  totalCount: number;
  totalPage: number;
  pageNum: number;
  pageSize: number;
}

// 评价统计信息
export interface RateStats {
  pendingCount: number;
}

// 获取评价记录列表
export function getRateRecords(data: {
  accountId?: number;
  status?: number;
  pageNum?: number;
  pageSize?: number;
}) {
  return request<RateRecordListResponse>({
    url: '/rate/list',
    method: 'POST',
    data
  });
}

// 手动触发评价
export function manualRate(data: {
  accountId: number;
  orderId: string;
  buyerUserId?: string;
  content: string;
}) {
  return request<boolean>({
    url: '/rate/manual',
    method: 'POST',
    data
  });
}

// 获取评价统计信息
export function getRateStats() {
  return request<RateStats>({
    url: '/rate/stats',
    method: 'GET'
  });
}