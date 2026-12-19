<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  fetchCityPresales,
  fetchCityPropertyEvaluations,
  fetchCityReferencePrices,
  fetchCityRents,
  fetchCitySummary,
  fetchCityTransactions,
  fetchCityTransactionSummary
} from '../api'
import { exportCsv } from '../utils/csv'

const activeTab = ref('rent')
const summary = ref(null)
const city = ref('深圳')

const rentKind = ref('village')
const rentLoading = ref(false)
const rentRecords = ref([])
const rentTotal = ref(0)
const rentPage = ref(1)
const rentFilters = reactive({ district: '', keyword: '', maxRent: null, roomType: '' })
const rentRoomOptions = [
  { value: 'single', label: '单间（19㎡）' },
  { value: 'one', label: '一房一厅（35㎡）' },
  { value: 'two', label: '两房（60㎡）' },
  { value: 'three', label: '三房及以上（85㎡）' }
]

const presaleLoading = ref(false)
const presaleRecords = ref([])
const presaleTotal = ref(0)
const presalePage = ref(1)
const presaleFilters = reactive({ district: '', keyword: '' })

const referenceLoading = ref(false)
const referenceRecords = ref([])
const referenceTotal = ref(0)
const referencePage = ref(1)
const referenceFilters = reactive({ district: '', keyword: '' })

const evaluationLoading = ref(false)
const evaluationRecords = ref([])
const evaluationTotal = ref(0)
const evaluationPage = ref(1)
const evaluationFilters = reactive({ keyword: '', level: '' })

const transactionLoading = ref(false)
const transactionRecords = ref([])
const transactionTotal = ref(0)
const transactionPage = ref(1)
const transactionSummary = ref(null)
const transactionMetric = ref('primary')
const transactionFilters = reactive({
  district: '',
  category: '',
  areaType: '',
  fromDate: '',
  toDate: ''
})

const size = 20
const districts = computed(() => summary.value?.districts || [])
const cities = computed(() => summary.value?.cities || [])
const scopeLabel = computed(() =>
  cities.value.length > 1 ? '切换城市' : `数据范围：${city.value} · 可扩展其他城市`
)
const transactionDistricts = computed(() => {
  const values = new Set(['全市', ...districts.value])
  values.add('前海')
  return Array.from(values)
})
const transactionCategories = computed(() => (
  transactionMetric.value === 'secondary'
    ? ['住宅', '商业', '办公', '其他', '全部']
    : ['住宅', '商业', '办公', '办公楼', '其他']
))
const transactionMetricLabel = computed(() => ({
  primary: '一手成交（按用途）',
  area: '一手成交（按面积）',
  secondary: '二手成交'
}[transactionMetric.value] || '一手成交'))
const categoryRows = computed(() => (
  transactionMetric.value === 'area'
    ? (transactionSummary.value?.byArea || [])
    : (transactionSummary.value?.byCategory || [])
))
const categoryChartTitle = computed(() => (
  transactionMetric.value === 'area' ? '面积段结构' : '用途结构'
))
const rentPriceRows = computed(() => rentRecords.value)
const maxDistrictCount = computed(() => {
  const rows = transactionSummary.value?.byDistrict || []
  return Math.max(1, ...rows.map((row) => Number(row.transaction_count || 0)))
})

function number(value) {
  return Number(value || 0).toLocaleString('zh-CN')
}

function money(value, suffix = '元/㎡/月') {
  if (value === null || value === undefined || value === '') return '—'
  return `${Number(value).toLocaleString('zh-CN')} ${suffix}`
}

function area(value) {
  if (value === null || value === undefined || value === '') return '—'
  return `${Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 2 })} ㎡`
}

function dateShift(dateText, offsetDays) {
  const parts = String(dateText || '').split('-').map(Number)
  if (parts.length !== 3 || parts.some((value) => Number.isNaN(value))) return ''
  const date = new Date(Date.UTC(parts[0], parts[1] - 1, parts[2]))
  date.setUTCDate(date.getUTCDate() + offsetDays)
  return date.toISOString().slice(0, 10)
}

async function loadSummary() {
  try {
    summary.value = await fetchCitySummary({ city: city.value, scope: 'housing' })
    if (cities.value.length && !cities.value.some((item) => item.name === city.value)) {
      city.value = cities.value[0].name
    }
  } catch (error) {
    ElMessage.error(error.message)
  }
}

async function loadRents() {
  rentLoading.value = true
  try {
    const result = await fetchCityRents({
      kind: rentKind.value,
      city: city.value,
      district: rentFilters.district || undefined,
      keyword: rentFilters.keyword || undefined,
      maxRent: rentKind.value === 'village' && rentFilters.maxRent
        ? Number(rentFilters.maxRent)
        : undefined,
      roomType: rentKind.value === 'village' && rentFilters.roomType
        ? rentFilters.roomType
        : undefined,
      page: rentPage.value,
      size
    })
    rentRecords.value = result?.records || []
    rentTotal.value = result?.total || 0
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    rentLoading.value = false
  }
}

function switchRentKind(kind) {
  if (rentKind.value === kind) return
  rentKind.value = kind
  rentPage.value = 1
  loadRents()
}

function searchRents() {
  rentPage.value = 1
  loadRents()
}

function resetRents() {
  rentFilters.district = ''
  rentFilters.keyword = ''
  rentFilters.maxRent = null
  rentFilters.roomType = ''
  rentPage.value = 1
  loadRents()
}

async function loadPresales() {
  presaleLoading.value = true
  try {
    const result = await fetchCityPresales({
      city: city.value,
      district: presaleFilters.district || undefined,
      keyword: presaleFilters.keyword || undefined,
      page: presalePage.value,
      size
    })
    presaleRecords.value = result?.records || []
    presaleTotal.value = result?.total || 0
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    presaleLoading.value = false
  }
}

function searchPresales() {
  presalePage.value = 1
  loadPresales()
}

function resetPresales() {
  presaleFilters.district = ''
  presaleFilters.keyword = ''
  presalePage.value = 1
  loadPresales()
}

async function loadReferencePrices() {
  referenceLoading.value = true
  try {
    const result = await fetchCityReferencePrices({
      city: city.value,
      district: referenceFilters.district || undefined,
      keyword: referenceFilters.keyword || undefined,
      page: referencePage.value,
      size
    })
    referenceRecords.value = result?.records || []
    referenceTotal.value = result?.total || 0
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    referenceLoading.value = false
  }
}

function searchReferencePrices() {
  referencePage.value = 1
  loadReferencePrices()
}

function resetReferencePrices() {
  referenceFilters.district = ''
  referenceFilters.keyword = ''
  referencePage.value = 1
  loadReferencePrices()
}

async function loadEvaluations() {
  evaluationLoading.value = true
  try {
    const result = await fetchCityPropertyEvaluations({
      city: city.value,
      keyword: evaluationFilters.keyword || undefined,
      level: evaluationFilters.level || undefined,
      page: evaluationPage.value,
      size
    })
    evaluationRecords.value = result?.records || []
    evaluationTotal.value = result?.total || 0
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    evaluationLoading.value = false
  }
}

function searchEvaluations() {
  evaluationPage.value = 1
  loadEvaluations()
}

function resetEvaluations() {
  evaluationFilters.keyword = ''
  evaluationFilters.level = ''
  evaluationPage.value = 1
  loadEvaluations()
}

async function loadTransactionData() {
  transactionLoading.value = true
  try {
    const params = {
      city: city.value,
      metric: transactionMetric.value,
      district: transactionFilters.district || undefined,
      category: transactionFilters.category || undefined,
      areaType: transactionFilters.areaType || undefined,
      fromDate: transactionFilters.fromDate || undefined,
      toDate: transactionFilters.toDate || undefined
    }
    const [list, stats] = await Promise.all([
      fetchCityTransactions({ ...params, page: transactionPage.value, size }),
      fetchCityTransactionSummary(params)
    ])
    transactionRecords.value = list?.records || []
    transactionTotal.value = list?.total || 0
    transactionSummary.value = stats
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    transactionLoading.value = false
  }
}

async function initTransactions() {
  try {
    const raw = await fetchCityTransactionSummary({
      city: city.value,
      metric: transactionMetric.value
    })
    const latest = raw?.byDate?.[0]?.stat_date
    if (latest && !transactionFilters.toDate) {
      transactionFilters.toDate = latest
      transactionFilters.fromDate = dateShift(latest, -29)
    }
  } catch (error) {
    ElMessage.error(error.message)
  }
  await loadTransactionData()
}

function searchTransactions() {
  transactionPage.value = 1
  loadTransactionData()
}

function resetTransactions() {
  transactionFilters.district = ''
  transactionFilters.category = ''
  transactionFilters.areaType = ''
  transactionFilters.fromDate = ''
  transactionFilters.toDate = ''
  transactionPage.value = 1
  initTransactions()
}

function useRecentTransactions() {
  const latest = transactionSummary.value?.byDate?.[0]?.stat_date
  if (!latest) return
  transactionFilters.toDate = latest
  transactionFilters.fromDate = dateShift(latest, -29)
  searchTransactions()
}

function changeTransactionMetric(metric) {
  if (transactionMetric.value === metric) return
  transactionMetric.value = metric
  transactionFilters.category = ''
  transactionFilters.areaType = ''
  transactionFilters.fromDate = ''
  transactionFilters.toDate = ''
  transactionPage.value = 1
  transactionSummary.value = null
  initTransactions()
}

function barWidth(row) {
  return `${Math.max(4, Math.round((Number(row.transaction_count || 0) * 100) / maxDistrictCount.value))}%`
}

function exportActivePage() {
  if (activeTab.value === 'rent') {
    if (!rentRecords.value.length) return ElMessage.info('当前页没有可导出的记录')
    if (rentKind.value === 'village') {
      exportCsv(
        `城中村租赁参考_第${rentPage.value}页.csv`,
        ['名称', '区域', '街道', '单间19㎡（元/套·月）', '一房一厅35㎡（元/套·月）', '两房60㎡（元/套·月）', '三房及以上85㎡（元/套·月）', '地址', '经度', '纬度'],
        rentRecords.value.map((row) => [
          row.name, row.district, row.street, row.low_price, row.one_price,
          row.two_price, row.three_price, row.address, row.lng, row.lat
        ])
      )
    } else {
      exportCsv(
        `产业园区租赁参考_第${rentPage.value}页.csv`,
        ['名称', '区域', '街道', '社区', '物流', '厂房', '研发', '地址', '经度', '纬度'],
        rentRecords.value.map((row) => [
          row.name, row.district, row.street, row.community_name, row.wl_price,
          row.cf_price, row.yf_price, row.address, row.lng, row.lat
        ])
      )
    }
    return
  }
  if (activeTab.value === 'presale') {
    if (!presaleRecords.value.length) return ElMessage.info('当前页没有可导出的记录')
    exportCsv(
      `商品房预售_第${presalePage.value}页.csv`,
      ['项目名称', '区域', '发证日期', '用途', '套数', '预售面积', '开发商', '项目地址', '预售证号'],
      presaleRecords.value.map((row) => [
        row.project_name, row.district, row.issue_date, row.purpose, row.house_suites,
        row.presell_area, row.developer, row.site_address, row.pre_sale_no
      ])
    )
    return
  }
  if (activeTab.value === 'transaction') {
    if (!transactionRecords.value.length) return ElMessage.info('当前页没有可导出的记录')
    exportCsv(
      `成交行情_${transactionMetric.value}_第${transactionPage.value}页.csv`,
      ['日期', '区域', '用途', '面积段', '成交套数', '成交面积', '可售套数', '可售面积'],
      transactionRecords.value.map((row) => [
        row.stat_date, row.district, row.category, row.area_type, row.transaction_count,
        row.transaction_area, row.supply_count, row.supply_area
      ])
    )
    return
  }
  if (activeTab.value === 'reference') {
    if (!referenceRecords.value.length) return ElMessage.info('当前页没有可导出的记录')
    exportCsv(
      `二手参考价_第${referencePage.value}页.csv`,
      ['楼盘名称', '区域', '街道', '参考价（元/㎡）'],
      referenceRecords.value.map((row) => [row.project_name, row.district, row.street, row.price])
    )
    return
  }
  if (activeTab.value === 'evaluation') {
    if (!evaluationRecords.value.length) return ElMessage.info('当前页没有可导出的记录')
    exportCsv(
      `物业评价_第${evaluationPage.value}页.csv`,
      ['评价排名（原始）', '物业服务企业', '本年度评价等级（临时）', '评价得分', '统一社会信用代码'],
      evaluationRecords.value.map((row) => [
        row.rank_no, row.company_name, row.level, row.total_score, row.company_code
      ])
    )
  }
}

function handleTabChange(name) {  if (name === 'rent' && !rentRecords.value.length) loadRents()
  if (name === 'presale' && !presaleRecords.value.length) loadPresales()
  if (name === 'reference' && !referenceRecords.value.length) loadReferencePrices()
  if (name === 'evaluation' && !evaluationRecords.value.length) loadEvaluations()
  if (name === 'transaction' && !transactionSummary.value) initTransactions()
}

async function changeCity(value) {
  city.value = value
  rentFilters.district = ''
  presaleFilters.district = ''
  referenceFilters.district = ''
  transactionFilters.district = ''
  transactionFilters.category = ''
  transactionFilters.areaType = ''
  transactionFilters.fromDate = ''
  transactionFilters.toDate = ''
  rentPage.value = 1
  presalePage.value = 1
  referencePage.value = 1
  evaluationPage.value = 1
  transactionPage.value = 1
  await loadSummary()
  if (activeTab.value === 'rent') await loadRents()
  if (activeTab.value === 'presale') await loadPresales()
  if (activeTab.value === 'reference') await loadReferencePrices()
  if (activeTab.value === 'evaluation') await loadEvaluations()
  if (activeTab.value === 'transaction') await initTransactions()
}

onMounted(async () => {
  await loadSummary()
  loadRents()
})
</script>

<template>
  <div class="housing-panel">
    <div class="explorer-heading">
      <div>
        <span class="section-kicker">HOUSING &amp; RENT</span>
        <h2>住房与租赁</h2>
        <p>城中村与产业园区租赁参考价、商品房预售、二手参考价、成交行情和物业评价；当前接入深圳，数据结构按城市隔离。</p>
      </div>
      <div class="housing-badges">
        <div>
          <strong>{{ number(summary?.villageRent) }}</strong>
          <span>城中村</span>
        </div>
        <div>
          <strong>{{ number(summary?.industrialRent) }}</strong>
          <span>产业园区</span>
        </div>
        <div>
          <strong>{{ number(summary?.presale) }}</strong>
          <span>预售项目</span>
        </div>
        <div>
          <strong>{{ number(summary?.referencePrice) }}</strong>
          <span>参考价</span>
        </div>
      </div>
    </div>

    <div class="city-scope-row">
      <el-select
        v-if="cities.length > 1"
        v-model="city"
        size="small"
        style="width: 180px"
        @change="changeCity"
      >
        <el-option
          v-for="item in cities"
          :key="item.name"
          :label="`${item.name}（${number(item.total)}）`"
          :value="item.name"
        />
      </el-select>
      <span v-else class="city-scope">{{ scopeLabel }}</span>
      <span class="data-updated">数据更新：{{ summary?.updatedAt || '—' }}</span>
      <el-button size="small" style="margin-left: auto" @click="exportActivePage">导出当前页 CSV</el-button>
    </div>

    <el-tabs v-model="activeTab" class="housing-tabs" @tab-change="handleTabChange">
      <el-tab-pane label="租赁参考" name="rent">
        <div class="entity-switch rent-switch">
          <button :class="{ active: rentKind === 'village' }" type="button" @click="switchRentKind('village')">
            城中村租赁 <span>{{ number(summary?.villageRent) }}</span>
          </button>
          <button :class="{ active: rentKind === 'industrial' }" type="button" @click="switchRentKind('industrial')">
            产业园区租赁 <span>{{ number(summary?.industrialRent) }}</span>
          </button>
        </div>

        <div class="filter-bar housing-filter">
          <el-input v-model="rentFilters.keyword" clearable placeholder="搜索项目或地址" @keyup.enter="searchRents">
            <template #prefix>⌕</template>
          </el-input>
          <el-select v-model="rentFilters.district" clearable placeholder="全部区域">
            <el-option v-for="district in districts" :key="district" :label="district" :value="district" />
          </el-select>
          <template v-if="rentKind === 'village'">
            <el-input
              v-model.number="rentFilters.maxRent"
              type="number"
              min="0"
              clearable
              placeholder="月租预算，如 3000"
              style="width: 180px"
            >
              <template #suffix>元/月</template>
            </el-input>
            <el-select v-model="rentFilters.roomType" clearable placeholder="全部房型" style="width: 160px">
              <el-option
                v-for="item in rentRoomOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </template>
          <el-button type="primary" @click="searchRents">查询</el-button>
          <el-button @click="resetRents">重置</el-button>
        </div>

        <div class="result-meta">
          <span><strong>{{ number(rentTotal) }}</strong> 条{{ rentKind === 'village' ? '城中村' : '产业园区' }}租赁参考</span>
          <span v-if="rentKind === 'village'">单位：元/套·月 · 官方标准户型</span>
          <span v-else>单位：元/㎡/月 · 原表字段口径</span>
          <span v-if="rentKind === 'village'">来源：深圳市住房和建设局《房屋租赁参考价格》</span>
        </div>

        <el-table v-if="rentKind === 'village'" :data="rentPriceRows" v-loading="rentLoading" size="small">
          <el-table-column prop="name" label="城中村 / 项目" min-width="180" show-overflow-tooltip />
          <el-table-column prop="district" label="区域" width="90" />
          <el-table-column prop="street" label="街道" width="110" />
          <el-table-column label="单间（19㎡）" width="120" align="right">
            <template #default="{ row }">{{ money(row.low_price, '元/套·月') }}</template>
          </el-table-column>
          <el-table-column label="一房一厅（35㎡）" width="130" align="right">
            <template #default="{ row }">{{ money(row.one_price, '元/套·月') }}</template>
          </el-table-column>
          <el-table-column label="两房（60㎡）" width="120" align="right">
            <template #default="{ row }">{{ money(row.two_price, '元/套·月') }}</template>
          </el-table-column>
          <el-table-column label="三房及以上（85㎡）" width="150" align="right">
            <template #default="{ row }">{{ money(row.three_price, '元/套·月') }}</template>
          </el-table-column>
          <el-table-column prop="address" label="地址" min-width="240" show-overflow-tooltip />
          <template #empty><el-empty description="暂无租赁参考数据" :image-size="70" /></template>
        </el-table>

        <el-table v-else :data="rentPriceRows" v-loading="rentLoading" size="small">
          <el-table-column prop="name" label="产业园区 / 项目" min-width="190" show-overflow-tooltip />
          <el-table-column prop="district" label="区域" width="90" />
          <el-table-column prop="street" label="街道" width="110" />
          <el-table-column prop="community_name" label="社区" width="100" />
          <el-table-column label="物流" width="100" align="right">
            <template #default="{ row }">{{ money(row.wl_price) }}</template>
          </el-table-column>
          <el-table-column label="厂房" width="100" align="right">
            <template #default="{ row }">{{ money(row.cf_price) }}</template>
          </el-table-column>
          <el-table-column label="研发" width="100" align="right">
            <template #default="{ row }">{{ money(row.yf_price) }}</template>
          </el-table-column>
          <el-table-column prop="address" label="地址" min-width="240" show-overflow-tooltip />
          <template #empty><el-empty description="暂无租赁参考数据" :image-size="70" /></template>
        </el-table>

        <div class="pagination-row">
          <el-pagination
            background
            layout="total, prev, pager, next"
            :total="rentTotal"
            :current-page="rentPage"
            :page-size="size"
            @current-change="(value) => { rentPage = value; loadRents() }"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane label="商品房预售" name="presale">
        <div class="filter-bar housing-filter">
          <el-input v-model="presaleFilters.keyword" clearable placeholder="搜索项目、地址或开发商" @keyup.enter="searchPresales">
            <template #prefix>⌕</template>
          </el-input>
          <el-select v-model="presaleFilters.district" clearable placeholder="全部区域">
            <el-option v-for="district in districts" :key="district" :label="district" :value="district" />
          </el-select>
          <el-button type="primary" @click="searchPresales">查询</el-button>
          <el-button @click="resetPresales">重置</el-button>
        </div>

        <div class="result-meta">
          <span><strong>{{ number(presaleTotal) }}</strong> 条预售许可</span>
          <span>来源：商品房预售许可信息</span>
        </div>

        <el-table :data="presaleRecords" v-loading="presaleLoading" size="small">
          <el-table-column prop="project_name" label="项目名称" min-width="180" show-overflow-tooltip />
          <el-table-column prop="district" label="区域" width="90" />
          <el-table-column prop="issue_date" label="发证日期" width="120" />
          <el-table-column prop="purpose" label="用途" width="110" show-overflow-tooltip />
          <el-table-column label="套数" width="80" align="right">
            <template #default="{ row }">{{ row.house_suites ?? '—' }}</template>
          </el-table-column>
          <el-table-column label="预售面积" width="110" align="right">
            <template #default="{ row }">{{ area(row.presell_area) }}</template>
          </el-table-column>
          <el-table-column prop="developer" label="开发商" min-width="180" show-overflow-tooltip />
          <el-table-column prop="site_address" label="项目地址" min-width="230" show-overflow-tooltip />
          <template #empty><el-empty description="暂无预售项目" :image-size="70" /></template>
        </el-table>

        <div class="pagination-row">
          <el-pagination
            background
            layout="total, prev, pager, next"
            :total="presaleTotal"
            :current-page="presalePage"
            :page-size="size"
            @current-change="(value) => { presalePage = value; loadPresales() }"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane label="成交行情" name="transaction">
        <div class="entity-switch transaction-metric-switch">
          <button
            :class="{ active: transactionMetric === 'primary' }"
            type="button"
            @click="changeTransactionMetric('primary')"
          >
            一手成交 · 按用途 <span>01903510</span>
          </button>
          <button
            :class="{ active: transactionMetric === 'area' }"
            type="button"
            @click="changeTransactionMetric('area')"
          >
            一手成交 · 按面积 <span>01903511</span>
          </button>
          <button
            :class="{ active: transactionMetric === 'secondary' }"
            type="button"
            @click="changeTransactionMetric('secondary')"
          >
            二手成交 <span>01903513</span>
          </button>
        </div>

        <div class="filter-bar transaction-filter">
          <el-select v-model="transactionFilters.district" clearable placeholder="全部区域">
            <el-option v-for="district in transactionDistricts" :key="district" :label="district" :value="district" />
          </el-select>
          <el-select
            v-if="transactionMetric !== 'area'"
            v-model="transactionFilters.category"
            clearable
            placeholder="全部用途"
          >
            <el-option
              v-for="category in transactionCategories"
              :key="category"
              :label="category === '全部' ? '全部（原始汇总行）' : category"
              :value="category"
            />
          </el-select>
          <el-select
            v-else
            v-model="transactionFilters.areaType"
            clearable
            placeholder="全部面积段"
          >
            <el-option label="90平方米以下" value="90平方米以下" />
            <el-option label="90~144平方米" value="90~144平方米" />
            <el-option label="144平方米以上" value="144平方米以上" />
          </el-select>
          <el-date-picker
            v-model="transactionFilters.fromDate"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="开始日期"
            style="width: 150px"
          />
          <el-date-picker
            v-model="transactionFilters.toDate"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="结束日期"
            style="width: 150px"
          />
          <el-button type="primary" @click="searchTransactions">查询</el-button>
          <el-button @click="useRecentTransactions">最近30天</el-button>
          <el-button @click="resetTransactions">重置</el-button>
        </div>

        <p class="caliber-note">
          口径说明：一手按用途（01903510）与一手按面积（01903511）是同一批一手交易的两种统计方式，请勿相加；二手数据已排除“全部”汇总行；可售/供应为当日快照，不做跨日累加。
        </p>

        <div v-loading="transactionLoading" class="transaction-dashboard">
          <div class="transaction-stats">
            <article>
              <span>成交套数</span>
              <strong>{{ number(transactionSummary?.totals?.transaction_count) }}</strong>
            </article>
            <article>
              <span>成交面积</span>
              <strong>{{ area(transactionSummary?.totals?.transaction_area) }}</strong>
            </article>
            <article>
              <span>{{ transactionMetric === 'primary' ? '最新日可售套数' : '最新日成交套数' }}</span>
              <strong>
                {{ number(transactionMetric === 'primary'
                  ? transactionSummary?.latest?.supply_count
                  : transactionSummary?.latest?.transaction_count) }}
              </strong>
              <small>{{ transactionSummary?.latest?.stat_date || '—' }}</small>
            </article>
            <article>
              <span>统计天数</span>
              <strong>{{ number(transactionSummary?.totals?.days) }}</strong>
            </article>
          </div>

          <div class="transaction-charts">
            <div class="chart-block">
              <div class="chart-head"><span>区域成交套数</span><small>Top 12</small></div>
              <div v-for="row in transactionSummary?.byDistrict || []" :key="row.district" class="bar-row">
                <div class="bar-label"><span>{{ row.district }}</span><b>{{ number(row.transaction_count) }}</b></div>
                <div class="bar-track"><i :style="{ width: barWidth(row) }"></i></div>
              </div>
              <el-empty v-if="!transactionSummary?.byDistrict?.length" description="暂无成交样本" :image-size="60" />
            </div>
            <div class="chart-block">
              <div class="chart-head"><span>{{ categoryChartTitle }}</span><small>按成交套数</small></div>
              <div
                v-for="row in categoryRows"
                :key="row.category || row.area_type"
                class="category-row"
              >
                <span>{{ row.category || row.area_type || '未分类' }}</span>
                <b>{{ number(row.transaction_count) }}</b>
              </div>
              <el-empty v-if="!categoryRows.length" description="暂无结构数据" :image-size="60" />
            </div>
          </div>
        </div>

        <el-table :data="transactionRecords" v-loading="transactionLoading" size="small" class="transaction-table">
          <el-table-column prop="stat_date" label="日期" width="110" />
          <el-table-column prop="district" label="区域" width="90" />
          <el-table-column v-if="transactionMetric !== 'area'" prop="category" label="用途" width="100" />
          <el-table-column v-else prop="area_type" label="面积段" width="130" />
          <el-table-column label="成交套数" width="100" align="right">
            <template #default="{ row }">{{ number(row.transaction_count) }}</template>
          </el-table-column>
          <el-table-column label="成交面积" width="120" align="right">
            <template #default="{ row }">{{ area(row.transaction_area) }}</template>
          </el-table-column>
          <template v-if="transactionMetric === 'primary'">
            <el-table-column label="可售套数" width="100" align="right">
              <template #default="{ row }">{{ number(row.supply_count) }}</template>
            </el-table-column>
            <el-table-column label="可售面积" width="120" align="right">
              <template #default="{ row }">{{ area(row.supply_area) }}</template>
            </el-table-column>
          </template>
          <template #empty><el-empty description="暂无成交记录" :image-size="70" /></template>
        </el-table>

        <div class="pagination-row">
          <el-pagination
            background
            layout="total, prev, pager, next"
            :total="transactionTotal"
            :current-page="transactionPage"
            :page-size="size"
            @current-change="(value) => { transactionPage = value; loadTransactionData() }"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane label="二手参考价" name="reference">
        <div class="filter-bar housing-filter">
          <el-input v-model="referenceFilters.keyword" clearable placeholder="搜索楼盘或街道" @keyup.enter="searchReferencePrices">
            <template #prefix>⌕</template>
          </el-input>
          <el-select v-model="referenceFilters.district" clearable placeholder="全部区域">
            <el-option v-for="district in districts" :key="district" :label="district" :value="district" />
          </el-select>
          <el-button type="primary" @click="searchReferencePrices">查询</el-button>
          <el-button @click="resetReferencePrices">重置</el-button>
        </div>

        <div class="result-meta">
          <span><strong>{{ number(referenceTotal) }}</strong> 条二手住宅参考价</span>
          <span>单位：元/㎡</span>
        </div>

        <el-table :data="referenceRecords" v-loading="referenceLoading" size="small">
          <el-table-column prop="project_name" label="楼盘名称" min-width="200" show-overflow-tooltip />
          <el-table-column prop="district" label="区域" width="100" />
          <el-table-column prop="street" label="街道" width="140" />
          <el-table-column label="参考价" width="160" align="right">
            <template #default="{ row }">{{ money(row.price, '元/㎡') }}</template>
          </el-table-column>
          <template #empty><el-empty description="暂无参考价数据" :image-size="70" /></template>
        </el-table>

        <div class="pagination-row">
          <el-pagination
            background
            layout="total, prev, pager, next"
            :total="referenceTotal"
            :current-page="referencePage"
            :page-size="size"
            @current-change="(value) => { referencePage = value; loadReferencePrices() }"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane label="物业评价" name="evaluation">
        <div class="filter-bar housing-filter">
          <el-input v-model="evaluationFilters.keyword" clearable placeholder="搜索物业服务企业" @keyup.enter="searchEvaluations">
            <template #prefix>⌕</template>
          </el-input>
          <el-select v-model="evaluationFilters.level" clearable placeholder="全部等级">
            <el-option label="AAA" value="AAA" />
            <el-option label="AA" value="AA" />
            <el-option label="A" value="A" />
            <el-option label="B" value="B" />
            <el-option label="C" value="C" />
          </el-select>
          <el-button type="primary" @click="searchEvaluations">查询</el-button>
          <el-button @click="resetEvaluations">重置</el-button>
        </div>

        <div class="result-meta">
          <span><strong>{{ number(evaluationTotal) }}</strong> 家物业服务企业</span>
          <span>来源：深圳市住房和建设局《物业服务企业评价信息》 · 官方更新 2026-01-01</span>
        </div>

        <p class="caliber-note">
          评分、等级、排名均为官方原始字段（TOTALSCORE / PJDJ / PJPM），系统不重新计算，也不根据分数反推等级。按《深圳市物业服务评价管理办法》，评分依据官方计分标准动态加减分；年度等级按综合得分排名比例评定：AAA 为前 10%，AA 为 10%–30%，A 为 30%–70%，B 为 70%–90%，C 为 90% 之后。等级字段的官方描述为“本年度评价等级（临时）”。
          <a
            href="https://www.sz.gov.cn/zfgb/2022/gb1225/content/post_9515062.html"
            target="_blank"
            rel="noopener"
          >查看政策原文</a>
        </p>

        <el-table :data="evaluationRecords" v-loading="evaluationLoading" size="small">
          <el-table-column label="评价排名（原始）" width="140">
            <template #default="{ row }">{{ row.rank_no || '—' }}</template>
          </el-table-column>
          <el-table-column prop="company_name" label="物业服务企业" min-width="260" show-overflow-tooltip />
          <el-table-column label="本年度评价等级（临时）" width="180">
            <template #default="{ row }">
              <el-tag effect="plain">{{ row.level || '—' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="评价得分" width="110" align="right">
            <template #default="{ row }">{{ row.total_score ?? '—' }}</template>
          </el-table-column>
          <el-table-column prop="company_code" label="统一社会信用代码" min-width="200" show-overflow-tooltip />
          <template #empty><el-empty description="暂无物业评价数据" :image-size="70" /></template>
        </el-table>

        <div class="pagination-row">
          <el-pagination
            background
            layout="total, prev, pager, next"
            :total="evaluationTotal"
            :current-page="evaluationPage"
            :page-size="size"
            @current-change="(value) => { evaluationPage = value; loadEvaluations() }"
          />
        </div>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<style scoped>
.housing-panel {
  padding: 20px 10px 8px;
}

.housing-badges {
  display: flex;
  gap: 10px;
}

.housing-badges div {
  min-width: 86px;
  padding: 10px 12px;
  border: 1px solid #e0eae4;
  border-radius: 13px;
  background: #f9fcfa;
  text-align: right;
}

.housing-badges strong {
  display: block;
  color: var(--green-deep);
  font-size: 21px;
  line-height: 1.15;
}

.housing-badges span {
  color: #7c8c84;
  font-size: 10px;
}

.housing-tabs :deep(.el-tabs__header) {
  margin-bottom: 16px;
}

.city-scope-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: -4px 0 10px;
}

.data-updated {
  color: #8a9a92;
  font-size: 11px;
}

.city-scope {
  display: inline-flex;
  align-items: center;
  height: 28px;
  padding: 0 12px;
  border: 1px solid #dce8e1;
  border-radius: 9px;
  color: #587066;
  background: #f3f9f5;
  font-size: 12px;
}

.rent-switch {
  margin-bottom: 12px;
}

.transaction-metric-switch {
  margin-bottom: 12px;
  flex-wrap: wrap;
}

.transaction-metric-switch button span {
  margin-left: 4px;
  color: #8aa197;
  font-size: 10px;
}

.transaction-metric-switch button.active span {
  color: #cfe8dc;
}

.caliber-note {
  margin: 8px 2px 0;
  color: #8a9a92;
  font-size: 11px;
  line-height: 1.6;
}

.caliber-note a {
  color: var(--green);
  text-decoration: none;
}

.caliber-note a:hover {
  text-decoration: underline;
}

.housing-filter {
  grid-template-columns: minmax(210px, 1fr) 170px auto auto;
}

.transaction-filter {
  grid-template-columns: 130px 150px 150px 150px auto auto auto;
}

.transaction-dashboard {
  margin: 14px 0 4px;
  padding: 16px;
  border: 1px solid #e1eae5;
  border-radius: 16px;
  background: linear-gradient(150deg, #f7fbf8, #ffffff);
}

.transaction-stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.transaction-stats article {
  padding: 12px 14px;
  border-radius: 12px;
  background: #ffffff;
  border: 1px solid #edf2ee;
}

.transaction-stats span {
  display: block;
  color: #7e8d86;
  font-size: 11px;
}

.transaction-stats strong {
  display: block;
  margin-top: 4px;
  color: #173b2e;
  font-size: 20px;
  line-height: 1.2;
}

.transaction-stats small {
  display: block;
  margin-top: 2px;
  color: #93a29a;
  font-size: 10px;
}

.transaction-charts {
  display: grid;
  grid-template-columns: minmax(0, 1.4fr) minmax(0, 0.8fr);
  gap: 22px;
  margin-top: 18px;
}

.chart-head {
  display: flex;
  justify-content: space-between;
  color: #51645b;
  font-size: 12px;
  font-weight: 700;
  margin-bottom: 9px;
}

.chart-head small {
  color: #93a29a;
  font-weight: 400;
}

.bar-row {
  display: grid;
  grid-template-columns: minmax(82px, 0.8fr) minmax(0, 1.7fr);
  gap: 10px;
  align-items: center;
  margin-bottom: 6px;
}

.bar-label {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  color: #62746b;
  font-size: 11px;
}

.bar-label b {
  color: #1f4f3d;
  font-weight: 600;
}

.bar-track {
  height: 7px;
  border-radius: 6px;
  background: #eaf1ed;
  overflow: hidden;
}

.bar-track i {
  display: block;
  height: 100%;
  border-radius: 6px;
  background: linear-gradient(90deg, #2f8569, #86bda6);
}

.category-row {
  display: flex;
  justify-content: space-between;
  padding: 8px 2px;
  border-bottom: 1px dashed #e8efea;
  color: #5d7067;
  font-size: 12px;
}

.category-row b {
  color: #1f4f3d;
}

.pagination-row {
  display: flex;
  justify-content: flex-end;
  padding: 16px 4px 4px;
}

@media (max-width: 1100px) {
  .housing-badges {
    flex-wrap: wrap;
  }

  .transaction-charts {
    grid-template-columns: 1fr;
  }

  .transaction-filter {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
