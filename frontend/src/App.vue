<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchCitySummary, fetchStats } from './api'
import MapPanel from './components/MapPanel.vue'
import DataExplorer from './components/DataExplorer.vue'
import CityFacilities from './components/CityFacilities.vue'
import HousingPanel from './components/HousingPanel.vue'
import AdminPanel from './components/AdminPanel.vue'
import FeedbackDialog from './components/FeedbackDialog.vue'
import AiAssistant from './components/AiAssistant.vue'

const allowedViews = ['map', 'list', 'city', 'admin']
const initialParams = new URLSearchParams(window.location.search)
const rawView = initialParams.get('view')
const initialView = rawView === 'facilities' || rawView === 'housing'
  ? 'city'
  : (allowedViews.includes(rawView) ? rawView : 'map')
const activeView = ref(initialView)
const cityTab = ref(
  rawView === 'housing' || initialParams.get('tab') === 'housing' ? 'housing' : 'facilities'
)
const loading = ref(false)
const stats = ref({
  bankCount: 0,
  communityCount: 0,
  pendingFeedbackCount: 0,
  pendingTaskCount: 0,
  bankTypeDistribution: {},
  priceDistribution: []
})
const feedbackVisible = ref(false)
const feedbackTarget = ref(null)
const assistantFocus = ref(null)
const facilityFocus = ref(null)
const queryContext = ref(null)
const cityQueryContext = ref(null)
const mapFocusRecords = ref(null)
const adminInitialTab = ref('feedback')
const facilityTotal = ref(0)

const navigation = [
  { key: 'map', label: '地图浏览', icon: '◎' },
  { key: 'list', label: '查询工作台', icon: '☷' },
  { key: 'city', label: '城市数据', icon: '⌂' },
  { key: 'admin', label: '审核与任务', icon: '✓' }
]

const amapConfigured = computed(() => Boolean(import.meta.env.VITE_AMAP_KEY))
const dataTotal = computed(() => stats.value.bankCount + stats.value.communityCount)

function openFeedback(target) {
  feedbackTarget.value = target
  feedbackVisible.value = true
}

function focusAssistantRecords(records) {
  if (!records?.length) return
  assistantFocus.value = null
  activeView.value = 'map'
  nextTick(() => {
    assistantFocus.value = { ...records[0] }
    window.scrollTo({ top: 0, behavior: 'smooth' })
  })
}

function openFeedbackAtLocation(location) {
  feedbackTarget.value = {
    kind: 'community',
    targetType: 2,
    name: '地图中心选点',
    lng: Number(location.lng),
    lat: Number(location.lat),
    isNew: true
  }
  feedbackVisible.value = true
}

function openFacilities(record) {
  if (!record?.id) return
  selectView('list')
  nextTick(() => {
    facilityFocus.value = { ...record, _ts: Date.now() }
  })
}

function openQuery(context) {
  if (!context) return
  selectView('list')
  nextTick(() => {
    queryContext.value = { ...context, _ts: Date.now() }
  })
}

function openCityQuery(context) {
  if (!context?.facilityType) return
  cityTab.value = 'facilities'
  selectView('city')
  nextTick(() => {
    cityQueryContext.value = { ...context, _ts: Date.now() }
  })
}

function openAdminQuality() {
  adminInitialTab.value = 'quality'
  selectView('admin')
}

function showRecordsOnMap(payload) {
  if (!payload?.records?.length) return
  selectView('map')
  nextTick(() => {
    mapFocusRecords.value = { ...payload, _ts: Date.now() }
  })
}

function handleFeedbackSubmitted() {
  refreshAll()
}

async function refreshAll() {
  loading.value = true
  try {
    stats.value = await fetchStats()
  } catch (error) {
    ElMessage.error(error.message)
  }
  try {
    const city = await fetchCitySummary()
    facilityTotal.value = (city?.facilities || []).reduce(
      (sum, item) => sum + Number(item.total || 0),
      0
    )
  } catch (error) {
    facilityTotal.value = 0
  } finally {
    loading.value = false
  }
}

function selectView(key) {
  activeView.value = key
  const url = new URL(window.location.href)
  if (key === 'map') {
    url.searchParams.delete('view')
    url.searchParams.delete('tab')
  } else if (key === 'city') {
    url.searchParams.set('view', 'city')
    url.searchParams.set('tab', cityTab.value)
  } else {
    url.searchParams.set('view', key)
    url.searchParams.delete('tab')
  }
  window.history.pushState({}, '', url)
}

function selectCityTab(tab) {
  cityTab.value = tab
  const url = new URL(window.location.href)
  url.searchParams.set('view', 'city')
  url.searchParams.set('tab', tab)
  window.history.pushState({}, '', url)
}

function handlePopState() {
  const params = new URLSearchParams(window.location.search)
  const raw = params.get('view')
  const view = raw === 'facilities' || raw === 'housing'
    ? 'city'
    : (allowedViews.includes(raw) ? raw : 'map')
  activeView.value = view
  if (view === 'city') {
    cityTab.value = raw === 'housing' || params.get('tab') === 'housing'
      ? 'housing'
      : 'facilities'
  }
}

onMounted(() => {
  window.addEventListener('popstate', handlePopState)
  refreshAll()
})

onBeforeUnmount(() => window.removeEventListener('popstate', handlePopState))
</script>

<template>
  <div class="app-shell">
    <header class="hero-header">
      <div class="brand-block">
        <div class="brand-mark">邻</div>
        <div>
          <div class="brand-title">邻域数据</div>
          <div class="brand-subtitle">银行·小区·城市配套 数据采集与查询平台</div>
        </div>
      </div>
      <div class="header-meta">
        <span v-if="loading" class="header-loading">数据刷新中…</span>
        <span class="status-dot"></span>
        <span>服务在线</span>
        <el-tooltip
          :content="amapConfigured ? '高德地图已配置' : '未配置 VITE_AMAP_KEY，当前显示示意地图'"
          placement="bottom"
        >
          <span :class="['config-pill', { warning: !amapConfigured }]">
            {{ amapConfigured ? '高德地图' : '示意地图' }}
          </span>
        </el-tooltip>
      </div>
    </header>

    <main class="main-shell">
      <section class="overview-row">
        <div class="overview-copy">
          <div class="eyebrow">PUBLIC POI INTELLIGENCE</div>
          <h1>让周边公共服务<br />更清晰、更及时</h1>
          <p>汇集公开银行网点、住宅小区与城市配套信息，支持地图探索、组合筛选和用户纠错，形成持续更新的数据闭环。</p>
          <p class="data-scope-note">统计为累计入库数据，当前以深圳数据为主；平台按城市隔离数据，可扩展接入其他城市。</p>
          <div class="hero-actions">
            <el-button type="primary" size="large" @click="selectView('map')">开始探索</el-button>
            <el-button size="large" plain @click="openFeedback(null)">补充数据</el-button>
          </div>
        </div>
        <div class="stats-grid">
          <article class="stat-card accent">
            <span class="stat-label">当前入库 POI</span>
            <strong>{{ dataTotal.toLocaleString() }}</strong>
            <small>累计抓取 · 银行 {{ stats.bankCount }} · 小区 {{ stats.communityCount }}</small>
          </article>
          <article class="stat-card">
            <span class="stat-label">城市配套设施</span>
            <strong>{{ facilityTotal.toLocaleString() }}</strong>
            <small>公交 · 停车 · 社康 · 学校 · 医疗</small>
          </article>
          <article class="stat-card">
            <span class="stat-label">待审核反馈</span>
            <strong>{{ stats.pendingFeedbackCount }}</strong>
            <small>用户参与数据质量治理</small>
          </article>
          <article class="stat-card deep">
            <span class="stat-label">待执行任务</span>
            <strong>{{ stats.pendingTaskCount }}</strong>
            <small>审核通过后自动生成</small>
          </article>
        </div>
      </section>

      <nav class="view-tabs" aria-label="主导航">
        <button
          v-for="item in navigation"
          :key="item.key"
          :class="{ active: activeView === item.key }"
          type="button"
          @click="selectView(item.key)"
        >
          <span>{{ item.icon }}</span>
          {{ item.label }}
        </button>
      </nav>

      <section class="workspace">
        <MapPanel
          v-if="activeView === 'map'"
          :stats="stats"
          :focus-record="assistantFocus"
          :query-focus="mapFocusRecords"
          @feedback="openFeedback"
          @pick-location="openFeedbackAtLocation"
          @open-query="openQuery"
          @data-changed="refreshAll"
        />
        <DataExplorer
          v-else-if="activeView === 'list'"
          :stats="stats"
          :facility-target="facilityFocus"
          :query-context="queryContext"
          @feedback="openFeedback"
          @show-on-map="showRecordsOnMap"
        />
        <div v-else-if="activeView === 'city'" class="city-workbench">
          <div class="city-workbench-switch">
            <button
              :class="{ active: cityTab === 'facilities' }"
              type="button"
              @click="selectCityTab('facilities')"
            >
              城市配套
            </button>
            <button
              :class="{ active: cityTab === 'housing' }"
              type="button"
              @click="selectCityTab('housing')"
            >
              住房与租赁
            </button>
          </div>
          <CityFacilities
            v-if="cityTab === 'facilities'"
            :query-context="cityQueryContext"
            @show-on-map="showRecordsOnMap"
            @open-admin-quality="openAdminQuality"
          />
          <HousingPanel v-else />
        </div>
        <AdminPanel v-else :initial-tab="adminInitialTab" @data-changed="refreshAll" />
      </section>
    </main>

    <footer class="page-footer">
      <span>数据来自公开地图服务和用户反馈，请遵守数据来源的使用条款。</span>
      <span>POI System · {{ new Date().getFullYear() }}</span>
    </footer>

    <AiAssistant
      @focus-records="focusAssistantRecords"
      @open-facilities="openFacilities"
      @open-query="openQuery"
      @open-city-query="openCityQuery"
      @show-on-map="showRecordsOnMap"
      @feedback="openFeedback"
    />

    <FeedbackDialog
      v-model="feedbackVisible"
      :target="feedbackTarget"
      @submitted="handleFeedbackSubmitted"
    />
  </div>
</template>

