import { request } from '@/utils/request';
import type { ApiResponse } from '@/types';

// ============ 通知渠道 ============

export interface NotificationChannel {
  id: number;
  type: string;
  name: string;
  config: string;
  enabled: number;
  createdAt: string;
  updatedAt: string;
}

export interface NotificationChannelListResponse {
  list: NotificationChannel[];
  totalCount: number;
}

export function getNotificationChannels() {
  return request<NotificationChannelListResponse>({
    url: '/notification/channels',
    method: 'GET'
  });
}

export function createNotificationChannel(data: {
  type: string;
  name: string;
  config: string;
  enabled?: number;
}) {
  return request<NotificationChannel>({
    url: '/notification/channels/create',
    method: 'POST',
    data
  });
}

export function updateNotificationChannel(data: {
  id: number;
  type: string;
  name: string;
  config: string;
  enabled?: number;
}) {
  return request<NotificationChannel>({
    url: '/notification/channels/update',
    method: 'POST',
    data
  });
}

export function deleteNotificationChannel(id: number) {
  return request<boolean>({
    url: `/notification/channels/delete/${id}`,
    method: 'DELETE'
  });
}

export function testNotificationChannel(id: number) {
  return request<boolean>({
    url: `/notification/channels/test/${id}`,
    method: 'POST'
  });
}

// ============ 通知日志 ============

export interface NotificationLog {
  id: number;
  channelId: number;
  eventType: string;
  title: string;
  content: string;
  status: number;
  statusText: string;
  error: string;
  contextKey: string;
  sentAt: string;
  createdAt: string;
}

export interface NotificationLogListResponse {
  list: NotificationLog[];
  totalCount: number;
  totalPage: number;
  pageNum: number;
  pageSize: number;
}

export function getNotificationLogs(data: {
  eventType?: string;
  status?: number;
  contextKey?: string;
  pageNum?: number;
  pageSize?: number;
}) {
  return request<NotificationLogListResponse>({
    url: '/notification/logs',
    method: 'POST',
    data
  });
}

export function deleteNotificationLogs(ids: number[]) {
  return request<number>({
    url: '/notification/logs/delete',
    method: 'POST',
    data: ids
  });
}

// ============ SMTP 配置（多记录） ============

export interface SmtpConfig {
  id?: number;
  name: string;
  description?: string;
  host: string;
  port: number;
  username: string;
  password: string;
  fromAddr: string;
  sslEnabled: number;
}

export function getSmtpConfigs() {
  return request<SmtpConfig[]>({
    url: '/notification/smtp-configs',
    method: 'GET'
  });
}

export function getSmtpConfig(id: number) {
  return request<SmtpConfig>({
    url: `/notification/smtp-config/${id}`,
    method: 'GET'
  });
}

export function saveSmtpConfig(data: SmtpConfig) {
  return request<void>({
    url: '/notification/smtp-config',
    method: 'POST',
    data
  });
}

export function deleteSmtpConfig(id: number) {
  return request<void>({
    url: `/notification/smtp-config/${id}`,
    method: 'DELETE'
  });
}

export function testSmtpConfig(id: number) {
  return request<string>({
    url: `/notification/smtp-config/${id}/test`,
    method: 'POST'
  });
}

// ============ 事件通知配置 ============

export interface EventConfig {
  id?: number;
  eventType: string;
  enabled: number;
  channelIds: string;
  eventTypeName: string;
  createdAt?: string;
  updatedAt?: string;
}

export function getEventConfigs() {
  return request<EventConfig[]>({
    url: '/notification/event-configs',
    method: 'GET'
  });
}

export function saveEventConfig(data: {
  id?: number;
  eventType: string;
  enabled: number;
  channelIds: string;
}) {
  return request<void>({
    url: '/notification/event-config',
    method: 'POST',
    data
  });
}
