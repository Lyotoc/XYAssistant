<script setup lang="ts">
import { computed, ref } from 'vue'
import { useOpportunity, type OpportunityMode } from './useOpportunity'
import IconSearch from '@/components/icons/IconSearch.vue'
import IconFire from '@/components/icons/IconFire.vue'
import IconStar from '@/components/icons/IconStar.vue'
import IconClose from '@/components/icons/IconClose.vue'
import IconSparkle from '@/components/icons/IconSparkle.vue'
import IconRefresh from '@/components/icons/IconRefresh.vue'
import IconUser from '@/components/icons/IconUser.vue'
import IconEmpty from '@/components/icons/IconEmpty.vue'
import WebsiteIcon from '@/components/icons/WebsiteIcon.vue'
import PublishDialog from '@/views/goods/components/PublishDialog.vue'

const {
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
} = useOpportunity()

const sortBy = ref<'relevance' | 'want' | 'price-asc' | 'price-desc'>('relevance')

const displayedItems = computed(() => {
  const items = [...list.value]
  if (sortBy.value === 'want') {
    return items.sort((a, b) => (b.wantCount ?? -1) - (a.wantCount ?? -1))
  }
  if (sortBy.value === 'price-asc') {
    return items.sort((a, b) => (a.price ?? Number.MAX_VALUE) - (b.price ?? Number.MAX_VALUE))
  }
  if (sortBy.value === 'price-desc') {
    return items.sort((a, b) => (b.price ?? -1) - (a.price ?? -1))
  }
  return items
})

const modes: Array<{ id: OpportunityMode; label: string }> = [
  { id: 'feed', label: '灵感推荐' },
  { id: 'keyword', label: '关键词调研' },
  { id: 'shop', label: '店铺拆解' }
]

const searchPlaceholder = computed(() =>
  mode.value === 'shop'
    ? '粘贴闲鱼个人主页链接或输入 userId'
    : '输入想调研的商品，例如：露营灯'
)

const formatPrice = (value: number | null | undefined) =>
  typeof value === 'number'
    ? new Intl.NumberFormat('zh-CN', { style: 'currency', currency: 'CNY' }).format(value)
    : '暂无价格'

const formatNumber = (value: number | null | undefined) =>
  typeof value === 'number' ? new Intl.NumberFormat('zh-CN').format(value) : '暂无'

const formatPercent = (value: number | null | undefined) =>
  typeof value === 'number' ? `${Math.round(value)}%` : '暂无'

const confidenceLabel = computed(() => {
  if (!evidence.value) return ''
  return { high: '高置信', medium: '中置信', low: '低置信' }[evidence.value.confidence]
})

const onModeChange = (nextMode: OpportunityMode) => {
  void switchMode(nextMode)
}
</script>

<template>
  <main class="radar">
    <header class="radar__hero">
      <div class="radar__heading">
        <span class="radar__title-icon"><IconFire aria-hidden="true" /></span>
        <div>
          <h1>商机发现</h1>
          <p>从推荐中发现线索，用真实样本验证市场判断。</p>
        </div>
      </div>
      <div class="radar__account">
        <label for="opportunity-account"><IconUser aria-hidden="true" /> 调研账号</label>
        <select id="opportunity-account" v-model="selectedAccountId">
          <option :value="undefined">自动选择有效账号</option>
          <option v-for="account in accounts" :key="account.id" :value="account.id">
            {{ account.accountNote || account.unb || '未命名账号' }}
          </option>
        </select>
      </div>
    </header>

    <nav class="radar__modes" aria-label="商机发现模式">
      <button
        v-for="item in modes"
        :key="item.id"
        type="button"
        :class="{ active: mode === item.id }"
        @click="onModeChange(item.id)"
      >
        <strong>{{ item.label }}</strong>
      </button>
    </nav>

    <section v-if="mode === 'feed'" class="radar__controls">
      <div class="radar__notice">
        <IconFire aria-hidden="true" />
        <span>内容来自当前账号的闲鱼首页推荐，仅作为选品灵感，不代表真实销量或全站趋势。</span>
      </div>
      <div class="radar__control-actions">
        <button type="button" class="radar__button radar__button--ghost" @click="loadChannels">
          {{ channelsLoaded ? '频道已载入' : '探索频道' }}
        </button>
        <button type="button" class="radar__button" :disabled="loading" @click="loadFeed(true)">
          <IconRefresh aria-hidden="true" /> 刷新推荐
        </button>
      </div>
    </section>

    <section v-else class="radar__controls radar__controls--search">
      <label class="radar__search">
        <span class="sr-only">{{ searchPlaceholder }}</span>
        <IconSearch aria-hidden="true" />
        <input
          v-model="query"
          name="opportunity-query"
          autocomplete="off"
          :type="mode === 'shop' ? 'url' : 'search'"
          :placeholder="`${searchPlaceholder}…`"
          @keyup.enter="search(1)"
        />
      </label>
      <div class="radar__search-actions">
        <button type="button" class="radar__button radar__button--signal" :disabled="loading" @click="search(1)">
          {{ loading ? '检索中…' : '开始调研' }}
        </button>
        <button
          v-if="mode === 'keyword'"
          type="button"
          class="radar__button radar__button--ghost"
          :disabled="suggestionLoading"
          @click="loadSuggestions(suggestions.length > 0)"
        >
          <IconSparkle aria-hidden="true" />
          {{ suggestions.length ? '换一批灵感' : '获取搜索灵感' }}
        </button>
      </div>
    </section>

    <section v-if="mode === 'feed' && channels.length" class="radar__chips" aria-label="推荐频道">
      <button type="button" :class="{ active: !activeChannel }" @click="chooseChannel('')">主推荐</button>
      <button
        v-for="channel in channels"
        :key="channel.id"
        type="button"
        :class="{ active: activeChannel === channel.id }"
        :title="channel.subtitle || channel.label"
        @click="chooseChannel(channel.id)"
      >
        {{ channel.label }}
      </button>
    </section>

    <section v-if="mode === 'keyword' && suggestions.length" class="radar__chips radar__chips--ideas" aria-label="搜索灵感">
      <span>猜你想搜</span>
      <button
        v-for="suggestion in suggestions"
        :key="suggestion.keyword"
        type="button"
        @click="useSuggestion(suggestion.keyword)"
      >
        {{ suggestion.keyword }}
      </button>
    </section>

    <section class="radar__summary" aria-live="polite">
      <div>
        <small>{{ mode === 'feed' ? '本批线索' : '闲鱼结果' }}</small>
        <strong>{{ formatNumber(mode === 'feed' ? list.length : totalCount) }}</strong>
      </div>
      <div>
        <small>本批想要中位数</small>
        <strong>{{ formatNumber(currentWantMedian) }}</strong>
      </div>
      <div>
        <small>本批已收藏</small>
        <strong>{{ collectedCount }}</strong>
      </div>
      <div class="radar__summary-note">
        <span v-if="feedMeta?.stale" class="radar__status radar__status--warn">历史缓存</span>
        <span v-else-if="feedMeta?.cached" class="radar__status">缓存命中</span>
        <span v-else class="radar__status radar__status--live">实时结果</span>
        <span v-if="feedMeta?.fetchedAt">更新于 {{ feedMeta.fetchedAt }}</span>
        <span v-else>排序仅作用于当前结果批次</span>
      </div>
      <label class="radar__sort">
        <span>当前批次排序</span>
        <select v-model="sortBy">
          <option value="relevance">推荐顺序</option>
          <option value="want">想要数从高到低</option>
          <option value="price-asc">价格从低到高</option>
          <option value="price-desc">价格从高到低</option>
        </select>
      </label>
    </section>

    <div class="radar__workspace">
      <section class="radar__results" aria-label="商机线索列表">
        <div v-if="loading" class="radar__loading" aria-live="polite">
          <span></span>
          <p>{{ mode === 'feed' ? '正在校准推荐信号…' : '正在检索闲鱼样本…' }}</p>
        </div>

        <div v-else-if="displayedItems.length" class="radar__grid">
          <article
            v-for="item in displayedItems"
            :key="item.itemId"
            :class="['signal-card', { selected: selectedItemId === item.itemId }]"
            tabindex="0"
            :aria-label="`查看线索详情：${item.title}`"
            @click="selectItem(item.itemId)"
            @keydown.enter="selectItem(item.itemId)"
            @keydown.space.prevent="selectItem(item.itemId)"
          >
            <div class="signal-card__media">
              <img
                v-if="item.imageUrl"
                :src="item.imageUrl"
                :alt="item.title"
                width="320"
                height="240"
                loading="lazy"
              />
              <div v-else class="signal-card__placeholder" aria-hidden="true">NO IMAGE</div>
              <span class="signal-card__source">{{ item.sourceType === 'feed' ? '推荐线索' : item.sourceType === 'shop' ? '店铺样本' : '搜索样本' }}</span>
              <button
                type="button"
                class="signal-card__collect"
                :class="{ active: collectedIds.has(item.itemId) }"
                :aria-label="collectedIds.has(item.itemId) ? '取消收藏' : '收藏商品'"
                @click.stop="toggleCollect(item.itemId)"
              >
                <IconStar aria-hidden="true" />
              </button>
            </div>
            <div class="signal-card__body">
              <h2 class="signal-card__title">
                {{ item.title }}
              </h2>
              <div class="signal-card__price">
                <strong>{{ formatPrice(item.price) }}</strong>
                <del v-if="item.originalPrice && item.price && item.originalPrice > item.price">
                  {{ formatPrice(item.originalPrice) }}
                </del>
              </div>
              <dl>
                <div><dt>想要</dt><dd>{{ formatNumber(item.wantCount) }}</dd></div>
                <div><dt>城市</dt><dd>{{ item.city || '暂无' }}</dd></div>
                <div><dt>卖家</dt><dd>{{ item.sellerNick || '暂无' }}</dd></div>
              </dl>
            </div>
          </article>
        </div>

        <div v-else class="radar__empty">
          <IconEmpty aria-hidden="true" />
          <h2>{{ mode === 'feed' ? '暂时没有推荐线索' : '等待一次有效检索' }}</h2>
          <p>{{ mode === 'feed' ? '刷新推荐，或切换到关键词调研。' : '输入具体商品词，结果会在这里形成可验证的样本。' }}</p>
        </div>

        <nav v-if="mode !== 'feed' && list.length" class="radar__pagination" aria-label="搜索结果分页">
          <button type="button" :disabled="currentPage <= 1 || loading" @click="search(currentPage - 1)">上一页</button>
          <span>第 {{ currentPage }} / {{ totalPage }} 页</span>
          <button type="button" :disabled="!hasNextPage || loading" @click="search(currentPage + 1)">下一页</button>
        </nav>
      </section>

      <aside v-if="selected" class="radar__detail" aria-label="商品证据详情">
        <header>
          <div>
            <strong>线索详情</strong>
            <small>商品信息与市场证据</small>
          </div>
          <button type="button" aria-label="关闭详情" @click="selectedItemId = null"><IconClose aria-hidden="true" /></button>
        </header>

        <div class="radar__detail-scroll">
          <img
            v-if="selected.imageUrl"
            :src="selected.imageUrl"
            :alt="selected.title"
            width="480"
            height="360"
          />
          <section class="radar__detail-summary">
            <h2>{{ selected.title }}</h2>
            <div class="radar__detail-summary-row">
              <div class="radar__detail-price">{{ formatPrice(selected.price) }}</div>
              <div class="radar__detail-links">
                <a v-if="selected.sourceUrl" :href="selected.sourceUrl" target="_blank" rel="noopener noreferrer" class="radar__source-link">
                  查看原商品 ↗
                </a>
                <a
                  v-if="shopAnalysisUrl"
                  :href="shopAnalysisUrl"
                  target="_blank"
                  rel="noopener noreferrer"
                  class="radar__source-link radar__source-link--shop"
                >
                  店铺拆解 ↗
                </a>
              </div>
            </div>
          </section>
          <dl class="radar__facts">
            <div><dt>想要</dt><dd>{{ formatNumber(selected.wantCount) }}</dd></div>
            <div><dt>浏览</dt><dd>{{ formatNumber(selected.viewCount) }}</dd></div>
            <div><dt>商品成交</dt><dd>{{ formatNumber(selected.soldCount) }}</dd></div>
            <div><dt>卖家成交</dt><dd>{{ formatNumber(selected.sellerSoldCount) }}</dd></div>
            <div><dt>卖家商品</dt><dd>{{ formatNumber(selected.sellerItemCount) }}</dd></div>
            <div><dt>城市</dt><dd>{{ selected.city || '暂无数据' }}</dd></div>
            <div><dt>卖家</dt><dd>{{ selected.sellerNick || '暂无数据' }}</dd></div>
            <div><dt>类目 ID</dt><dd>{{ selected.categoryId || '暂无数据' }}</dd></div>
            <div class="radar__fact-user">
              <dt>卖家 userId</dt>
              <dd>
                <code v-if="selected.sellerId">{{ selected.sellerId }}</code>
                <span v-else>{{ detailLoading ? '正在获取…' : '接口未返回' }}</span>
              </dd>
            </div>
          </dl>

          <section class="evidence">
            <div class="evidence__heading">
              <div><IconSparkle aria-hidden="true" /><strong>市场证据</strong></div>
              <span v-if="evidence" :class="`evidence__confidence evidence__confidence--${evidence.confidence}`">{{ confidenceLabel }}</span>
            </div>
            <label>
              <span>调研关键词</span>
              <input v-model="researchKeyword" name="research-keyword" autocomplete="off" placeholder="输入用于寻找竞品的关键词…" />
            </label>
            <button type="button" class="radar__button radar__button--signal evidence__run" :disabled="evidenceLoading || !researchKeyword.trim()" @click="analyzeSelected">
              {{ evidenceLoading ? '采样分析中…' : '采集最多 30 个竞品样本' }}
            </button>

            <div v-if="evidence" class="evidence__result" aria-live="polite">
              <p>{{ evidence.aiSummary }}</p>
              <div v-if="evidence.partial" class="evidence__warning">部分请求失败，以下结果基于已取得样本。</div>
              <div class="evidence__sample">
                <div><small>有效样本</small><strong>{{ evidence.sampleCount }}</strong></div>
                <div><small>搜索供给</small><strong>{{ formatNumber(evidence.totalCount) }}</strong></div>
                <div><small>当前价格分位</small><strong>{{ formatPercent(evidence.currentPricePercentile) }}</strong></div>
              </div>
              <div class="evidence__range">
                <div><small>最低</small><strong>{{ formatPrice(evidence.minPrice) }}</strong></div>
                <div><small>P25</small><strong>{{ formatPrice(evidence.priceP25) }}</strong></div>
                <div class="focus"><small>中位数</small><strong>{{ formatPrice(evidence.priceMedian) }}</strong></div>
                <div><small>P75</small><strong>{{ formatPrice(evidence.priceP75) }}</strong></div>
                <div><small>最高</small><strong>{{ formatPrice(evidence.maxPrice) }}</strong></div>
              </div>
              <div class="evidence__want">
                想要数中位数 <strong>{{ formatNumber(evidence.wantMedian) }}</strong>
                <span>·</span>
                P75 <strong>{{ formatNumber(evidence.wantP75) }}</strong>
              </div>
              <small class="evidence__time">分析时间 {{ evidence.analyzedAt }}</small>
            </div>
          </section>
        </div>

        <footer>
          <div class="radar__publish-accounts">
            <span>发布账号</span>
            <label v-for="account in accounts" :key="account.id">
              <input
                type="checkbox"
                :checked="publishTargetAccountIds.includes(account.id)"
                @change="togglePublishTarget(account.id)"
              />
              {{ account.accountNote || account.unb || '未命名账号' }}
            </label>
          </div>
          <button type="button" class="radar__button radar__button--publish" @click="openPublish">
            <WebsiteIcon name="publish" aria-hidden="true" /> 发布到闲鱼
          </button>
        </footer>
      </aside>
    </div>

    <PublishDialog
      v-model="showPublishDialog"
      :account-id="currentAccountId"
      :prefill="publishPrefill"
      :default-target-account-ids="publishTargetAccountIds"
    />
  </main>
</template>

<style scoped src="./opportunity.css"></style>
