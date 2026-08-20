<script setup lang="ts">
/**
 * 导航菜单组件 - 电脑端侧边栏和手机端抽屉共用
 */
import type { Component } from 'vue'
import WebsiteIcon from '@/components/icons/WebsiteIcon.vue'
import type { WebsiteIconName } from '@/components/icons/websiteIconAssets'
import IconCheck from '@/components/icons/IconCheck.vue'
import IconKey from '@/components/icons/IconKey.vue'
import IconPackage from '@/components/icons/IconPackage.vue'
import IconStar from '@/components/icons/IconStar.vue'
import IconTruck from '@/components/icons/IconTruck.vue'

type NavEntry =
  | { type: 'item'; to: string; label: string; websiteIcon: WebsiteIconName; icon?: never }
  | { type: 'item'; to: string; label: string; icon: Component; websiteIcon?: never }
  | { type: 'divider'; label: string }

const navEntries: NavEntry[] = [
  { type: 'item', to: '/dashboard', label: '面板', websiteIcon: 'home' },
  { type: 'item', to: '/accounts', label: '闲鱼账号', websiteIcon: 'profile' },
  { type: 'item', to: '/connection', label: '连接管理', websiteIcon: 'security' },
  { type: 'item', to: '/goods', label: '商品管理', websiteIcon: 'category' },
  { type: 'item', to: '/messages', label: '消息管理', websiteIcon: 'messages' },
  { type: 'item', to: '/opportunity-discovery', label: '商机发现', websiteIcon: 'discover' },
  { type: 'item', to: '/monitor', label: '商品监控', websiteIcon: 'search' },
  { type: 'divider', label: '自动化' },
  { type: 'item', to: '/kami-config', label: '卡密仓库', icon: IconKey },
  { type: 'item', to: '/auto-delivery', label: '自动发货', icon: IconTruck },
  { type: 'item', to: '/orders', label: '发货记录', icon: IconPackage },
  { type: 'item', to: '/auto-reply', label: '自动回复', websiteIcon: 'customer-service' },
  { type: 'item', to: '/rate', label: '自动评价', icon: IconStar },
  { type: 'divider', label: '系统' },
  { type: 'item', to: '/notifications', label: '通知管理', websiteIcon: 'notifications' },
  { type: 'item', to: '/tasks', label: '任务管理', icon: IconCheck },
  { type: 'item', to: '/operation-log', label: '操作日志', websiteIcon: 'rules' },
  { type: 'item', to: '/settings', label: '系统设置', websiteIcon: 'settings' }
]

const emit = defineEmits<{
  select: [index: string]
}>()

const onSelect = (index: string) => {
  emit('select', index)
}
</script>

<template>
  <nav class="nav-menu">
    <template v-for="(entry, index) in navEntries" :key="entry.type === 'item' ? entry.to : `divider-${index}`">
      <div v-if="entry.type === 'divider'" class="nav-menu-divider">
        <span class="nav-menu-divider-text">{{ entry.label }}</span>
      </div>
      <router-link
        v-else
        :to="entry.to"
        class="nav-menu-item"
        active-class="nav-menu-item--active"
        @click="onSelect(entry.to)"
      >
        <WebsiteIcon v-if="entry.websiteIcon" :name="entry.websiteIcon" class="nav-menu-item__icon" />
        <component :is="entry.icon" v-else class="nav-menu-item__icon nav-menu-item__icon--line" />
        <span>{{ entry.label }}</span>
      </router-link>
    </template>
  </nav>
</template>

<style scoped>
.nav-menu {
  border-right: none;
  background: transparent;
  display: flex;
  flex-direction: column;
}

.nav-menu-item {
  display: flex;
  align-items: center;
  margin: 1px 16px;
  border-radius: 10px;
  color: var(--apple-text2);
  transition: all 0.2s;
  text-decoration: none;
  height: 40px;
  line-height: 40px;
  padding: 0 12px;
  font-size: 14px;
}

.nav-menu-item__icon {
  width: 24px;
  height: 24px;
  margin-right: 10px;
  flex-shrink: 0;
}

.nav-menu-item__icon--line {
  width: 19px;
  height: 19px;
  margin-right: 15px;
}

.nav-menu-item:hover {
  background: rgba(255,255,255,0.62);
  backdrop-filter: blur(16px) saturate(1.6);
  -webkit-backdrop-filter: blur(16px) saturate(1.6);
  color: var(--apple-text);
}

.nav-menu-item--active {
  background: var(--accent-soft) !important;
  backdrop-filter: blur(20px);
  -webkit-backdrop-filter: blur(20px);
  color: var(--accent-strong);
  box-shadow: inset 0 0 0 1px var(--accent-border), 0 5px 18px rgba(184, 104, 0, 0.08);
  font-weight: 600;
}

.nav-menu-divider {
  display: flex;
  align-items: center;
  margin: 8px 16px 4px;
}

.nav-menu-divider::before,
.nav-menu-divider::after {
  content: '';
  flex: 1;
  height: 0.5px;
  background: var(--apple-sep);
}

.nav-menu-divider-text {
  padding: 0 8px;
  font-size: 12px;
  color: var(--apple-text2);
  white-space: nowrap;
}
</style>
