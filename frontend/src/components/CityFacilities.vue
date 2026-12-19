<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchCityDataQuality, fetchCityFacilities, fetchCitySummary } from '../api'
import { exportCsv } from '../utils/csv'

const props = defineProps({
  queryContext: {
    type: Object,
    default: null
  }
})
const emit = defineEmits(['show-on-map', 'open-admin-quality'])

const summary = ref(null)
const quality = ref(null)
const loading = ref(false)
const records = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const activeType = ref('bus_stop')
const city = ref('深圳')
const filters = reactive({ district: '', keyword: '' })

const types = computed(() => summary.value?.facilities || [])
const currentType = computed(
  () => types.value.find((item) => item.type === activeType.value) || types.value[0] || null
)
const districts = computed(() => summary.value?.districts || [])
const cities = computed(() => summary.value?.cities || [])
const qualityTotals = computed(() => {
  const facilities = quality.value?.facilities || []
  const total = facilities.reduce((sum, item) => sum + Number(item.total || 0), 0)
  const withGeo = facilities.reduce((sum, item) => sum + Number(item.withGeo || 0), 0)
  return {
    total,
    withGeo,
    missing: Math.max(0, total - withGeo),
    coverage: total ? Math.round((withGeo * 1000) / total) / 10 : 0
  }
})
const crossCityCommunity = computed(() => {
  const rows = quality.value?.community || []
  return rows
    .filter((row) => row.city && row.city !== '深圳')
    .reduce((sum, row) => sum + Number(row.total || 0), 0)
})
const gapSamples = computed(() => (quality.value?.gaps || []).slice(0, 12))
const scopeLabel = computed(() =>
  cities.value.length > 1 ? '切换城市' : `数据范围：${city.value} · 可扩展其他城市`
)

function number(value) {
  return Number(value || 0).toLocaleString('zh-CN')
}

function geoRate(item) {
  if (!item?.total) return '0%'
  return `${Math.round((Number(item.withGeo || 0) * 1000) / Number(item.total)) / 10}%`
}

function detailText(row) {
  const parts = []
  if (row.price_desc) parts.push(row.price_desc)
  else if (row.price) parts.push(`${row.price}${row.price_unit ? ` ${row.price_unit}` : ''}`)
  if (row.spaces) parts.push(`${row.spaces} 个车位`)
  if (row.level) parts.push(row.level)
  if (row.nature) parts.push(row.nature)
  if (row.school_type) parts.push(row.school_type)
  if (row.institution_type) parts.push(row.institution_type)
  if (row.classes) parts.push(`${row.classes} 个班`)
  if (row.service_time) parts.push(row.service_time)
  if (row.service_scope) parts.push(row.service_scope)
  if (row.target_group) parts.push(row.target_group)
  if (row.business_scope) parts.push(row.business_scope)
  if (row.phone) parts.push(row.phone)
  return parts.filter(Boolean).join(' · ') || '—'
}

async function loadSummary() {
  try {
    summary.value = await fetchCitySummary({ city: city.value, scope: 'facility' })
    if (cities.value.length && !cities.value.some((item) => item.name === city.value)) {
      city.value = cities.value[0].name
    }
  } catch (error) {
    ElMessage.error(error.message)
  }
}

async function loadQuality() {
  try {
    quality.value = await fetchCityDataQuality()
  } catch {
    quality.value = null
  }
}

async function loadData() {
  loading.value = true
  try {
    const result = await fetchCityFacilities({
      type: activeType.value,
      city: city.value,
      district: filters.district || undefined,
      keyword: filters.keyword || undefined,
      page: page.value,
      size: size.value
    })
    records.value = result?.records || []
    total.value = result?.total || 0
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loading.value = false
  }
}

function changeCity(value) {
  city.value = value
  filters.district = ''
  page.value = 1
  loadSummary().then(loadData)
}

function selectType(type) {
  activeType.value = type
  page.value = 1
  loadData()
}

function search() {
  page.value = 1
  loadData()
}

function reset() {
  filters.district = ''
  filters.keyword = ''
  page.value = 1
  loadData()
}

function changePage(nextPage) {
  page.value = nextPage
  loadData()
}

function exportCurrentPage() {
  if (!records.value.length) {
    ElMessage.info('当前页没有可导出的记录')
    return
  }
  exportCsv(
    `城市配套_${currentType.value?.label || '设施'}_第${page.value}页.csv`,
    ['名称', '类型', '区域', '地址', '经度', '纬度', '补充信息'],
    records.value.map((row) => [
      row.name,
      currentType.value?.label || '',
      row.district || '',
      row.address || '',
      row.lng || '',
      row.lat || '',
      detailText(row)
    ])
  )
}

function showOnMap() {
  const rows = records.value.filter(
    (row) => Number.isFinite(Number(row.lng)) && Number.isFinite(Number(row.lat))
  )
  if (!rows.length) {
    ElMessage.info('当前页没有带坐标的记录')
    return
  }
  emit('show-on-map', {
    records: rows,
    mode: 'facility',
    facilityType: activeType.value
  })
}

watch(
  () => props.queryContext,
  (context) => {
    if (!context?.facilityType) return
    activeType.value = context.facilityType
    filters.district = context.district || ''
    filters.keyword = context.keyword || ''
    page.value = 1
    loadData()
  },
  { deep: true }
)

onMounted(async () => {
  await loadSummary()
  loadQuality()
  loadData()
})
</script>

<template>
  <div class="city-panel">
    <div class="explorer-heading">
      <div>
        <span class="section-kicker">CITY FACILITIES</span>
        <h2>城市配套查询</h2>
        <p>整合公交、停车、社康、学校、幼儿园、医疗、保障房与银行网点数据；当前接入深圳，查询逻辑支持扩展至其他城市。</p>
      </div>
      <div class="city-total">
        <span>配套总数</span>
        <strong>{{ number(types.reduce((sum, item) => sum + Number(item.total || 0), 0)) }}</strong>
        <small>含 {{ types.length }} 类公共服务设施</small>
      </div>
    </div>

    <div class="type-grid">
      <button
        v-for="item in types"
        :key="item.type"
        type="button"
        :class="{ active: activeType === item.type }"
        @click="selectType(item.type)"
      >
        <span class="type-name">{{ item.label }}</span>
        <strong>{{ number(item.total) }}</strong>
        <small>坐标覆盖 {{ geoRate(item) }}</small>
      </button>
    </div>

    <div class="filter-bar city-filter">
      <el-select v-if="cities.length > 1" v-model="city" @change="changeCity">
        <el-option v-for="item in cities" :key="item.name" :label="`${item.name}（${number(item.total)}）`" :value="item.name" />
      </el-select>
      <span v-else class="city-scope">{{ scopeLabel }}</span>
      <el-input
        v-model="filters.keyword"
        clearable
        placeholder="搜索名称或地址"
        @keyup.enter="search"
      >
        <template #prefix>⌕</template>
      </el-input>
      <el-select v-model="filters.district" clearable placeholder="全部区域">
        <el-option v-for="district in districts" :key="district" :label="district" :value="district" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>

    <div class="result-meta">
      <span>
        <strong>{{ number(total) }}</strong> 条{{ currentType?.label || '' }}记录
        <template v-if="currentType">
          · 已定位 {{ number(currentType.withGeo) }} 条
        </template>
      </span>
      <span>数据更新：{{ summary?.updatedAt || '—' }} · 来源：深圳市政府数据开放平台 + 高德地理编码</span>
    </div>

    <el-table :data="records" v-loading="loading" size="small" class="city-table">
      <el-table-column prop="name" label="名称" min-width="210" show-overflow-tooltip />
      <el-table-column prop="district" label="区域" width="90">
        <template #default="{ row }">{{ row.district || '—' }}</template>
      </el-table-column>
      <el-table-column prop="address" label="地址 / 位置" min-width="260" show-overflow-tooltip>
        <template #default="{ row }">{{ row.address || '暂未收录' }}</template>
      </el-table-column>
      <el-table-column label="补充信息" min-width="220" show-overflow-tooltip>
        <template #default="{ row }">{{ detailText(row) }}</template>
      </el-table-column>
      <el-table-column label="坐标" width="90" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.lng && row.lat" type="success" effect="plain" size="small">已定位</el-tag>
          <el-tag v-else type="info" effect="plain" size="small">待补</el-tag>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="没有符合条件的配套记录" :image-size="70" />
      </template>
    </el-table>

    <div class="pagination-row">
      <el-button @click="exportCurrentPage">导出当前页 CSV</el-button>
      <el-pagination
        background
        layout="total, prev, pager, next, sizes"
        :total="total"
        :current-page="page"
        :page-size="size"
        :page-sizes="[10, 20, 50]"
        @current-change="changePage"
        @size-change="(value) => { size = value; page = 1; loadData() }"
      />
    </div>

    <section v-if="quality" class="quality-panel">
      <div class="quality-head">
        <span>数据质量与缺口</span>
        <small>数据更新 {{ quality.updatedAt || '—' }} · 坐标覆盖按已入库记录统计</small>
        <el-button size="small" @click="emit('open-admin-quality')">去管理端处理</el-button>
      </div>
      <div class="quality-stats">
        <article>
          <span>坐标覆盖率</span>
          <strong>{{ qualityTotals.coverage }}%</strong>
          <small>{{ number(qualityTotals.withGeo) }} / {{ number(qualityTotals.total) }} 条</small>
        </article>
        <article>
          <span>待补坐标</span>
          <strong>{{ number(qualityTotals.missing) }}</strong>
          <small>按类型查看下方明细</small>
        </article>
        <article>
          <span>公交同名重复</span>
          <strong>{{ number(quality.duplicates?.busStopDuplicateRows) }}</strong>
          <small>{{ number(quality.duplicates?.busStopDuplicateGroups) }} 组同名站点</small>
        </article>
        <article>
          <span>小区缺区域</span>
          <strong>{{ number(quality.communityMissingDistrict) }}</strong>
          <small>跨市小区 {{ number(crossCityCommunity) }} 个</small>
        </article>
      </div>
      <el-table :data="quality.facilities" size="small" class="quality-table">
        <el-table-column prop="label" label="设施类型" min-width="120" />
        <el-table-column label="总量" width="90" align="right">
          <template #default="{ row }">{{ number(row.total) }}</template>
        </el-table-column>
        <el-table-column label="已定位" width="90" align="right">
          <template #default="{ row }">{{ number(row.withGeo) }}</template>
        </el-table-column>
        <el-table-column label="待补" width="90" align="right">
          <template #default="{ row }">{{ number(Math.max(0, row.total - row.withGeo)) }}</template>
        </el-table-column>
        <el-table-column label="覆盖率" width="100" align="right">
          <template #default="{ row }">
            {{ row.total ? Math.round((row.withGeo * 1000) / row.total) / 10 : 0 }}%
          </template>
        </el-table-column>
      </el-table>

      <div v-if="gapSamples.length" class="gap-head">
        <span>待补坐标样例</span>
        <small>按类型各取 4 条，用于人工核对地址</small>
      </div>
      <el-table v-if="gapSamples.length" :data="gapSamples" size="small" class="quality-table">
        <el-table-column prop="label" label="类型" width="110" />
        <el-table-column prop="name" label="名称" min-width="180" show-overflow-tooltip />
        <el-table-column prop="address" label="地址" min-width="260" show-overflow-tooltip>
          <template #default="{ row }">{{ row.address || '地址暂无' }}</template>
        </el-table-column>
        <el-table-column prop="district" label="区域" width="100">
          <template #default="{ row }">{{ row.district || '—' }}</template>
        </el-table-column>
      </el-table>
    </section>
  </div>
</template>

<style scoped>
.city-panel {
  padding: 20px 10px 8px;
}

.city-total {
  min-width: 190px;
  padding: 14px 18px;
  border: 1px solid #dfe9e3;
  border-radius: 16px;
  background: linear-gradient(150deg, #eef7f2, #ffffff);
  text-align: right;
}

.city-total span,
.city-total small {
  display: block;
  color: #7b8b84;
  font-size: 11px;
}

.city-total strong {
  display: block;
  margin: 2px 0;
  color: var(--green-deep);
  font-size: 30px;
  line-height: 1.1;
}

.type-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 10px;
  margin-bottom: 16px;
}

.type-grid button {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 13px 15px;
  border: 1px solid #e1eae5;
  border-radius: 14px;
  background: #fbfdfb;
  text-align: left;
  cursor: pointer;
  transition: 160ms ease;
}

.type-grid button:hover {
  border-color: #bcd4c8;
  transform: translateY(-1px);
}

.type-grid button.active {
  border-color: var(--green);
  background: linear-gradient(150deg, #e8f4ee, #f8fcfa);
  box-shadow: 0 10px 24px rgba(23, 107, 80, 0.09);
}

.type-name {
  color: #51645b;
  font-size: 12px;
}

.type-grid strong {
  color: #173b2e;
  font-size: 23px;
  line-height: 1.15;
}

.type-grid small {
  color: #8a9a92;
  font-size: 10px;
}

.city-filter {
  grid-template-columns: auto minmax(220px, 1fr) 180px auto auto;
}

.city-scope {
  display: inline-flex;
  align-items: center;
  height: 32px;
  padding: 0 12px;
  border: 1px solid #dce8e1;
  border-radius: 10px;
  color: #587066;
  background: #f3f9f5;
  font-size: 12px;
  white-space: nowrap;
}

.city-table {
  margin-top: 4px;
}

.pagination-row {
  display: flex;
  justify-content: flex-end;
  padding: 16px 4px 4px;
}

.quality-panel {
  margin-top: 18px;
  padding: 16px;
  border: 1px solid #e1eae5;
  border-radius: 16px;
  background: #f8fbf9;
}

.quality-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.quality-head span {
  color: #315545;
  font-size: 14px;
  font-weight: 700;
}

.quality-head small {
  color: #8a9a92;
  font-size: 10px;
  text-align: right;
}

.quality-stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 12px;
}

.quality-stats article {
  padding: 10px 12px;
  border: 1px solid #e6eeea;
  border-radius: 11px;
  background: #fff;
}

.quality-stats span,
.quality-stats small {
  display: block;
  color: #84938b;
  font-size: 10px;
}

.quality-stats strong {
  display: block;
  margin: 3px 0;
  color: #173b2e;
  font-size: 20px;
  line-height: 1.2;
}

.gap-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin: 16px 0 8px;
}

.gap-head span {
  color: #315545;
  font-size: 13px;
  font-weight: 700;
}

.gap-head small {
  color: #8a9a92;
  font-size: 10px;
}

@media (max-width: 900px) {
  .quality-stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
