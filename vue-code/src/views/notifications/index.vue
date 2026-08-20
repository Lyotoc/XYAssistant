<script setup lang="ts">
import { ref, onMounted, onUnmounted, computed } from 'vue'
import {
  getNotificationChannels, createNotificationChannel, updateNotificationChannel,
  deleteNotificationChannel, testNotificationChannel,
  getNotificationLogs, deleteNotificationLogs, getSmtpConfigs, saveSmtpConfig, testSmtpConfig, deleteSmtpConfig,
  getEventConfigs, saveEventConfig
} from '@/api/notification'
import type { NotificationChannel, NotificationLog, SmtpConfig, EventConfig } from '@/api/notification'
import { toast } from '@/utils/toast'
import WebsiteIcon from '@/components/icons/WebsiteIcon.vue'

// ======== 响应式 ========
const isMobile = ref(false)
const activeTab = ref<'smtp' | 'channels' | 'events' | 'logs'>('channels')
const loading = ref(false)

const checkScreenSize = () => { isMobile.value = window.innerWidth < 768 }
onMounted(() => { checkScreenSize(); window.addEventListener('resize', checkScreenSize); loadAll() })
onUnmounted(() => { window.removeEventListener('resize', checkScreenSize) })

const loadAll = async () => {
  await Promise.all([loadChannels(), loadLogs()])
}

// ======== SMTP 配置（多记录） ========
const smtpConfigs = ref<SmtpConfig[]>([])
const showSmtpModal = ref(false)
const editingSmtp = ref<SmtpConfig | null>(null)
const smtpForm = ref<SmtpConfig>({
  name: '', description: '', host: '', port: 465, username: '', password: '', fromAddr: '', sslEnabled: 1
})
const smtpFormError = ref('')
const smtpSaving = ref(false)
const smtpTesting = ref(false)
const smtpTestingId = ref<number | null>(null)

const smtpModalTitle = computed(() => editingSmtp.value ? '编辑 SMTP 配置' : '新增 SMTP 配置')

const loadSmtpConfigs = async () => {
  try {
    const res = await getSmtpConfigs()
    if (res.code === 200 && Array.isArray(res.data)) smtpConfigs.value = res.data
  } catch (e) { console.error(e) }
}

const openCreateSmtp = () => {
  editingSmtp.value = null
  smtpForm.value = { name: '', description: '', host: '', port: 465, username: '', password: '', fromAddr: '', sslEnabled: 1 }
  smtpFormError.value = ''
  showSmtpModal.value = true
}

const openEditSmtp = (cfg: SmtpConfig) => {
  editingSmtp.value = cfg
  smtpForm.value = { ...cfg }
  smtpFormError.value = ''
  showSmtpModal.value = true
}

const closeSmtpModal = () => { showSmtpModal.value = false; editingSmtp.value = null }

const handleSaveSmtp = async () => {
  if (!smtpForm.value.name.trim()) { smtpFormError.value = '请输入名称'; return }
  if (!smtpForm.value.host.trim()) { smtpFormError.value = '请输入 SMTP 服务器'; return }
  if (!smtpForm.value.username.trim()) { smtpFormError.value = '请输入用户名'; return }
  if (!smtpForm.value.password.trim()) { smtpFormError.value = '请输入密码'; return }
  if (!smtpForm.value.fromAddr.trim()) { smtpFormError.value = '请输入发件人邮箱'; return }
  smtpFormError.value = ''
  smtpSaving.value = true
  try {
    const data = editingSmtp.value ? { ...smtpForm.value, id: editingSmtp.value.id } : { ...smtpForm.value }
    const res = await saveSmtpConfig(data)
    if (res.code === 200) { closeSmtpModal(); loadSmtpConfigs() }
    else { smtpFormError.value = res.message || '保存失败' }
  } catch (e: any) { smtpFormError.value = e.message || '保存失败' }
  finally { smtpSaving.value = false }
}

const handleDeleteSmtp = async (cfg: SmtpConfig) => {
  if (!confirm(`确定要删除「${cfg.name}」吗？`)) return
  try {
    const res = await deleteSmtpConfig(cfg.id!)
    if (res.code === 200) loadSmtpConfigs()
    else alert(res.message || '删除失败')
  } catch (e: any) { alert('删除失败') }
}

const handleTestSmtp = async (id: number) => {
  smtpTestingId.value = id
  try {
    const res = await testSmtpConfig(id)
    if (res.code === 200) alert(res.data || '测试邮件已发送')
    else alert(res.message || '测试失败')
  } catch (e: any) { alert(e.message || '测试失败') }
  finally { smtpTestingId.value = null }
}

// ======== 通知渠道 ========
const channels = ref<NotificationChannel[]>([])
const smtpConfigsForSelect = ref<SmtpConfig[]>([])
const showChannelModal = ref(false)
const editingChannel = ref<NotificationChannel | null>(null)
const channelForm = ref({ type: 'email', name: '', config: '{"to":"","smtpConfigId":""}', enabled: 1 })
const channelFormError = ref('')
const channelModalTitle = computed(() => editingChannel.value ? '编辑通知渠道' : '添加通知渠道')

// 结构化表单字段
const channelEmailTo = ref('')
const channelEmailSmtpId = ref('')
const channelWebhookUrl = ref('')
const channelWebhookMethod = ref('POST')
const channelWebhookHeaders = ref<{key:string;value:string}[]>([{key:'Content-Type',value:'application/json'}])
const channelWebhookTemplate = ref('{"msgtype":"text","text":{"content":"[闲鱼助手] ${title}\\n${content}"}}')

// 预设模板
const presetTemplates: Record<string, {name:string;template:string}> = {
  generic: {
    name: '通用文本',
    template: '{"msgtype":"text","text":{"content":"[闲鱼助手] ${title}\\n${content}"}}'
  },
  wechat: {
    name: '企业微信',
    template: '{"msgtype":"markdown","markdown":{"content":"## 闲鱼助手通知\\n> **标题:** ${title}\\n> **内容:** ${content}\\n> **时间:** ${time}\\n---\\n*此消息由闲鱼助手自动发送*"}}'
  },
  feishu: {
    name: '飞书',
    template: '{"msg_type":"post","content":{"zh_cn":{"title":"闲鱼助手通知","content":[[{"tag":"text","text":"${title}\\n${content}\\n${time}"}]]}}}'
  },
  dingtalk: {
    name: '钉钉',
    template: '{"msgtype":"markdown","markdown":{"title":"闲鱼助手通知","text":"## 闲鱼助手通知\\n> ${title}\\n> ${content}\\n> ${time}"}}'
  }
}

const applyPreset = (key: string) => {
  const preset = presetTemplates[key]
  if (!preset) return
  if (key !== 'generic' && channelWebhookUrl.value === '') {
    if (key === 'wechat') channelWebhookUrl.value = 'https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key='
  }
  channelWebhookTemplate.value = preset.template
  if (key !== 'generic') {
    channelForm.value.name = preset.name + '机器人'
  }
}

const buildEmailConfig = () => {
  const cfg: Record<string, any> = { to: channelEmailTo.value }
  if (channelEmailSmtpId.value) cfg.smtpConfigId = Number(channelEmailSmtpId.value)
  return JSON.stringify(cfg)
}

const buildWebhookConfig = () => {
  const headers: Record<string, string> = {}
  channelWebhookHeaders.value.forEach(h => { if (h.key.trim()) headers[h.key.trim()] = h.value.trim() })
  return JSON.stringify({
    url: channelWebhookUrl.value,
    method: channelWebhookMethod.value,
    headers,
    template: channelWebhookTemplate.value
  })
}

const loadChannels = async () => {
  try {
    const res = await getNotificationChannels()
    if (res.code === 200 && res.data) channels.value = res.data.list || []
  } catch (e) { console.error(e) }
}

const loadSmtpForSelect = async () => {
  try {
    const res = await getSmtpConfigs()
    if (res.code === 200 && Array.isArray(res.data)) smtpConfigsForSelect.value = res.data
  } catch (e) { console.error(e) }
}

const openCreateChannel = (preset?: string) => {
  editingChannel.value = null
  channelFormError.value = ''
  loadSmtpForSelect()

  if (preset === 'wechat') {
    channelForm.value = { type: 'webhook', name: '企业微信机器人', config: '', enabled: 1 }
    channelWebhookUrl.value = 'https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key='
    channelWebhookMethod.value = 'POST'
    channelWebhookHeaders.value = [{key:'Content-Type',value:'application/json'}]
    channelWebhookTemplate.value = presetTemplates.wechat!.template
    channelEmailTo.value = ''
    channelEmailSmtpId.value = ''
  } else {
    channelForm.value = { type: 'email', name: '', config: '', enabled: 1 }
    channelEmailTo.value = ''
    channelEmailSmtpId.value = ''
    channelWebhookUrl.value = ''
    channelWebhookMethod.value = 'POST'
    channelWebhookHeaders.value = [{key:'Content-Type',value:'application/json'}]
    channelWebhookTemplate.value = presetTemplates.generic!.template
  }
  showChannelModal.value = true
}

const openEditChannel = (ch: NotificationChannel) => {
  editingChannel.value = ch
  channelForm.value = { type: ch.type, name: ch.name, config: ch.config, enabled: ch.enabled }
  channelFormError.value = ''
  loadSmtpForSelect()

  if (ch.type === 'email') {
    try {
      const cfg = JSON.parse(ch.config || '{}')
      channelEmailTo.value = cfg.to || ''
      channelEmailSmtpId.value = cfg.smtpConfigId ? String(cfg.smtpConfigId) : ''
    } catch { channelEmailTo.value = ''; channelEmailSmtpId.value = '' }
    channelWebhookUrl.value = ''
    channelWebhookMethod.value = 'POST'
    channelWebhookHeaders.value = [{key:'Content-Type',value:'application/json'}]
    channelWebhookTemplate.value = presetTemplates.generic!.template
  } else {
    try {
      const cfg = JSON.parse(ch.config || '{}')
      channelWebhookUrl.value = cfg.url || ''
      channelWebhookMethod.value = cfg.method || 'POST'
      const hdrs = cfg.headers || {}
      channelWebhookHeaders.value = Object.keys(hdrs).length > 0
        ? Object.entries(hdrs).map(([key, value]) => ({ key, value: String(value) }))
        : [{key:'Content-Type',value:'application/json'}]
      channelWebhookTemplate.value = cfg.template || presetTemplates.generic!.template
    } catch {
      channelWebhookUrl.value = ''
      channelWebhookMethod.value = 'POST'
      channelWebhookHeaders.value = [{key:'Content-Type',value:'application/json'}]
      channelWebhookTemplate.value = presetTemplates.generic!.template
    }
    channelEmailTo.value = ''
    channelEmailSmtpId.value = ''
  }
  showChannelModal.value = true
}

const closeChannelModal = () => { showChannelModal.value = false; editingChannel.value = null }

const handleSaveChannel = async () => {
  if (!channelForm.value.name.trim()) { channelFormError.value = '请输入渠道名称'; return }

  if (channelForm.value.type === 'email') {
    if (!channelEmailTo.value.trim()) { channelFormError.value = '请输入收件人邮箱'; return }
    channelForm.value.config = buildEmailConfig()
  } else {
    if (!channelWebhookUrl.value.trim()) { channelFormError.value = '请输入 Webhook URL'; return }
    channelForm.value.config = buildWebhookConfig()
  }

  channelFormError.value = ''
  try {
    const res = editingChannel.value
      ? await updateNotificationChannel({ id: editingChannel.value.id, ...channelForm.value })
      : await createNotificationChannel(channelForm.value)
    if (res.code === 200) { closeChannelModal(); loadChannels() }
    else { channelFormError.value = res.message || '操作失败' }
  } catch (e: any) { channelFormError.value = e.message || '操作失败' }
}

const handleDeleteChannel = async (id: number) => {
  if (!confirm('确定要删除这个通知渠道吗？')) return
  try {
    const res = await deleteNotificationChannel(id)
    if (res.code === 200) loadChannels()
    else alert('删除失败: ' + res.message)
  } catch (e: any) { alert('删除失败') }
}

const handleTestChannel = async (id: number) => {
  try {
    const res = await testNotificationChannel(id)
    if (res.code === 200) alert('测试通知已发送')
    else alert('测试失败: ' + res.message)
  } catch (e: any) { alert('测试失败') }
}

// 渠道展示摘要
const getChannelSummary = (ch: NotificationChannel) => {
  if (ch.type === 'email') {
    try {
      const cfg = JSON.parse(ch.config || '{}')
      const smtpCfg = smtpConfigs.value.find(s => s.id === cfg.smtpConfigId)
      const smtpName = smtpCfg ? ` / SMTP: ${smtpCfg.name}` : ''
      return `收件人: ${cfg.to || '-'}${smtpName}`
    } catch { return ch.config?.substring(0, 60) || '' }
  }
  try {
    const cfg = JSON.parse(ch.config || '{}')
    return `URL: ${cfg.url || '-'}`
  } catch { return ch.config?.substring(0, 60) || '' }
}

// ======== 事件通知配置 ========
const eventConfigs = ref<EventConfig[]>([])

const loadEventConfigs = async () => {
  try {
    const res = await getEventConfigs()
    if (res.code === 200 && Array.isArray(res.data)) eventConfigs.value = res.data
  } catch (e) { console.error(e) }
}

const handleToggleEvent = async (evt: EventConfig) => {
  try {
    const res = await saveEventConfig({ eventType: evt.eventType, enabled: evt.enabled, channelIds: evt.channelIds || '' })
    if (res.code === 200) { loadEventConfigs() } else { alert(res.message || '保存失败') }
  } catch (e: any) { alert('保存失败') }
}

const handleEventChannelChange = async (evt: EventConfig) => {
  try {
    const res = await saveEventConfig({ eventType: evt.eventType, enabled: evt.enabled, channelIds: evt.channelIds || '' })
    if (res.code !== 200) alert(res.message || '保存失败')
  } catch (e: any) { alert('保存失败') }
}

// ======== 通知日志 ========
const logs = ref<NotificationLog[]>([])
const logPage = ref(1)
const logPageSize = ref(20)
const logTotal = ref(0)
const logTotalPage = ref(0)
const selectedLogIds = ref<Set<number>>(new Set())
const logDeleting = ref(false)

const loadLogs = async () => {
  loading.value = true
  try {
    const res = await getNotificationLogs({ pageNum: logPage.value, pageSize: logPageSize.value })
    if (res.code === 200 && res.data) {
      logs.value = res.data.list || []
      logTotal.value = res.data.totalCount || 0
      logTotalPage.value = res.data.totalPage || 0
    }
  } catch (e) { console.error(e) }
  finally { loading.value = false }
}

const isAllLogsSelected = computed(() => logs.value.length > 0 && logs.value.every(l => selectedLogIds.value.has(l.id)))
const isSomeLogsSelected = computed(() => logs.value.some(l => selectedLogIds.value.has(l.id)) && !isAllLogsSelected.value)

const toggleSelectAllLogs = () => {
  if (isAllLogsSelected.value) {
    logs.value.forEach(l => selectedLogIds.value.delete(l.id))
  } else {
    logs.value.forEach(l => selectedLogIds.value.add(l.id))
  }
  selectedLogIds.value = new Set(selectedLogIds.value)
}

const toggleSelectLog = (id: number) => {
  if (selectedLogIds.value.has(id)) selectedLogIds.value.delete(id)
  else selectedLogIds.value.add(id)
  selectedLogIds.value = new Set(selectedLogIds.value)
}

const handleDeleteLogs = async () => {
  if (selectedLogIds.value.size === 0) return
  if (!confirm(`确定删除选中的 ${selectedLogIds.value.size} 条通知日志？此操作不可撤销。`)) return
  logDeleting.value = true
  try {
    const res = await deleteNotificationLogs(Array.from(selectedLogIds.value))
    if (res.code === 200) {
      toast.success(`已删除 ${res.data || 0} 条日志`)
      selectedLogIds.value = new Set()
      await loadLogs()
    } else {
      toast.error(res.msg || '删除失败')
    }
  } catch (e: any) {
    toast.error(e.message || '删除失败')
  } finally { logDeleting.value = false }
}

const formatTime = (t: string) => t ? new Date(t).toLocaleString('zh-CN') : '-'
const getStatusColor = (s: number) => { switch (s) { case 0: return '#faad14'; case 1: return '#52c41a'; case -1: return '#ff4d4f'; default: return '#999' } }
const getEventTypeText = (et: string) => {
  const map: Record<string, string> = { ws_disconnect: 'WebSocket断连', cookie_expire: 'Cookie过期', kami_low: '卡密库存不足', delivery_fail: '发货失败', captcha: '触发验证码', monitor_alert: '监控告警' }
  return map[et] || et
}
</script>

<template>
  <div class="nm">
    <div class="nm__header">
      <div class="nm__title-row">
        <WebsiteIcon name="notifications" class="nm__title-icon" />
        <h1 class="nm__title">通知管理</h1>
      </div>
    </div>

    <!-- Tabs -->
    <div class="nm__tabs" :class="{ 'nm__tabs--mobile': isMobile }">
      <button class="nm__tab" :class="{ 'nm__tab--active': activeTab === 'smtp' }" @click="activeTab='smtp'; loadSmtpConfigs()">SMTP 配置</button>
      <button class="nm__tab" :class="{ 'nm__tab--active': activeTab === 'channels' }" @click="activeTab='channels'">通知渠道</button>
      <button class="nm__tab" :class="{ 'nm__tab--active': activeTab === 'events' }" @click="activeTab='events'; loadEventConfigs()">事件开关</button>
      <button class="nm__tab" :class="{ 'nm__tab--active': activeTab === 'logs' }" @click="activeTab='logs'">通知日志</button>
    </div>

    <div class="nm__content">
      <!-- ===== SMTP 配置（多记录） ===== -->
      <div v-show="activeTab === 'smtp'" class="nm__panel">
        <div class="nm__section">
          <div class="nm__section-header">
            <div class="nm__section-title">SMTP 配置</div>
            <button class="nm__btn nm__btn--sm nm__btn--primary" @click="openCreateSmtp()">+ 新增</button>
          </div>
          <p class="nm__desc">管理多个 SMTP 邮件服务器，每个邮件渠道可选择使用不同的配置</p>
          <div v-if="smtpConfigs.length === 0" class="nm__empty">暂无 SMTP 配置，点击上方按钮新增</div>
          <div v-else class="nm__smtp-list">
            <div v-for="cfg in smtpConfigs" :key="cfg.id" class="nm__smtp-card">
              <div class="nm__smtp-top">
                <span class="nm__smtp-name">{{ cfg.name }}</span>
                <span class="nm__smtp-status" :class="{ 'nm__smtp-status--on': cfg.sslEnabled }">{{ cfg.sslEnabled ? 'SSL' : 'TLS' }}</span>
              </div>
              <div class="nm__smtp-desc" v-if="cfg.description">{{ cfg.description }}</div>
              <div class="nm__smtp-info">{{ cfg.host }}:{{ cfg.port }}</div>
              <div class="nm__smtp-info">发件人: {{ cfg.fromAddr }}</div>
              <div class="nm__smtp-actions">
                <button class="nm__btn nm__btn--xs" @click="openEditSmtp(cfg)">编辑</button>
                <button class="nm__btn nm__btn--xs nm__btn--test" :disabled="smtpTestingId === cfg.id" @click="handleTestSmtp(cfg.id!)">{{ smtpTestingId === cfg.id ? '测试中...' : '测试' }}</button>
                <button class="nm__btn nm__btn--xs nm__btn--danger" @click="handleDeleteSmtp(cfg)">删除</button>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- ===== 通知渠道 ===== -->
      <div v-show="activeTab === 'channels'" class="nm__panel">
        <div class="nm__section">
          <div class="nm__section-header">
            <div class="nm__section-title">通知渠道</div>
            <div class="nm__header-actions">
              <button class="nm__btn nm__btn--sm nm__btn--primary" @click="openCreateChannel()">+ 添加</button>
              <button class="nm__btn nm__btn--sm nm__btn--wechat" @click="openCreateChannel('wechat')">+ 企业微信</button>
            </div>
          </div>
          <div v-if="channels.length === 0" class="nm__empty">暂无通知渠道，点击上方按钮创建</div>
          <div v-else class="nm__channel-grid">
            <div v-for="ch in channels" :key="ch.id" class="nm__channel-card">
              <div class="nm__channel-top">
                <span class="nm__channel-badge" :class="{ 'nm__channel-badge--email': ch.type === 'email', 'nm__channel-badge--webhook': ch.type === 'webhook' }">{{ ch.type === 'email' ? '📧' : '🔗' }} {{ ch.type === 'email' ? '邮件' : 'Webhook' }}</span>
                <span class="nm__channel-status" :class="{ 'nm__channel-status--on': ch.enabled }">{{ ch.enabled ? '已启用' : '已禁用' }}</span>
              </div>
              <div class="nm__channel-name">{{ ch.name }}</div>
              <div class="nm__channel-summary">{{ getChannelSummary(ch) }}</div>
              <div class="nm__channel-actions">
                <button class="nm__btn nm__btn--xs" @click="openEditChannel(ch)">编辑</button>
                <button class="nm__btn nm__btn--xs nm__btn--test" @click="handleTestChannel(ch.id)">测试</button>
                <button class="nm__btn nm__btn--xs nm__btn--danger" @click="handleDeleteChannel(ch.id)">删除</button>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- ===== 事件开关 ===== -->
      <div v-show="activeTab === 'events'" class="nm__panel">
        <div class="nm__section">
          <div class="nm__section-title">事件通知开关</div>
          <p class="nm__desc">控制每种系统事件是否发送通知，以及发送到哪些渠道</p>
          <div class="nm__event-list">
            <div v-for="evt in eventConfigs" :key="evt.eventType" class="nm__event-row">
              <div class="nm__event-info">
                <span class="nm__event-name">{{ evt.eventTypeName }}</span>
                <span class="nm__event-key">{{ evt.eventType }}</span>
              </div>
              <div class="nm__event-controls">
                <select class="nm__event-select" :value="evt.channelIds || ''" @change="evt.channelIds = ($event.target as HTMLSelectElement).value; handleEventChannelChange(evt)">
                  <option value="">默认（全部已启用渠道）</option>
                  <option v-for="ch in channels" :key="ch.id" :value="String(ch.id)">{{ ch.name }}</option>
                  <option v-if="channels.length > 1" :value="channels.map(c=>c.id).join(',')">全部渠道</option>
                </select>
                <label class="nm__switch">
                  <input type="checkbox" :checked="evt.enabled === 1" @change="evt.enabled = evt.enabled === 1 ? 0 : 1; handleToggleEvent(evt)" />
                  <span class="nm__switch-track"></span>
                  <span class="nm__switch-thumb"></span>
                </label>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- ===== 通知日志 ===== -->
      <div v-show="activeTab === 'logs'" class="nm__panel">
        <div class="nm__section">
          <div class="nm__section-header">
            <div class="nm__section-title">通知日志</div>
            <div class="nm__log-toolbar">
              <span class="nm__log-count" v-if="selectedLogIds.size > 0">已选 {{ selectedLogIds.size }} 项</span>
              <button class="nm__btn nm__btn--sm" :disabled="logDeleting || selectedLogIds.size === 0" @click="handleDeleteLogs">
                {{ logDeleting ? '删除中...' : '批量删除' }}
              </button>
              <button class="nm__btn nm__btn--sm nm__btn--primary" :disabled="loading" @click="loadLogs()">
                {{ loading ? '刷新中...' : '刷新' }}
              </button>
            </div>
          </div>
          <div v-if="!isMobile">
            <div class="nm__log-table-wrap">
              <table class="nm__log-table">
                <thead><tr>
                  <th class="nm__log-check"><input type="checkbox" :checked="isAllLogsSelected" :indeterminate.prop="isSomeLogsSelected" @change="toggleSelectAllLogs" /></th>
                  <th>事件类型</th><th>标题</th><th>内容</th><th>状态</th><th>错误</th><th>上下文</th><th>发送时间</th><th>创建时间</th>
                </tr></thead>
                <tbody>
                  <tr v-if="loading"><td colspan="9" class="nm__log-empty">加载中...</td></tr>
                  <tr v-else-if="logs.length === 0"><td colspan="9" class="nm__log-empty">暂无通知日志</td></tr>
                  <tr v-for="log in logs" :key="log.id" :class="{ 'nm__log-row--selected': selectedLogIds.has(log.id) }">
                    <td class="nm__log-check"><input type="checkbox" :checked="selectedLogIds.has(log.id)" @change="toggleSelectLog(log.id)" /></td>
                    <td><span class="nm__event-badge">{{ getEventTypeText(log.eventType) }}</span></td>
                    <td class="nm__log-ellipsis" :title="log.title">{{ log.title || '-' }}</td>
                    <td class="nm__log-ellipsis" :title="log.content">{{ log.content || '-' }}</td>
                    <td><span class="nm__log-status" :style="{ color: getStatusColor(log.status) }">{{ log.statusText }}</span></td>
                    <td class="nm__log-err" :title="log.error">{{ log.error || '-' }}</td>
                    <td class="nm__log-ellipsis" :title="log.contextKey">{{ log.contextKey || '-' }}</td>
                    <td>{{ formatTime(log.sentAt) }}</td>
                    <td>{{ formatTime(log.createdAt) }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
            <div v-if="logTotalPage > 1" class="nm__pagination">
              <button :disabled="logPage <= 1" @click="logPage--; loadLogs()">上一页</button>
              <span>{{ logPage }} / {{ logTotalPage }}</span>
              <button :disabled="logPage >= logTotalPage" @click="logPage++; loadLogs()">下一页</button>
            </div>
          </div>
          <div v-else class="nm__log-cards">
            <div v-if="loading" class="nm__log-empty">加载中...</div>
            <div v-else-if="logs.length === 0" class="nm__log-empty">暂无通知日志</div>
            <div v-for="log in logs" :key="log.id" class="nm__log-card" :class="{ 'nm__log-card--selected': selectedLogIds.has(log.id) }">
              <div class="nm__log-card-header">
                <label class="nm__log-check-label"><input type="checkbox" :checked="selectedLogIds.has(log.id)" @change="toggleSelectLog(log.id)" /></label>
                <span class="nm__event-badge">{{ getEventTypeText(log.eventType) }}</span>
                <span class="nm__log-status" :style="{ color: getStatusColor(log.status) }">{{ log.statusText }}</span>
              </div>
              <div class="nm__log-card-title">{{ log.title || '-' }}</div>
              <div class="nm__log-card-content">{{ (log.content || '').substring(0, 100) }}</div>
              <div class="nm__log-card-meta">
                <span>{{ formatTime(log.createdAt) }}</span>
                <span v-if="log.contextKey" style="color:rgba(28,28,30,.55)">{{ log.contextKey }}</span>
                <span v-if="log.error" style="color:#ff4d4f">{{ log.error }}</span>
              </div>
            </div>
            <div v-if="logTotalPage > 1" class="nm__pagination">
              <button :disabled="logPage <= 1" @click="logPage--; loadLogs()">上一页</button>
              <span>{{ logPage }} / {{ logTotalPage }}</span>
              <button :disabled="logPage >= logTotalPage" @click="logPage++; loadLogs()">下一页</button>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- SMTP 配置弹窗 -->
    <div v-if="showSmtpModal" class="nm__modal-overlay" @click.self="closeSmtpModal">
      <div class="nm__modal">
        <div class="nm__modal-header">
          <h3>{{ smtpModalTitle }}</h3>
          <button class="nm__modal-close" @click="closeSmtpModal">✕</button>
        </div>
        <div class="nm__modal-body">
          <div v-if="smtpFormError" class="nm__form-error">{{ smtpFormError }}</div>
          <div class="nm__field">
            <label class="nm__label">名称 *</label>
            <input v-model="smtpForm.name" placeholder="如：QQ企业邮" />
          </div>
          <div class="nm__field">
            <label class="nm__label">描述</label>
            <input v-model="smtpForm.description" placeholder="如：用于给管理员发送通知" />
          </div>
          <div class="nm__field-row">
            <div class="nm__field">
              <label class="nm__label">SMTP 服务器 *</label>
              <input v-model="smtpForm.host" placeholder="如 smtp.exmail.qq.com" />
            </div>
            <div class="nm__field" style="max-width:100px">
              <label class="nm__label">端口</label>
              <input v-model.number="smtpForm.port" type="number" placeholder="465" />
            </div>
            <div class="nm__field" style="max-width:80px">
              <label class="nm__label">SSL</label>
              <label class="nm__switch" style="margin-top:6px">
                <input type="checkbox" v-model="smtpForm.sslEnabled" :true-value="1" :false-value="0" />
                <span class="nm__switch-track"></span>
                <span class="nm__switch-thumb"></span>
              </label>
            </div>
          </div>
          <div class="nm__field">
            <label class="nm__label">用户名 *</label>
            <input v-model="smtpForm.username" placeholder="发件人邮箱账号" />
          </div>
          <div class="nm__field">
            <label class="nm__label">密码 / 授权码 *</label>
            <input v-model="smtpForm.password" type="password" placeholder="邮箱密码或SMTP授权码" />
          </div>
          <div class="nm__field">
            <label class="nm__label">发件人邮箱 *</label>
            <input v-model="smtpForm.fromAddr" placeholder="发件人邮箱地址" />
          </div>
        </div>
        <div class="nm__modal-footer">
          <button class="nm__btn" @click="closeSmtpModal">取消</button>
          <button class="nm__btn nm__btn--primary" :disabled="smtpSaving" @click="handleSaveSmtp">{{ smtpSaving ? '保存中...' : '确定' }}</button>
        </div>
      </div>
    </div>

    <!-- 渠道编辑弹窗（结构化表单） -->
    <div v-if="showChannelModal" class="nm__modal-overlay" @click.self="closeChannelModal">
      <div class="nm__modal">
        <div class="nm__modal-header">
          <h3>{{ channelModalTitle }}</h3>
          <button class="nm__modal-close" @click="closeChannelModal">✕</button>
        </div>
        <div class="nm__modal-body">
          <div v-if="channelFormError" class="nm__form-error">{{ channelFormError }}</div>
          <div class="nm__field">
            <label class="nm__label">渠道类型</label>
            <select v-model="channelForm.type">
              <option value="email">邮件 (Email)</option>
              <option value="webhook">Webhook</option>
            </select>
          </div>
          <div class="nm__field">
            <label class="nm__label">渠道名称 *</label>
            <input v-model="channelForm.name" placeholder="如：管理员邮箱" />
          </div>

          <!-- 邮件渠道表单 -->
          <template v-if="channelForm.type === 'email'">
            <div class="nm__field">
              <label class="nm__label">收件人邮箱 *</label>
              <input v-model="channelEmailTo" placeholder="admin@example.com" />
            </div>
            <div class="nm__field">
              <label class="nm__label">SMTP 配置</label>
              <select v-model="channelEmailSmtpId">
                <option value="">请选择...</option>
                <option v-for="cfg in smtpConfigsForSelect" :key="cfg.id" :value="String(cfg.id)">{{ cfg.name }} ({{ cfg.host }})</option>
              </select>
            </div>
          </template>

          <!-- Webhook 渠道表单 -->
          <template v-if="channelForm.type === 'webhook'">
            <div class="nm__field">
              <label class="nm__label">Webhook URL *</label>
              <input v-model="channelWebhookUrl" placeholder="https://example.com/webhook" />
            </div>
            <div class="nm__field">
              <label class="nm__label">请求方法</label>
              <select v-model="channelWebhookMethod">
                <option value="POST">POST</option>
                <option value="GET">GET</option>
                <option value="PUT">PUT</option>
              </select>
            </div>
            <div class="nm__field">
              <label class="nm__label">请求头</label>
              <div v-for="(hdr, i) in channelWebhookHeaders" :key="i" class="nm__hdr-row">
                <input v-model="hdr.key" placeholder="Key" class="nm__hdr-key" />
                <input v-model="hdr.value" placeholder="Value" class="nm__hdr-val" />
                <button class="nm__btn nm__btn--xs nm__btn--danger" @click="channelWebhookHeaders.splice(i, 1)">×</button>
              </div>
              <button class="nm__btn nm__btn--xs" style="margin-top:6px" @click="channelWebhookHeaders.push({key:'',value:''})">+ 添加请求头</button>
            </div>
            <div class="nm__field">
              <label class="nm__label">消息模板</label>
              <textarea v-model="channelWebhookTemplate" rows="4" placeholder='{"msgtype":"text","text":{"content":"..."}}'></textarea>
            </div>
            <div class="nm__preset-bar">
              <span class="nm__preset-label">预设模板:</span>
              <button v-for="(p, k) in presetTemplates" :key="k" class="nm__btn nm__btn--xs nm__btn--preset" @click="applyPreset(k)">{{ p.name }}</button>
            </div>
          </template>

          <div class="nm__field">
            <label class="nm__checkbox"><input type="checkbox" v-model="channelForm.enabled" :true-value="1" :false-value="0" /> 启用</label>
          </div>
        </div>
        <div class="nm__modal-footer">
          <button class="nm__btn" @click="closeChannelModal">取消</button>
          <button class="nm__btn nm__btn--primary" @click="handleSaveChannel">确定</button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
/* ========== 布局 ========== */
.nm { padding: 0; }
.nm__header { margin-bottom: 16px; padding-bottom: 12px; border-bottom: 0.5px solid rgba(60,60,67,.12); }
.nm__title-row { display: flex; align-items: center; gap: 10px; }
.nm__title-icon { width: 30px; height: 30px; flex-shrink: 0; }
.nm__title { margin: 0; font-size: 20px; font-weight: 600; color: #1c1c1e; }

/* ========== Tabs ========== */
.nm__tabs { display: flex; gap: 2px; background: rgba(118,118,128,.12); border-radius: 10px; padding: 2px; margin-bottom: 16px; }
.nm__tabs--mobile { overflow-x: auto; -webkit-overflow-scrolling: touch; scrollbar-width: none; }
.nm__tabs--mobile::-webkit-scrollbar { display: none; }
.nm__tab { flex: 1; padding: 8px 16px; border: none; background: transparent; border-radius: 8px; font-size: 13px; font-weight: 500; color: rgba(28,28,30,.55); cursor: pointer; transition: all .2s; white-space: nowrap; }
.nm__tab:hover { color: #1c1c1e; }
.nm__tab--active { background: #fff; color: #0A84FF; font-weight: 600; box-shadow: 0 1px 3px rgba(0,0,0,.08); }

/* ========== 通用面板 ========== */
.nm__content { display: flex; flex-direction: column; }
.nm__panel { }
.nm__section { background: #fff; border-radius: 10px; padding: 20px; box-shadow: 0 1px 3px rgba(0,0,0,.06); border: 0.5px solid rgba(60,60,67,.08); }
.nm__section-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; flex-wrap: wrap; gap: 8px; }
.nm__section-title { font-size: 15px; font-weight: 600; color: #1c1c1e; }
.nm__header-actions { display: flex; gap: 8px; }
.nm__desc { font-size: 13px; color: rgba(28,28,30,.55); margin: -8px 0 16px; }

/* ========== 表单 ========== */
.nm__form { display: flex; flex-direction: column; gap: 14px; max-width: 500px; }
.nm__field { display: flex; flex-direction: column; gap: 4px; }
.nm__field-row { display: flex; gap: 12px; }
.nm__field-row .nm__field { flex: 1; }
.nm__label { font-size: 12px; font-weight: 600; color: rgba(28,28,30,.7); text-transform: uppercase; letter-spacing: .3px; }
.nm__field input, .nm__field select, .nm__field textarea { width: 100%; padding: 8px 12px; border: 1px solid rgba(60,60,67,.15); border-radius: 8px; font-size: 14px; font-family: inherit; background: #fff; box-sizing: border-box; transition: border-color .2s; }
.nm__field input:focus, .nm__field select:focus, .nm__field textarea:focus { outline: none; border-color: #0A84FF; }
.nm__field textarea { resize: vertical; min-height: 80px; font-family: 'SF Mono', 'Menlo', monospace; font-size: 13px; }
.nm__actions { display: flex; gap: 8px; margin-top: 4px; }
.nm__form-error { background: #fef0f0; border: 1px solid #ffccc7; padding: 8px 12px; border-radius: 8px; color: #ff4d4f; font-size: 13px; margin-bottom: 12px; }

/* ========== Headers 行 ========== */
.nm__hdr-row { display: flex; gap: 6px; margin-bottom: 4px; }
.nm__hdr-key { flex: 2; }
.nm__hdr-val { flex: 3; }

/* ========== 预设模板栏 ========== */
.nm__preset-bar { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.nm__preset-label { font-size: 12px; color: rgba(28,28,30,.55); font-weight: 500; }
.nm__btn--preset { background: #f0f5ff; border-color: #adc6ff; color: #2f54eb; }
.nm__btn--preset:hover { background: #d6e4ff; }

/* ========== Buttons ========== */
.nm__btn { padding: 8px 16px; border: 1px solid rgba(60,60,67,.15); border-radius: 8px; background: #fff; cursor: pointer; font-size: 13px; font-weight: 500; transition: all .15s; color: #1c1c1e; }
.nm__btn:hover { border-color: #0A84FF; color: #0A84FF; }
.nm__btn:disabled { opacity: .5; cursor: not-allowed; }
.nm__btn--primary { background: #0A84FF; color: #fff; border-color: #0A84FF; }
.nm__btn--primary:hover { background: #0a6dcc; color: #fff; }
.nm__btn--danger { border-color: #ff4d4f; color: #ff4d4f; }
.nm__btn--danger:hover { background: #fff2f0; }
.nm__btn--wechat { background: #07C160; color: #fff; border-color: #07C160; }
.nm__btn--wechat:hover { background: #06ad56; color: #fff; }
.nm__btn--test { border-color: #34c759; color: #34c759; }
.nm__btn--test:hover { background: #f6ffed; }
.nm__btn--sm { padding: 6px 12px; font-size: 12px; }
.nm__btn--xs { padding: 3px 8px; font-size: 11px; border-radius: 5px; }

/* ========== Switch ========== */
.nm__switch { position: relative; display: inline-flex; align-items: center; cursor: pointer; gap: 8px; }
.nm__switch input { position: absolute; opacity: 0; width: 0; height: 0; }
.nm__switch-track { width: 40px; height: 22px; background: rgba(120,120,128,.32); border-radius: 11px; transition: background .2s; position: relative; }
.nm__switch input:checked + .nm__switch-track { background: #34c759; }
.nm__switch-thumb { position: absolute; top: 2px; left: 2px; width: 18px; height: 18px; background: #fff; border-radius: 50%; transition: transform .2s; box-shadow: 0 1px 3px rgba(0,0,0,.15); pointer-events: none; }
.nm__switch input:checked + .nm__switch-track + .nm__switch-thumb { transform: translateX(18px); }
.nm__checkbox { display: flex; align-items: center; gap: 6px; font-size: 13px; cursor: pointer; }
.nm__checkbox input { width: auto; }

/* ========== SMTP 卡片 ========== */
.nm__smtp-list { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 12px; }
.nm__smtp-card { border: 1px solid rgba(60,60,67,.1); border-radius: 10px; padding: 14px; background: #fafafa; transition: all .2s; }
.nm__smtp-card:hover { border-color: rgba(10,132,255,.3); box-shadow: 0 2px 8px rgba(10,132,255,.06); }
.nm__smtp-top { display: flex; justify-content: space-between; align-items: center; margin-bottom: 6px; }
.nm__smtp-name { font-size: 14px; font-weight: 600; color: #1c1c1e; }
.nm__smtp-status { font-size: 11px; color: #999; background: rgba(120,120,128,.08); padding: 1px 6px; border-radius: 3px; }
.nm__smtp-status--on { color: #52c41a; background: #f6ffed; }
.nm__smtp-desc { font-size: 12px; color: rgba(28,28,30,.45); margin-bottom: 4px; }
.nm__smtp-info { font-size: 12px; color: rgba(28,28,30,.6); margin-bottom: 2px; }
.nm__smtp-actions { display: flex; gap: 6px; margin-top: 10px; }

/* ========== 渠道卡片 ========== */
.nm__channel-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 12px; }
.nm__channel-card { border: 1px solid rgba(60,60,67,.1); border-radius: 10px; padding: 14px; background: #fafafa; transition: all .2s; }
.nm__channel-card:hover { border-color: rgba(10,132,255,.3); box-shadow: 0 2px 8px rgba(10,132,255,.06); }
.nm__channel-top { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; }
.nm__channel-badge { font-size: 11px; padding: 2px 8px; border-radius: 4px; font-weight: 500; }
.nm__channel-badge--email { background: #e6f7ff; color: #1890ff; }
.nm__channel-badge--webhook { background: #fff7e6; color: #d46b08; }
.nm__channel-status { font-size: 11px; color: #999; }
.nm__channel-status--on { color: #34c759; }
.nm__channel-name { font-size: 14px; font-weight: 600; color: #1c1c1e; margin-bottom: 4px; }
.nm__channel-summary { font-size: 11px; color: rgba(28,28,30,.55); margin-bottom: 10px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.nm__channel-actions { display: flex; gap: 6px; }
.nm__empty { text-align: center; padding: 40px; color: #999; font-size: 14px; }

/* ========== 事件开关 ========== */
.nm__event-list { display: flex; flex-direction: column; gap: 6px; }
.nm__event-row { display: flex; justify-content: space-between; align-items: center; padding: 12px 14px; background: #fafafa; border-radius: 8px; border: 1px solid rgba(60,60,67,.06); }
.nm__event-info { display: flex; flex-direction: column; gap: 2px; }
.nm__event-name { font-size: 14px; font-weight: 500; color: #1c1c1e; }
.nm__event-key { font-size: 11px; color: rgba(28,28,30,.4); font-family: 'SF Mono', 'Menlo', monospace; }
.nm__event-controls { display: flex; align-items: center; gap: 12px; }
.nm__event-select { padding: 4px 8px; border: 1px solid rgba(60,60,67,.15); border-radius: 6px; font-size: 12px; background: #fff; max-width: 140px; }

/* ========== 日志表格 ========== */
.nm__log-table-wrap { overflow-x: auto; }
.nm__log-table { width: 100%; border-collapse: collapse; font-size: 13px; }
.nm__log-table th, .nm__log-table td { padding: 10px 14px; text-align: left; border-bottom: 1px solid rgba(60,60,67,.06); }
.nm__log-table th { background: #fafafa; font-weight: 600; color: rgba(28,28,30,.55); font-size: 11px; text-transform: uppercase; letter-spacing: .3px; }
.nm__log-table tr:hover td { background: #f5f5f5; }
.nm__log-check { width: 36px; text-align: center; white-space: nowrap; }
.nm__log-check input { width: 16px; height: 16px; cursor: pointer; }
.nm__log-row--selected td { background: rgba(10,132,255,.06) !important; }
.nm__log-card--selected { border-color: #0A84FF !important; background: rgba(10,132,255,.04) !important; }
.nm__log-check-label { display: flex; align-items: center; cursor: pointer; }
.nm__log-check-label input { width: 16px; height: 16px; }
.nm__log-toolbar { display: flex; align-items: center; gap: 8px; }
.nm__log-count { font-size: 12px; color: #0A84FF; font-weight: 500; }
.nm__log-ellipsis { max-width: 180px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.nm__log-err { max-width: 120px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: #ff4d4f; }
.nm__event-badge { font-size: 11px; background: rgba(10,132,255,.1); color: #0A84FF; padding: 2px 8px; border-radius: 4px; font-weight: 500; }
.nm__log-status { font-weight: 600; font-size: 12px; }
.nm__log-empty { text-align: center; padding: 40px; color: #999; }

/* ========== 日志卡片（移动端） ========== */
.nm__log-cards { display: flex; flex-direction: column; gap: 8px; }
.nm__log-card { border: 1px solid rgba(60,60,67,.08); border-radius: 10px; padding: 12px; background: #fafafa; }
.nm__log-card-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 6px; }
.nm__log-card-title { font-size: 13px; font-weight: 500; color: #1c1c1e; margin-bottom: 4px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.nm__log-card-content { font-size: 12px; color: rgba(28,28,30,.55); margin-bottom: 6px; }
.nm__log-card-meta { font-size: 11px; color: rgba(28,28,30,.35); display: flex; justify-content: space-between; }

/* ========== 分页 ========== */
.nm__pagination { display: flex; justify-content: center; align-items: center; gap: 12px; margin-top: 16px; padding-top: 12px; border-top: 1px solid rgba(60,60,67,.06); }
.nm__pagination button { padding: 6px 12px; background: #fff; border: 1px solid rgba(60,60,67,.15); border-radius: 6px; cursor: pointer; font-size: 12px; }
.nm__pagination button:hover:not(:disabled) { border-color: #0A84FF; color: #0A84FF; }
.nm__pagination button:disabled { opacity: .4; cursor: not-allowed; }
.nm__pagination span { font-size: 13px; color: rgba(28,28,30,.45); }

/* ========== 弹窗 ========== */
.nm__modal-overlay { position: fixed; top: 0; left: 0; right: 0; bottom: 0; background: rgba(0,0,0,.4); backdrop-filter: blur(8px); display: flex; justify-content: center; align-items: center; z-index: 1000; }
.nm__modal { background: #fff; border-radius: 12px; width: 520px; max-width: 92vw; max-height: 88vh; display: flex; flex-direction: column; box-shadow: 0 8px 32px rgba(0,0,0,.15); }
.nm__modal-header { display: flex; justify-content: space-between; align-items: center; padding: 16px 20px; border-bottom: 0.5px solid rgba(60,60,67,.1); }
.nm__modal-header h3 { margin: 0; font-size: 16px; font-weight: 600; }
.nm__modal-close { background: none; border: none; font-size: 18px; cursor: pointer; color: #999; padding: 4px; }
.nm__modal-close:hover { color: #333; }
.nm__modal-body { padding: 20px; overflow-y: auto; flex: 1; display: flex; flex-direction: column; gap: 14px; }
.nm__modal-footer { display: flex; justify-content: flex-end; gap: 10px; padding: 16px 20px; border-top: 0.5px solid rgba(60,60,67,.1); }

/* ========== 移动端适配 ========== */
@media (max-width: 767px) {
  .nm__section { padding: 14px; }
  .nm__channel-grid, .nm__smtp-list { grid-template-columns: 1fr; }
  .nm__event-row { flex-direction: column; align-items: flex-start; gap: 8px; }
  .nm__event-controls { width: 100%; justify-content: space-between; }
  .nm__modal { width: 100%; max-width: 100%; height: 100%; max-height: 100%; border-radius: 0; }
  .nm__modal-header { padding: 14px 16px; }
  .nm__modal-body { padding: 16px; }
  .nm__modal-footer { padding: 14px 16px; }
  .nm__log-table { display: none; }
  .nm__header-actions { width: 100%; }
  .nm__header-actions .nm__btn { flex: 1; text-align: center; }
  .nm__field-row { flex-direction: column; }
  .nm__field-row .nm__field { max-width: 100% !important; }
}

@media (max-width: 480px) {
  .nm__section { padding: 10px; border-radius: 8px; }
  .nm__section-title { font-size: 14px; }
  .nm__channel-card, .nm__smtp-card, .nm__log-card { padding: 10px; }
}
</style>
