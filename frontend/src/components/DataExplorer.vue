<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import {
  aiSearch,
  fetchAiStatus,
  fetchBankDensity,
  fetchBanks,
  fetchCommunities,
  fetchCommunityFacilities,
  fetchCompleteness,
  fetchNearbyBanks,
  fetchNearbyCommunities
} from '../api'

const props = defineProps({
  stats: {
    type: Object,
    required: true
  },
  facilityTarget: {
    type: Object,
    default: null
  },
  queryContext: {
    type: Object,
    default: null
  }
})
const emit = defineEmits(['feedback', 'show-on-map'])

const mode = ref('banks')
const recordsMode = ref('banks')
const loading = ref(false)
const records = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(12)
const nearbyVisible = ref(false)
const nearbyLoading = ref(false)
const nearbyTitle = ref('')
const nearbyBanks = ref([])
const nearbyCommunity = ref(null)
const nearbyServiceType = ref('')
const bankDensity = ref([])
const completeness = ref(null)
const nearbyCommunitiesVisible = ref(false)
const nearbyCommunitiesLoading = ref(false)
const nearbyCommunitiesTitle = ref('')
const nearbyCommunities = ref([])
const facilitiesVisible = ref(false)
const facilitiesLoading = ref(false)
const facilityCommunity = ref(null)
const facilityGroups = ref([])
const facilityActiveType = ref('')
const facilityFallbackType = ref('')
const facilityRadius = ref(1000)
const facilityNearbyGroups = computed(() =>
  facilityGroups.value.filter((group) => !group.fallback)
)
const facilityFallbackGroups = computed(() =>
  facilityGroups.value.filter((group) => group.fallback)
)
const aiPrompt = ref('')
const aiLoading = ref(false)
const aiVisible = ref(false)
const aiResult = ref(null)
const aiStatus = ref({ configured: false, mode: 'RULE_FALLBACK' })

const bankFilters = reactive({
  keyword: '',
  serviceType: '',
  sort: 'updated',
  minLng: undefined,
  maxLng: undefined,
  minLat: undefined,
  maxLat: undefined
})
const communityFilters = reactive({
  keyword: '',
  minPrice: undefined,
  maxPrice: undefined,
  buildYearFrom: undefined,
  buildYearTo: undefined,
  sort: 'updated',
  minLng: undefined,
  maxLng: undefined,
  minLat: undefined,
  maxLat: undefined
})

const bankTypes = computed(() => Object.keys(props.stats.bankTypeDistribution || {}))
const activeBounds = computed(() => {
  const filters = mode.value === 'banks' ? bankFilters : communityFilters
  if (filters.minLng == null || filters.maxLng == null
      || filters.minLat == null || filters.maxLat == null) {
    return null
  }
  return {
    minLng: Number(filters.minLng),
    maxLng: Number(filters.maxLng),
    minLat: Number(filters.minLat),
    maxLat: Number(filters.maxLat)
  }
})
const activeFilterCount = computed(() => {
  const source = mode.value === 'banks' ? bankFilters : communityFilters
  return Object.values(source).filter((value) => value !== '' && value !== undefined && value !== 'updated').length
})
const bankTypeRows = computed(() => {
  const rows = Object.entries(props.stats.bankTypeDistribution || {}).map(([name, total]) => ({
    name,
    total
  }))
  const max = Math.max(1, ...rows.map((item) => item.total))
  return rows.map((item) => ({ ...item, width: `${(item.total / max) * 100}%` }))
})
const priceRows = computed(() => {
  const rows = (props.stats.priceDistribution || []).map((item) => ({
    name: item.price_range || item.priceRange || '未分组',
    total: Number(item.total || 0)
  }))
  const max = Math.max(1, ...rows.map((item) => item.total))
  return rows.map((item) => ({ ...item, width: `${(item.total / max) * 100}%` }))
})
const priceSampleCount = computed(() => priceRows.value.reduce((sum, row) => sum + row.total, 0))
const densityRows = computed(() => {
  const rows = (bankDensity.value || []).slice(0, 8).map((item) => ({
    name: `${Number(item.lng || 0).toFixed(2)}, ${Number(item.lat || 0).toFixed(2)}`,
    total: Number(item.total || 0)
  }))
  const max = Math.max(1, ...rows.map((item) => item.total))
  return rows.map((item) => ({ ...item, width: `${(item.total / max) * 100}%` }))
})
const completenessRows = computed(() => {
  if (!completeness.value) return []
  const keys = ['phone', 'open_time', 'avg_price', 'build_year', 'property_company', 'rent_unit_price', 'district', 'street']
  const rows = []
  for (const [table, label] of [['bank', '银行'], ['community', '小区'], ['rentReference', '官方租赁']]) {
    for (const field of completeness.value[table]?.fields || []) {
      if (!keys.includes(field.key)) continue
      rows.push({
        name: `${label} · ${field.label}`,
        percent: Number(field.percent || 0),
        present: field.present,
        total: field.total
      })
    }
  }
  return rows
})

function resetPageAndLoad() {
  page.value = 1
  loadData()
}

function resetFilters() {
  if (mode.value === 'banks') {
    Object.assign(bankFilters, {
      keyword: '', serviceType: '', sort: 'updated',
      minLng: undefined, maxLng: undefined, minLat: undefined, maxLat: undefined
    })
  } else {
    Object.assign(communityFilters, {
      keyword: '',
      minPrice: undefined,
      maxPrice: undefined,
      buildYearFrom: undefined,
      buildYearTo: undefined,
      sort: 'updated',
      minLng: undefined, maxLng: undefined, minLat: undefined, maxLat: undefined
    })
  }
  resetPageAndLoad()
}

function clearBounds() {
  const filters = mode.value === 'banks' ? bankFilters : communityFilters
  filters.minLng = undefined
  filters.maxLng = undefined
  filters.minLat = undefined
  filters.maxLat = undefined
  resetPageAndLoad()
}

function showOnMap() {
  if (!records.value.length) {
    ElMessage.info('当前页没有可上图的记录')
    return
  }
  emit('show-on-map', {
    records: records.value,
    mode: recordsMode.value
  })
}

async function loadData() {
  const requestedMode = mode.value
  loading.value = true
  records.value = []
  total.value = 0
  try {
    if (requestedMode === 'banks') {
      const result = await fetchBanks({
        ...bankFilters,
        centerLng: 114.06,
        centerLat: 22.54,
        page: page.value,
        size: size.value
      })
      if (mode.value !== requestedMode) return
      records.value = result.records
      recordsMode.value = requestedMode
      total.value = result.total
    } else {
      const result = await fetchCommunities({
        ...communityFilters,
        centerLng: 114.06,
        centerLat: 22.54,
        page: page.value,
        size: size.value
      })
      if (mode.value !== requestedMode) return
      records.value = result.records
      recordsMode.value = requestedMode
      total.value = result.total
    }
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    if (mode.value === requestedMode) {
      loading.value = false
    }
  }
}

function openFeedback(row) {
  const kind = row.kind || (row.targetType === 2 ? 'community' : row.targetType === 1 ? 'bank' : (recordsMode.value === 'banks' ? 'bank' : 'community'))
  emit('feedback', {
    ...row,
    kind,
    targetType: row.targetType || (kind === 'bank' ? 1 : 2)
  })
}

async function showNearby(row, serviceType = '') {
  nearbyCommunity.value = row
  nearbyServiceType.value = serviceType
  nearbyVisible.value = true
  await loadNearbyBanks()
}

async function loadNearbyBanks() {
  if (!nearbyCommunity.value) return
  nearbyLoading.value = true
  const isAtm = nearbyServiceType.value === 'ATM'
  nearbyTitle.value = `距离「${nearbyCommunity.value.name}」1 公里内的${isAtm ? ' ATM' : '银行'}`
  nearbyBanks.value = []
  try {
    nearbyBanks.value = await fetchNearbyBanks(
      nearbyCommunity.value.id, 1000, nearbyServiceType.value)
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    nearbyLoading.value = false
  }
}

function switchNearbyType(serviceType) {
  nearbyServiceType.value = serviceType
  loadNearbyBanks()
}

async function showNearbyCommunities(row) {
  nearbyCommunitiesVisible.value = true
  nearbyCommunitiesLoading.value = true
  nearbyCommunitiesTitle.value = `距离「${row.name}」1 公里内的小区`
  nearbyCommunities.value = []
  try {
    nearbyCommunities.value = await fetchNearbyCommunities(row.id, 1000)
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    nearbyCommunitiesLoading.value = false
  }
}

async function showFacilities(row) {
  facilityCommunity.value = row
  facilitiesVisible.value = true
  facilitiesLoading.value = true
  facilityGroups.value = []
  facilityActiveType.value = ''
  facilityFallbackType.value = ''
  try {
    const result = await fetchCommunityFacilities(row.id, facilityRadius.value)
    const groups = (result?.groups || []).filter(
      (group) => group.count > 0 && (group.items || []).length > 0
    )
    facilityGroups.value = groups
    facilityActiveType.value = groups.find((group) => !group.fallback)?.type || ''
    facilityFallbackType.value = groups.find((group) => group.fallback)?.type || ''
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    facilitiesLoading.value = false
  }
}

async function reloadFacilities(radius) {
  facilityRadius.value = radius
  if (facilityCommunity.value) {
    await showFacilities(facilityCommunity.value)
  }
}

async function runAiSearch() {
  if (!aiPrompt.value.trim()) {
    ElMessage.warning('请输入自然语言查询条件')
    return
  }
  aiLoading.value = true
  try {
    aiResult.value = await aiSearch(aiPrompt.value.trim())
    aiVisible.value = true
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    aiLoading.value = false
  }
}

function changePage(nextPage) {
  page.value = nextPage
  loadData()
}

function formatPrice(value) {
  return value ? `${Math.round(value / 10000)} 万/㎡` : '暂未收录'
}

function rentTierLabel(row) {
  if (Number(row.rentHighRise) > 0) return '高层'
  if (Number(row.rentMultiStorey) > 0) return '多层'
  if (Number(row.rentLowDensity) > 0) return '低密度'
  return ''
}

function formatRentReference(row) {
  if (!row.rentUnitPrice) return '待补录'
  const tier = rentTierLabel(row)
  return `${row.rentUnitPrice} 元/㎡/月${tier ? ` · ${tier}` : ''}`
}

watch(mode, () => {
  page.value = 1
  loadData()
})

watch(
  () => props.facilityTarget,
  (target) => {
    if (!target?.id) return
    mode.value = 'communities'
    showFacilities(target)
  },
  { deep: true }
)

watch(
  () => props.queryContext,
  (context) => {
    if (!context) return
    const entity = context.entity === 'bank' ? 'bank' : 'community'
    const targetMode = entity === 'bank' ? 'banks' : 'communities'
    const modeChanged = mode.value !== targetMode
    const bounds = context.bounds || {}
    if (entity === 'bank') {
      Object.assign(bankFilters, {
        keyword: context.keyword || '',
        serviceType: context.serviceType || '',
        sort: context.sort || 'updated',
        minLng: bounds.minLng,
        maxLng: bounds.maxLng,
        minLat: bounds.minLat,
        maxLat: bounds.maxLat
      })
    } else {
      Object.assign(communityFilters, {
        keyword: context.keyword || '',
        minPrice: context.minPrice,
        maxPrice: context.maxPrice,
        buildYearFrom: context.buildYearFrom,
        buildYearTo: context.buildYearTo,
        sort: context.sort || 'updated',
        minLng: bounds.minLng,
        maxLng: bounds.maxLng,
        minLat: bounds.minLat,
        maxLat: bounds.maxLat
      })
    }
    mode.value = targetMode
    page.value = 1
    if (!modeChanged) loadData()
  },
  { deep: true }
)

onMounted(() => {
  loadData()
  fetchAiStatus().then((result) => {
    aiStatus.value = result
  }).catch(() => {})
  fetchBankDensity().then((result) => {
    bankDensity.value = result || []
  }).catch(() => {})
  fetchCompleteness().then((result) => {
    completeness.value = result
  }).catch(() => {})
})
</script>

<template>
  <div class="explorer">
    <section class="explorer-main">
      <div class="explorer-heading">
        <div>
          <span class="section-kicker">QUERY WORKBENCH</span>
          <h2>多维查询工作台</h2>
          <p>把地图范围、AI 条件和结构化筛选放在同一个工作台；查询结果可一键上图，也可继续查看周边配套。</p>
        </div>
        <div class="entity-switch">
          <button :class="{ active: mode === 'banks' }" type="button" @click="mode = 'banks'">
            银行网点 <span>{{ stats.bankCount }}</span>
          </button>
          <button :class="{ active: mode === 'communities' }" type="button" @click="mode = 'communities'">
            住宅小区 <span>{{ stats.communityCount }}</span>
          </button>
        </div>
      </div>

      <div class="ai-query-bar">
        <div class="ai-query-mark">✦</div>
        <div class="ai-query-copy">
          <strong>自然语言查询</strong>
          <span>{{ aiStatus.configured ? `AI 模型 · ${aiStatus.model}` : '本地规则解析模式' }}</span>
        </div>
        <el-input
          v-model="aiPrompt"
          placeholder="例如：查找福田区 ATM 银行；或 9 万到 12 万、2010 年后的住宅小区"
          @keyup.enter="runAiSearch"
        />
        <el-button type="primary" :loading="aiLoading" @click="runAiSearch">智能检索</el-button>
      </div>

      <div v-if="mode === 'banks'" class="filter-bar">
        <el-input
          v-model="bankFilters.keyword"
          clearable
          placeholder="搜索银行名称或地址"
          @keyup.enter="resetPageAndLoad"
        >
          <template #prefix>⌕</template>
        </el-input>
        <el-select v-model="bankFilters.serviceType" clearable placeholder="服务类型">
          <el-option v-for="type in bankTypes" :key="type" :label="type" :value="type" />
        </el-select>
        <el-select v-model="bankFilters.sort">
          <el-option label="最近更新" value="updated" />
          <el-option label="名称排序" value="name" />
          <el-option label="最早收录" value="oldest" />
        </el-select>
        <el-button type="primary" @click="resetPageAndLoad">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </div>

      <div v-else class="filter-bar community-filter">
        <el-input
          v-model="communityFilters.keyword"
          clearable
          placeholder="搜索小区名称或地址"
          @keyup.enter="resetPageAndLoad"
        >
          <template #prefix>⌕</template>
        </el-input>
        <el-input-number
          v-model="communityFilters.minPrice"
          :min="0"
          :step="10000"
          controls-position="right"
          placeholder="最低均价"
        />
        <el-input-number
          v-model="communityFilters.maxPrice"
          :min="0"
          :step="10000"
          controls-position="right"
          placeholder="最高均价"
        />
        <el-select v-model="communityFilters.buildYearFrom" clearable placeholder="起始年代">
          <el-option v-for="year in [1990, 2000, 2010, 2015, 2020]" :key="year" :label="`${year}年后`" :value="year" />
        </el-select>
        <el-select v-model="communityFilters.sort">
          <el-option label="最近更新" value="updated" />
          <el-option label="均价从低到高" value="priceAsc" />
          <el-option label="均价从高到低" value="priceDesc" />
          <el-option label="建成年份" value="yearDesc" />
        </el-select>
        <el-button type="primary" @click="resetPageAndLoad">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </div>

      <div class="result-meta">
        <span>共找到 <strong>{{ total }}</strong> 条结果</span>
        <span v-if="activeFilterCount">已应用 {{ activeFilterCount }} 个筛选条件</span>
      </div>

      <div class="query-scope-row">
        <span v-if="activeBounds" class="query-scope-chip">
          当前地图范围
          <small>
            {{ activeBounds.minLng.toFixed(3) }}, {{ activeBounds.minLat.toFixed(3) }}
            –
            {{ activeBounds.maxLng.toFixed(3) }}, {{ activeBounds.maxLat.toFixed(3) }}
          </small>
          <button type="button" @click="clearBounds">清除范围</button>
        </span>
        <el-button size="small" plain type="primary" :disabled="!records.length" @click="showOnMap">
          结果上图
        </el-button>
      </div>

      <div v-loading="loading" class="data-table-wrap">
        <el-table
          v-if="mode === 'banks'"
          :data="records"
          row-key="id"
          stripe
          class="data-table"
          empty-text="没有符合条件的银行网点"
        >
          <el-table-column label="网点" min-width="230">
            <template #default="{ row }">
              <div class="table-entity">
                <span class="table-icon bank">银</span>
                <div>
                  <strong>{{ row.name }}</strong>
                  <small>{{ row.address }}</small>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column prop="serviceType" label="服务类型" width="130">
            <template #default="{ row }">
              <el-tag effect="plain" round>{{ row.serviceType || '未分类' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="openTime" label="营业时间" min-width="130">
            <template #default="{ row }">{{ row.openTime || '暂未收录' }}</template>
          </el-table-column>
          <el-table-column prop="phone" label="联系电话" min-width="140">
            <template #default="{ row }">{{ row.phone || '暂未收录' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="190" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="showNearbyCommunities(row)">周边小区</el-button>
              <el-button link type="primary" @click="openFeedback(row)">反馈</el-button>
            </template>
          </el-table-column>
        </el-table>

        <el-table
          v-else
          :data="records"
          row-key="id"
          stripe
          class="data-table"
          empty-text="没有符合条件的小区"
        >
          <el-table-column label="小区" min-width="240">
            <template #default="{ row }">
              <div class="table-entity">
                <span class="table-icon community">住</span>
                <div>
                  <strong>{{ row.name }}</strong>
                  <small>{{ row.address }}</small>
                  <small v-if="row.propertyCompany" class="muted">{{ row.propertyCompany }}</small>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column prop="buildYear" label="建成年份" width="110">
            <template #default="{ row }">{{ row.buildYear || '暂无' }}</template>
          </el-table-column>
          <el-table-column label="参考均价" width="120">
            <template #default="{ row }">{{ formatPrice(row.avgPrice) }}</template>
          </el-table-column>
          <el-table-column label="租赁参考价" width="150">
            <template #default="{ row }">{{ formatRentReference(row) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="320" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="showNearby(row)">周边银行</el-button>
              <el-button link type="primary" @click="showNearby(row, 'ATM')">1km ATM</el-button>
              <el-button link type="primary" @click="showFacilities(row)">周边配套</el-button>
              <el-button link @click="openFeedback(row)">反馈</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="pagination-row">
        <el-pagination
          background
          layout="prev, pager, next, total"
          :current-page="page"
          :page-size="size"
          :total="total"
          @current-change="changePage"
        />
      </div>
    </section>

    <aside class="insight-panel">
      <div class="insight-title">
        <span class="section-kicker">DATA PROFILE</span>
        <h3>数据画像</h3>
      </div>
      <div class="insight-block">
        <div class="insight-block-head">
          <span>银行服务类型</span>
          <b>{{ stats.bankCount }} 条</b>
        </div>
        <div v-for="row in bankTypeRows" :key="row.name" class="bar-row">
          <div class="bar-label"><span>{{ row.name }}</span><b>{{ row.total }}</b></div>
          <div class="bar-track"><i :style="{ width: row.width }"></i></div>
        </div>
        <el-empty v-if="!bankTypeRows.length" description="暂无统计样本" :image-size="60" />
      </div>
      <div class="insight-block">
        <div class="insight-block-head">
          <span>小区价格分布</span>
          <b>{{ priceSampleCount }} 条有均价</b>
        </div>
        <div v-for="row in priceRows" :key="row.name" class="bar-row price">
          <div class="bar-label"><span>{{ row.name }}</span><b>{{ row.total }}</b></div>
          <div class="bar-track"><i :style="{ width: row.width }"></i></div>
        </div>
        <el-empty v-if="!priceRows.length" description="暂无统计样本" :image-size="60" />
      </div>
      <div class="insight-block">
        <div class="insight-block-head">
          <span>银行密度 Top 网格</span>
          <b>约 1km</b>
        </div>
        <div v-for="row in densityRows" :key="row.name" class="bar-row density">
          <div class="bar-label"><span>{{ row.name }}</span><b>{{ row.total }} 家</b></div>
          <div class="bar-track"><i :style="{ width: row.width }"></i></div>
        </div>
        <el-empty v-if="!densityRows.length" description="暂无密度样本" :image-size="60" />
      </div>
      <div class="insight-block">
        <div class="insight-block-head">
          <span>关键字段完整率</span>
          <b>实测</b>
        </div>
        <div v-for="row in completenessRows" :key="row.name" class="bar-row completeness">
          <div class="bar-label">
            <span>{{ row.name }}</span>
            <b>{{ row.percent }}% <small>{{ row.present }}/{{ row.total }}</small></b>
          </div>
          <div class="bar-track"><i :style="{ width: `${Math.max(2, row.percent)}%` }"></i></div>
        </div>
        <el-empty v-if="!completenessRows.length" description="暂无完整率数据" :image-size="60" />
      </div>
      <div class="insight-note">
        <strong>数据说明</strong>
        <p>数据来自高德开放平台公开 POI，支持定时调度、手动触发和增量更新。</p>
      </div>
    </aside>

    <el-drawer v-model="nearbyVisible" :title="nearbyTitle" size="440px">
      <div class="nearby-filter-row">
        <el-button
          size="small"
          :type="nearbyServiceType === '' ? 'primary' : 'default'"
          @click="switchNearbyType('')"
        >
          全部银行
        </el-button>
        <el-button
          size="small"
          :type="nearbyServiceType === 'ATM' ? 'primary' : 'default'"
          @click="switchNearbyType('ATM')"
        >
          仅 ATM
        </el-button>
      </div>
      <div v-loading="nearbyLoading" class="nearby-list">
        <article v-for="bank in nearbyBanks" :key="bank.id" class="nearby-card">
          <span class="table-icon bank">银</span>
          <div>
            <h4>{{ bank.name }}</h4>
            <p>{{ bank.address }}</p>
            <small>距离约 {{ Math.round(bank.distance_meters || bank.distanceMeters || 0) }} 米</small>
          </div>
          <el-button link type="primary" @click="openFeedback({ ...bank, kind: 'bank' })">反馈</el-button>
        </article>
        <el-empty v-if="!nearbyLoading && !nearbyBanks.length" description="1 公里内暂无银行记录" />
      </div>
    </el-drawer>

    <el-drawer v-model="nearbyCommunitiesVisible" :title="nearbyCommunitiesTitle" size="440px">
      <div v-loading="nearbyCommunitiesLoading" class="nearby-list">
        <article v-for="community in nearbyCommunities" :key="community.id" class="nearby-card">
          <span class="table-icon community">住</span>
          <div>
            <h4>{{ community.name }}</h4>
            <p>{{ community.address }}</p>
            <small>距离约 {{ Math.round(community.distance_meters || community.distanceMeters || 0) }} 米</small>
          </div>
          <el-button link type="primary" @click="openFeedback({ ...community, kind: 'community' })">反馈</el-button>
        </article>
        <el-empty
          v-if="!nearbyCommunitiesLoading && !nearbyCommunities.length"
          description="1 公里内暂无小区记录"
        />
      </div>
    </el-drawer>

    <el-drawer
      v-model="facilitiesVisible"
      :title="`${facilityCommunity?.name || ''} · 周边配套`"
      size="520px"
    >
      <div class="nearby-filter-row">
        <el-button
          size="small"
          :type="facilityRadius === 1000 ? 'primary' : 'default'"
          @click="reloadFacilities(1000)"
        >1 公里</el-button>
        <el-button
          size="small"
          :type="facilityRadius === 2000 ? 'primary' : 'default'"
          @click="reloadFacilities(2000)"
        >2 公里</el-button>
        <el-button
          size="small"
          :type="facilityRadius === 3000 ? 'primary' : 'default'"
          @click="reloadFacilities(3000)"
        >3 公里</el-button>
      </div>
      <div v-loading="facilitiesLoading" class="facility-panel">
        <div v-if="facilityCommunity && facilityCommunity.city && facilityCommunity.city !== '深圳'" class="facility-city-note">
          当前小区位于{{ facilityCommunity.city }}；城市配套数据目前以深圳为主，跨市仅部分接入。
        </div>

        <section v-if="facilityNearbyGroups.length" class="facility-section">
          <div class="facility-section-head">
            <span>附近配套</span>
            <small>按直线距离排序 · {{ facilityRadius / 1000 }} 公里内</small>
          </div>
          <el-tabs v-model="facilityActiveType">
            <el-tab-pane
              v-for="group in facilityNearbyGroups"
              :key="group.type"
              :label="`${group.label} ${group.count}`"
              :name="group.type"
            >
              <div class="nearby-list">
                <article v-for="item in group.items" :key="`${group.type}-${item.id}`" class="nearby-card">
                  <span class="table-icon community">配</span>
                  <div>
                    <h4>{{ item.name }}</h4>
                    <p>{{ item.address || '地址暂无' }}</p>
                    <small v-if="item.distance_meters || item.distanceMeters">
                      距离约 {{ Math.round(item.distance_meters || item.distanceMeters) }} 米
                    </small>
                    <small v-else>同区收录</small>
                  </div>
                </article>
              </div>
            </el-tab-pane>
          </el-tabs>
        </section>

        <section v-if="facilityFallbackGroups.length" class="facility-section fallback">
          <div class="facility-section-head">
            <span>同区参考</span>
            <small>无坐标或超出范围，仅按同区收录，不代表实际距离</small>
          </div>
          <el-tabs v-model="facilityFallbackType">
            <el-tab-pane
              v-for="group in facilityFallbackGroups"
              :key="group.type"
              :label="`${group.label} ${group.count}`"
              :name="group.type"
            >
              <div class="nearby-list">
                <article v-for="item in group.items" :key="`${group.type}-${item.id}`" class="nearby-card">
                  <span class="table-icon community">配</span>
                  <div>
                    <h4>{{ item.name }}</h4>
                    <p>{{ item.address || '地址暂无' }}</p>
                    <small>同区收录</small>
                  </div>
                </article>
              </div>
            </el-tab-pane>
          </el-tabs>
        </section>

        <el-empty
          v-if="!facilitiesLoading && !facilityGroups.length"
          description="当前小区暂无可用的周边配套数据"
        />
      </div>
    </el-drawer>

    <el-drawer v-model="aiVisible" title="智能检索结果" size="520px">
      <div v-if="aiResult" class="ai-result-panel">
        <div class="ai-explanation">
          <span>{{ aiResult.mode === 'AI_MODEL' ? 'AI 模型解析' : '规则解析' }}</span>
          <p>{{ aiResult.interpretation?.explanation }}</p>
          <small>匹配总数：{{ aiResult.interpretation?.total || 0 }}</small>
        </div>
        <article v-for="item in aiResult.records" :key="`${item.kind}-${item.id}`" class="nearby-card">
          <span :class="['table-icon', item.kind]">{{ item.kind === 'bank' ? '银' : '住' }}</span>
          <div>
            <h4>{{ item.name }}</h4>
            <p>{{ item.address }}</p>
            <small v-if="item.kind === 'bank'">{{ item.serviceType || '综合银行' }}</small>
            <small v-else>
              {{ item.avgPrice ? Math.round(item.avgPrice / 10000) + ' 万/㎡' : '价格待补充' }}
            </small>
          </div>
          <el-button link type="primary" @click="openFeedback(item)">反馈</el-button>
        </article>
        <el-empty v-if="!aiResult.records?.length" description="没有匹配结果" />
      </div>
    </el-drawer>
  </div>
</template>

