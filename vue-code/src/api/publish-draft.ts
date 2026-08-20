import { request } from '@/utils/request';

export interface ImageItem {
  type: 'url' | 'local';
  value: string;
}

export interface PublishSpecGroup {
  name: string;
  values: string[];
  imageEnabled: boolean;
  valueImages: Array<string | null>;
}

export interface PublishDraft {
  id?: number;
  xianyuAccountId: number;
  title: string;
  description: string;
  price: number | null;
  originalPrice: number | null;
  images: ImageItem[];
  coverImageIndex: number;
  categoryId: string;
  categoryName: string;
  brand: string;
  shippingType: number;
  addressKeyword: string;
  addressName: string;
  addressSnapshot?: XianyuPoiAddress | null;
  remark: string;
  specGroups: PublishSpecGroup[];
  status?: number;
  /** 最近一次发布失败原因 */
  errorMessage?: string;
  createdTime?: string;
  updatedTime?: string;
}

export interface PublishResult {
  success: boolean;
  message: string;
  errorCode?: string;
  itemUrl?: string;
  itemId?: string;
}

export interface DraftListResponse {
  list: PublishDraft[];
  total: number;
  pageNum: number;
  pageSize: number;
}

export function saveDraft(data: PublishDraft) {
  return request<number>({
    url: '/publish-draft/save',
    method: 'POST',
    data
  });
}

export function getDraftList(accountId: number, status?: number, pageNum?: number, pageSize?: number) {
  return request<DraftListResponse>({
    url: '/publish-draft/list',
    method: 'GET',
    params: { accountId, status, pageNum, pageSize }
  });
}

export function getDraft(id: number) {
  return request<PublishDraft>({
    url: `/publish-draft/${id}`,
    method: 'GET'
  });
}

export function deleteDraft(id: number) {
  return request<boolean>({
    url: `/publish-draft/${id}`,
    method: 'DELETE'
  });
}

export function publishFromDraft(id: number) {
  return request<PublishResult>({
    url: `/publish-draft/publish/${id}`,
    method: 'POST'
  });
}

export function publishFromDraftAsync(id: number) {
  return request<string>({
    url: `/publish-draft/publish-async/${id}`,
    method: 'POST'
  });
}

export function uploadImage(file: File) {
  const formData = new FormData();
  formData.append('file', file);
  return request<string>({
    url: '/publish/image/upload',
    method: 'POST',
    data: formData,
    headers: {
      'Content-Type': 'multipart/form-data'
    }
  });
}

// 从 URL 下载图片保存到本地（后端落盘后返回相对路径）
export function uploadImageFromUrl(imageUrl: string) {
  return request<string>({
    url: '/publish/image/uploadFromUrl',
    method: 'POST',
    params: { imageUrl }
  });
}

// 地址池条目
export interface PublishAddressItem {
  id?: number;
  name: string;
  searchKeyword: string;
  accountId?: number | null;
  weight?: number;
  sortOrder?: number;
  isEnabled?: boolean;
  useCount?: number;
  lastUsedAt?: string | null;
  remark?: string | null;
}

export interface AddressListResponse {
  records: PublishAddressItem[];
  total: number;
  current: number;
  size: number;
}

export interface XianyuPoiAddress {
  group: string;
  selected: boolean;
  address: string;
  aoi?: string;
  aoiId?: string;
  area?: string;
  city?: string;
  prov?: string;
  poi: string;
  poiId?: string;
  divisionId?: number;
  isAoi?: boolean;
  latitude?: string;
  longitude?: string;
}

export function getRemoteAddressList(accountId: number) {
  return request<XianyuPoiAddress[]>({
    url: '/publish/addresses/remote',
    method: 'GET',
    params: { accountId }
  });
}

// ============ 多账号批量同步发布 ============

export interface BatchSaveDraftOverride {
  title?: string;
  description?: string;
  price?: number | null;
  images?: string; // ImageItem[] JSON
  coverImageIndex?: number;
  categoryId?: string;
  categoryName?: string;
  shippingType?: number;
  addressKeyword?: string;
  addressName?: string;
  brand?: string;
  originalPrice?: number | null;
  specGroups?: string;
}

export interface BatchSaveDraftReq {
  sourceAccountId: number;
  goodsIds: string[];
  categoryId?: string;
  categoryName?: string;
  shippingType?: number;
  addressKeyword?: string;
  addressName?: string;
  brand?: string;
  overrides?: Record<string, BatchSaveDraftOverride>;
}

export interface BatchSaveDraftResp {
  draftIds: number[];
  skipped: string[];
  message: string;
}

export interface BatchPublishDraftReq {
  draftIds: number[];
  targetAccountIds: number[];
}

export interface BatchPublishDraftResp {
  batchId: string;
  total: number;
  message: string;
}

export interface BatchAccountStatus {
  accountId: number;
  status: string; // running / success / failed
  total: number;
  successCount: number;
  failedCount: number;
  errorMessage: string;
  publishedUrls: string[];
}

export interface BatchStatusResp {
  batchId: string;
  total: number;
  successCount: number;
  failedCount: number;
  pendingCount: number;
  status: string; // running / completed
  accountStatuses: Record<string, BatchAccountStatus>;
}

// 批量保存草稿：商品列表 -> 多草稿
export function batchSaveDrafts(data: BatchSaveDraftReq) {
  return request<BatchSaveDraftResp>({
    url: '/publish-draft/batch-save',
    method: 'POST',
    data
  });
}

// 草稿批量发布到多个目标账号（异步执行）
export function batchPublishDrafts(data: BatchPublishDraftReq) {
  return request<BatchPublishDraftResp>({
    url: '/publish-draft/batch-publish',
    method: 'POST',
    data
  });
}

// 查询批量发布进度
export function getBatchPublishProgress(batchId: string) {
  return request<BatchStatusResp>({
    url: `/publish-draft/batch-progress/${batchId}`,
    method: 'GET'
  });
}

// ============ AI 优化（统一上架商品能力） ============

export interface AiOptimizeReq {
  title: string
  description?: string
  price?: number | null
  originalPrice?: number | null
  categoryName?: string
  brand?: string
  conditionName?: string
  imageUrls?: string[]
}

export interface AiOptimizeResp {
  rewrittenTitle: string
  rewrittenDesc: string
  recommendedPrice: number
  minPrice: number
  maxPrice: number
  summary: string
  priceReason: string
  priceConfidence: 'low' | 'medium'
  missingPriceFactors: string[]
  fallback: boolean
  notice: string
  imageAnalyzed: boolean
}

// AI 优化：基于当前表单原信息生成优化标题/描述与推荐售价
export function aiOptimize(data: AiOptimizeReq) {
  return request<AiOptimizeResp>({
    url: '/publish-draft/ai-optimize',
    method: 'POST',
    data,
    timeout: 60_000
  });
}

// 查询地址池（复用现有 /api/publish/addresses）
export function getAddressList(keyword?: string, pageSize = 200) {
  return request<AddressListResponse>({
    url: '/publish/addresses',
    method: 'GET',
    params: { keyword, page: 1, pageSize }
  });
}
