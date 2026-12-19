<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  auditFeedback,
  createCrawlTask,
  fetchCommunities,
  fetchCompleteness,
  fetchFeedback,
  fetchGeocodeGaps,
  fetchHotspots,
  fetchTasks,
  geocodeFacility,
  getAdminToken,
  importCommunityCsv,
  importHousingListings,
  importPropertyProjects,
  importReferencePrices,
  importRentReferences,
  importBuildYears,
  refreshHotspots,
  setAdminToken,
  runTask,
  triageFeedback,
  updateCommunity
} from '../api'
import { exportCsv } from '../utils/csv'

const emit = defineEmits(['data-changed'])
const props = defineProps({
  initialTab: {
    type: String,
    default: 'feedback'
  }
})

const activeTab = ref('feedback')
const loading = ref(false)
const gaps = ref([])
const gapTotal = ref(0)
const gapPage = ref(1)
const gapType = ref('')
const gapLoading = ref(false)
const geocodingId = ref('')
const batchGeocoding = ref(false)
const gapTypeOptions = [
  { value: 'bus_stop', label: '公交站' },
  { value: 'parking_lot', label: '停车场' },
  { value: 'community_health_station', label: '社康中心' },
  { value: 'kindergarten', label: '幼儿园' },
  { value: 'school', label: '学校' },
  { value: 'district_medical_institution', label: '医院/诊所' },
  { value: 'housing_project', label: '保障房' },
  { value: 'bank_reference', label: '银行网点' }
]
const feedbackStatus = ref('')
const feedback = ref([])
const feedbackTotal = ref(0)
const feedbackPage = ref(1)
const tasks = ref([])
const taskTotal = ref(0)
const taskPage = ref(1)
const hotspots = ref([])
const completeness = ref(null)
const refreshingHotspots = ref(false)
const adminToken = ref(getAdminToken())
const authenticated = ref(false)
const authChecking = ref(true)
const maintenanceLoading = ref(false)
const maintenanceRecords = ref([])
const maintenanceTotal = ref(0)
const maintenancePage = ref(1)
const maintenanceKeyword = ref('')
const editVisible = ref(false)
const editing = ref(false)
const editingCommunity = ref(null)
const communityForm = reactive({
  buildYear: undefined,
  avgPrice: undefined,
  address: ''
})
const importInput = ref()
const priceImportInput = ref()
const propertyImportInput = ref()
const listingImportInput = ref()
const rentImportInput = ref()
const buildYearImportInput = ref()
const importing = ref(false)
const importingPrices = ref(false)
const importingProperty = ref(false)
const importingListing = ref(false)
const importingRent = ref(false)
const importingBuildYear = ref(false)
const triageVisible = ref(false)
const triageLoading = ref(false)
const triageResult = ref(null)
const triageTarget = ref(null)
const createVisible = ref(false)
const creating = ref(false)
const crawlFormRef = ref()
const crawlForm = reactive({
  lng: 114.06,
  lat: 22.54,
  radius: 1000,
  taskType: 1,
  keyword: '银行'
})

const crawlRules = {
  lng: [{ required: true, message: '请填写中心点经度', trigger: 'blur' }],
  lat: [{ required: true, message: '请填写中心点纬度', trigger: 'blur' }],
  radius: [{ required: true, message: '请填写抓取半径', trigger: 'blur' }]
}

const feedbackStatusMap = {
  0: { label: '待审核', type: 'warning' },
  1: { label: '已通过', type: 'success' },
  2: { label: '已驳回', type: 'info' }
}

const taskStatusMap = {
  0: { label: '待执行', type: 'warning' },
  1: { label: '执行中', type: 'primary' },
  2: { label: '已完成', type: 'success' },
  3: { label: '失败', type: 'danger' }
}

const triggerLabels = {
  1: '手动触发',
  2: '审核触发',
  3: '热点调度'
}

const targetLabels = {
  1: '银行',
  2: '小区',
  3: '全部'
}

const pendingFeedback = computed(() => feedback.value.filter((item) => item.status === 0).length)
const successTasks = computed(() => tasks.value.filter((item) => item.status === 2).length)
const failedTasks = computed(() => tasks.value.filter((item) => item.status === 3).length)
const completenessRows = computed(() => {
  if (!completeness.value) return []
  const rows = []
  for (const [table, label] of [['bank', '银行'], ['community', '小区'], ['rentReference', '官方租赁']]) {
    const fields = completeness.value[table]?.fields || []
    for (const field of fields) {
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

async function loadFeedback() {
  loading.value = true
  try {
    const result = await fetchFeedback({
      status: feedbackStatus.value === '' ? undefined : feedbackStatus.value,
      page: feedbackPage.value,
      size: 12
    })
    feedback.value = result.records
    feedbackTotal.value = result.total
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loading.value = false
  }
}

async function loadTasks() {
  loading.value = true
  try {
    const [taskResult, hotResult] = await Promise.all([
      fetchTasks({ page: taskPage.value, size: 12 }),
      fetchHotspots(6)
    ])
    tasks.value = taskResult.records
    taskTotal.value = taskResult.total
    hotspots.value = hotResult
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    loading.value = false
  }
}

async function loadMaintenance() {
  maintenanceLoading.value = true
  try {
    const result = await fetchCommunities({
      keyword: maintenanceKeyword.value,
      page: maintenancePage.value,
      size: 12,
      sort: 'updated'
    })
    maintenanceRecords.value = result.records
    maintenanceTotal.value = result.total
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    maintenanceLoading.value = false
  }
}

async function loadGaps() {
  gapLoading.value = true
  try {
    const result = await fetchGeocodeGaps({
      type: gapType.value || undefined,
      page: gapPage.value,
      size: 20
    })
    gaps.value = result?.records || []
    gapTotal.value = result?.total || 0
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    gapLoading.value = false
  }
}

async function locateGap(row) {
  const key = `${row.type}-${row.id}`
  geocodingId.value = key
  try {
    const result = await geocodeFacility({ type: row.type, id: row.id })
    ElMessage.success(`已定位：${result.name} → ${Number(result.lng).toFixed(5)}, ${Number(result.lat).toFixed(5)}`)
    await loadGaps()
    emit('data-changed')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    geocodingId.value = ''
  }
}

function changeGapType() {
  gapPage.value = 1
  loadGaps()
}

async function batchLocateGaps() {
  if (!gaps.value.length) {
    ElMessage.info('当前页没有待补记录')
    return
  }
  batchGeocoding.value = true
  let success = 0
  let failed = 0
  try {
    for (const row of gaps.value) {
      try {
        await geocodeFacility({ type: row.type, id: row.id })
        success += 1
      } catch {
        failed += 1
      }
    }
    ElMessage.success(`批量定位完成：成功 ${success} 条，失败 ${failed} 条`)
    await loadGaps()
    emit('data-changed')
  } finally {
    batchGeocoding.value = false
  }
}

function exportGaps() {
  if (!gaps.value.length) {
    ElMessage.info('当前页没有待补记录')
    return
  }
  exportCsv(
    `待补坐标_第${gapPage.value}页.csv`,
    ['类型', '名称', '地址', '区域', '城市'],
    gaps.value.map((row) => [row.label, row.name, row.address, row.district, row.city])
  )
}

async function loadCompleteness() {  try {
    completeness.value = await fetchCompleteness()
  } catch (error) {
    // 完整率是辅助指标，失败时不打断主流程
  }
}

async function refreshAll() {
  await Promise.all([loadFeedback(), loadTasks(), loadCompleteness()])
}

async function triggerHotspotRefresh() {
  refreshingHotspots.value = true
  try {
    const created = await refreshHotspots(5, false)
    ElMessage.success(created.length
      ? `已按查询热点生成 ${created.length} 个待执行任务`
      : '当前热点已有待执行任务，未重复生成')
    await loadTasks()
    emit('data-changed')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    refreshingHotspots.value = false
  }
}

async function audit(row, status) {
  const action = status === 1 ? '通过' : '驳回'
  try {
    const { value } = await ElMessageBox.prompt(
      `请填写${action}说明，审核记录将完整留痕。`,
      `${action}反馈 #${row.id}`,
      {
        confirmButtonText: `确认${action}`,
        cancelButtonText: '取消',
        inputPlaceholder: status === 1 ? '例如：已核实错误，触发区域重抓' : '例如：凭证不足，暂不处理',
        inputValue: status === 1 ? '信息已核实，生成区域更新任务' : '信息暂无法核实',
        inputValidator: (value) => Boolean(value?.trim()) || '审核说明不能为空'
      }
    )
    await auditFeedback(row.id, { status, auditNote: value.trim() })
    ElMessage.success(status === 1 ? '审核通过，抓取任务已生成' : '反馈已驳回')
    await refreshAll()
    emit('data-changed')
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(error.message || '审核操作失败')
    }
  }
}

async function executeTask(row) {
  try {
    await runTask(row.id)
    ElMessage.success('任务已进入后台执行队列')
    window.setTimeout(async () => {
      await loadTasks()
      emit('data-changed')
    }, 1200)
  } catch (error) {
    ElMessage.error(error.message)
  }
}

async function showTriage(row) {
  triageTarget.value = row
  triageResult.value = null
  triageVisible.value = true
  triageLoading.value = true
  try {
    triageResult.value = await triageFeedback(row.id)
  } catch (error) {
    ElMessage.error(error.message)
    triageVisible.value = false
  } finally {
    triageLoading.value = false
  }
}

async function openCreateDialog() {
  createVisible.value = true
}

async function submitCrawlTask() {
  await crawlFormRef.value.validate()
  creating.value = true
  try {
    await createCrawlTask({ ...crawlForm })
    ElMessage.success('抓取任务已提交')
    createVisible.value = false
    window.setTimeout(async () => {
      await loadTasks()
      emit('data-changed')
    }, 1200)
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    creating.value = false
  }
}

function changeFeedbackFilter() {
  feedbackPage.value = 1
  loadFeedback()
}

function changeFeedbackPage(value) {
  feedbackPage.value = value
  loadFeedback()
}

function changeTaskPage(value) {
  taskPage.value = value
  loadTasks()
}

function handleTabChange(name) {
  activeTab.value = name
  if (name === 'tasks') loadTasks()
  if (name === 'data') loadMaintenance()
  if (name === 'quality') loadGaps()
}

async function authenticate() {
  authChecking.value = true
  try {
    await fetchTasks({ page: 1, size: 1 })
    authenticated.value = true
    await refreshAll()
    if (props.initialTab === 'quality') {
      activeTab.value = 'quality'
      await loadGaps()
    }
  } catch (error) {
    authenticated.value = false
    if (!getAdminToken()) {
      ElMessage.info('请输入管理员令牌后进入管理中心')
    } else {
      ElMessage.error(error.message)
    }
  } finally {
    authChecking.value = false
  }
}

async function saveToken() {
  setAdminToken(adminToken.value.trim())
  await authenticate()
}

function logout() {
  setAdminToken('')
  adminToken.value = ''
  authenticated.value = false
  ElMessage.success('已退出管理员会话')
}

function openCommunityEdit(row) {
  editingCommunity.value = row
  communityForm.buildYear = row.buildYear
  communityForm.avgPrice = row.avgPrice
  communityForm.address = row.address
  editVisible.value = true
}

async function saveCommunity() {
  editing.value = true
  try {
    await updateCommunity(editingCommunity.value.id, {
      ...communityForm,
      buildYear: communityForm.buildYear || null,
      avgPrice: communityForm.avgPrice || null
    })
    ElMessage.success('小区信息已更新并写入版本日志')
    editVisible.value = false
    await loadMaintenance()
    emit('data-changed')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    editing.value = false
  }
}

function triggerImport() {
  importInput.value?.click()
}

async function handleImportFile(event) {
  const file = event.target.files?.[0]
  if (!file) return
  importing.value = true
  try {
    const result = await importCommunityCsv(file)
    ElMessage.success(`导入完成：更新 ${result.updated || 0} 条，跳过 ${result.skipped || 0} 条`)
    if (result.errors?.length) {
      ElMessage.warning(result.errors[0])
    }
    await loadMaintenance()
    emit('data-changed')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    importing.value = false
    event.target.value = ''
  }
}

function triggerPriceImport() {
  priceImportInput.value?.click()
}

function triggerPropertyImport() {
  propertyImportInput.value?.click()
}

function triggerListingImport() {
  listingImportInput.value?.click()
}

function triggerRentImport() {
  rentImportInput.value?.click()
}

function triggerBuildYearImport() {
  buildYearImportInput.value?.click()
}

async function handlePropertyImportFile(event) {
  const file = event.target.files?.[0]
  if (!file) return
  importingProperty.value = true
  try {
    const result = await importPropertyProjects(file)
    ElMessage.success(`物业项目导入完成：${result.imported || 0} 条，匹配 ${result.matched || 0} 个小区`)
    await loadMaintenance()
    emit('data-changed')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    importingProperty.value = false
    event.target.value = ''
  }
}

async function handleListingImportFile(event) {
  const file = event.target.files?.[0]
  if (!file) return
  importingListing.value = true
  try {
    const result = await importHousingListings(file)
    ElMessage.success(`二手房源导入完成：${result.imported || 0} 条，匹配 ${result.matched || 0} 个小区`)
    await loadMaintenance()
    emit('data-changed')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    importingListing.value = false
    event.target.value = ''
  }
}

async function handleRentImportFile(event) {
  const file = event.target.files?.[0]
  if (!file) return
  importingRent.value = true
  try {
    const result = await importRentReferences(file)
    ElMessage.success(
      `租赁参考价导入完成：匹配 ${result.matched || 0} 个小区，新增 ${result.inserted || 0} 个，跳过 ${result.skipped || 0} 行`
    )
    await loadMaintenance()
    emit('data-changed')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    importingRent.value = false
    event.target.value = ''
  }
}

async function handleBuildYearImportFile(event) {
  const file = event.target.files?.[0]
  if (!file) return
  importingBuildYear.value = true
  try {
    const result = await importBuildYears(file)
    ElMessage.success(
      `竣工备案年份导入完成：匹配 ${result.matched || 0} 个小区，跳过 ${result.skipped || 0} 行`
    )
    await loadMaintenance()
    emit('data-changed')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    importingBuildYear.value = false
    event.target.value = ''
  }
}

async function handlePriceImportFile(event) {
  const file = event.target.files?.[0]
  if (!file) return
  importingPrices.value = true
  try {
    const result = await importReferencePrices(file)
    ElMessage.success(`成交参考价导入完成：匹配 ${result.matched || 0} 个小区，跳过 ${result.skipped || 0} 行`)
    await loadMaintenance()
    emit('data-changed')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    importingPrices.value = false
    event.target.value = ''
  }
}

function downloadImportTemplate() {
  const csv = 'name,address,avg_price,build_year\n'
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' })
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = 'community-price-template.csv'
  link.click()
  URL.revokeObjectURL(link.href)
}

function searchMaintenance() {
  maintenancePage.value = 1
  loadMaintenance()
}

function changeMaintenancePage(value) {
  maintenancePage.value = value
  loadMaintenance()
}

function rentTierLabel(row) {
  if (Number(row.rentHighRise) > 0) return '高层'
  if (Number(row.rentMultiStorey) > 0) return '多层'
  if (Number(row.rentLowDensity) > 0) return '低密度'
  return ''
}

function rentReferenceLabel(row) {
  if (!row.rentUnitPrice) return '待补充'
  const tier = rentTierLabel(row)
  return `${row.rentUnitPrice} 元/㎡/月${tier ? ` · ${tier}` : ''}`
}

onMounted(authenticate)

watch(
  () => props.initialTab,
  (tab) => {
    if (authenticated.value && tab === 'quality') {
      activeTab.value = 'quality'
      loadGaps()
    }
  }
)
</script>

<template>
  <div v-if="!authenticated" class="admin-login-page" v-loading="authChecking">
    <div class="admin-login-card">
      <div class="admin-login-icon">管</div>
      <span class="section-kicker">ADMIN ACCESS</span>
      <h2>管理员登录</h2>
      <p>输入服务器环境变量 `ADMIN_TOKEN` 对应的令牌，进入反馈审核、抓取任务和数据维护中心。</p>
      <el-input
        v-model="adminToken"
        type="password"
        show-password
        size="large"
        placeholder="请输入管理员令牌"
        @keyup.enter="saveToken"
      />
      <el-button type="primary" size="large" :loading="authChecking" @click="saveToken">
        进入管理中心
      </el-button>
      <small>本地开发若未配置令牌，可直接点击进入。</small>
    </div>
  </div>

  <div v-else class="admin-workspace" v-loading="loading">
    <div class="admin-heading">
      <div>
        <span class="section-kicker">DATA OPERATIONS</span>
        <h2>审核与任务中心</h2>
        <p>处理用户纠错、检查抓取结果，并依据查询热点持续运营数据。</p>
      </div>
      <el-button type="primary" size="large" @click="openCreateDialog">手动创建抓取</el-button>
    </div>

    <div class="admin-security-bar">
      <div>
        <strong>管理员令牌</strong>
        <span>后端启用鉴权时需要填写，令牌只保存在当前浏览器会话。</span>
      </div>
      <el-input
        v-model="adminToken"
        type="password"
        show-password
        clearable
        placeholder="X-Admin-Token"
        @keyup.enter="saveToken"
      />
      <el-button type="primary" plain @click="saveToken">应用令牌</el-button>
      <el-button text @click="logout">退出</el-button>
    </div>

    <div class="admin-metrics">
      <div>
        <span>待审核反馈</span>
        <strong>{{ pendingFeedback }}</strong>
      </div>
      <div>
        <span>本页成功任务</span>
        <strong>{{ successTasks }}</strong>
      </div>
      <div>
        <span>本页失败任务</span>
        <strong class="danger-text">{{ failedTasks }}</strong>
      </div>
      <div>
        <span>热门查询网格</span>
        <strong>{{ hotspots.length }}</strong>
      </div>
    </div>

    <el-tabs :model-value="activeTab" class="admin-tabs" @tab-change="handleTabChange">
      <el-tab-pane name="feedback">
        <template #label>
          用户反馈
          <span v-if="pendingFeedback" class="tab-count">{{ pendingFeedback }}</span>
        </template>
        <div class="toolbar-line">
          <el-radio-group v-model="feedbackStatus" @change="changeFeedbackFilter">
            <el-radio-button value="">全部</el-radio-button>
            <el-radio-button :value="0">待审核</el-radio-button>
            <el-radio-button :value="1">已通过</el-radio-button>
            <el-radio-button :value="2">已驳回</el-radio-button>
          </el-radio-group>
          <span class="muted">审核通过后将自动生成待执行抓取任务</span>
        </div>
        <el-table :data="feedback" stripe class="data-table" empty-text="暂无反馈记录">
          <el-table-column prop="id" label="ID" width="72" />
          <el-table-column label="反馈对象" width="110">
            <template #default="{ row }">
              <span :class="['type-chip', row.targetType === 1 ? 'bank' : 'community']">
                {{ targetLabels[row.targetType] || '未知' }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="content" label="反馈内容" min-width="260" show-overflow-tooltip />
          <el-table-column label="坐标" min-width="180">
            <template #default="{ row }">
              <span class="coordinate-text">{{ Number(row.lng || 0).toFixed(5) }}, {{ Number(row.lat || 0).toFixed(5) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="110">
            <template #default="{ row }">
              <el-tag :type="feedbackStatusMap[row.status]?.type" effect="light" round>
                {{ feedbackStatusMap[row.status]?.label }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createTime" label="提交时间" min-width="170">
            <template #default="{ row }">{{ row.createTime?.replace('T', ' ').slice(0, 19) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="210" fixed="right">
            <template #default="{ row }">
              <template v-if="row.status === 0">
                <el-button link type="warning" @click="showTriage(row)">智能分诊</el-button>
                <el-button link type="success" @click="audit(row, 1)">通过</el-button>
                <el-button link type="danger" @click="audit(row, 2)">驳回</el-button>
              </template>
              <span v-else class="muted">{{ row.auditNote || '已处理' }}</span>
            </template>
          </el-table-column>
        </el-table>
        <div class="pagination-row">
          <el-pagination
            background
            layout="prev, pager, next, total"
            :current-page="feedbackPage"
            :page-size="12"
            :total="feedbackTotal"
            @current-change="changeFeedbackPage"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane name="tasks">
        <template #label>抓取任务</template>
        <div class="task-layout">
          <section>
            <div class="toolbar-line">
              <span class="muted">持续左列展示任务状态、增量统计和失败原因</span>
              <el-button text type="primary" @click="loadTasks">刷新</el-button>
            </div>
            <el-table :data="tasks" stripe class="data-table" empty-text="暂无抓取任务">
              <el-table-column prop="id" label="ID" width="72" />
              <el-table-column label="区域中心" min-width="165">
                <template #default="{ row }">
                  {{ Number(row.centerLng || 0).toFixed(5) }}, {{ Number(row.centerLat || 0).toFixed(5) }}
                </template>
              </el-table-column>
              <el-table-column label="类型" width="90">
                <template #default="{ row }">{{ targetLabels[row.taskType] || '未知' }}</template>
              </el-table-column>
              <el-table-column label="触发方式" width="110">
                <template #default="{ row }">{{ triggerLabels[row.triggerType] || '其他' }}</template>
              </el-table-column>
              <el-table-column label="状态" width="105">
                <template #default="{ row }">
                  <el-tag :type="taskStatusMap[row.status]?.type" effect="light" round>
                    {{ taskStatusMap[row.status]?.label }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="结果" min-width="170">
                <template #default="{ row }">
                  <span v-if="row.status === 3" class="task-error" :title="row.errorMessage">
                    {{ row.errorMessage || '未知错误' }}
                  </span>
                  <span v-else>
                    新增 {{ row.insertedCount || 0 }} · 更新 {{ row.updatedCount || 0 }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="100" fixed="right">
                <template #default="{ row }">
                  <el-button
                    v-if="row.status === 0"
                    link
                    type="primary"
                    @click="executeTask(row)"
                  >
                    执行
                  </el-button>
                  <span v-else class="muted">—</span>
                </template>
              </el-table-column>
            </el-table>
            <div class="pagination-row">
              <el-pagination
                background
                layout="prev, pager, next, total"
                :current-page="taskPage"
                :page-size="12"
                :total="taskTotal"
                @current-change="changeTaskPage"
              />
            </div>
          </section>

          <aside class="hotspot-panel">
            <div class="insight-title">
              <span class="section-kicker">QUERY HOTSPOTS</span>
              <h3>查询热点</h3>
              <p>银行热点生成银行任务，小区热点生成小区任务；同一网格已有待执行任务时自动跳过。</p>
              <el-button
                type="primary"
                plain
                size="small"
                :loading="refreshingHotspots"
                @click="triggerHotspotRefresh"
              >
                按热点生成任务
              </el-button>
            </div>
            <div v-for="(hot, index) in hotspots" :key="hot.id" class="hotspot-row">
              <span class="hotspot-rank">{{ String(index + 1).padStart(2, '0') }}</span>
              <div>
                <b>{{ Number(hot.lng).toFixed(3) }}, {{ Number(hot.lat).toFixed(3) }}</b>
                <small>
                  <span :class="['type-chip', hot.targetType === 1 ? 'bank' : 'community']">
                    {{ targetLabels[hot.targetType] || '全部' }}
                  </span>
                  最近查询 {{ hot.lastQueryTime?.replace('T', ' ').slice(0, 16) }}
                </small>
              </div>
              <strong>{{ hot.queryCount }}</strong>
            </div>
            <el-empty v-if="!hotspots.length" description="查询后将在此积累热点" :image-size="64" />
          </aside>
        </div>
      </el-tab-pane>

      <el-tab-pane name="data">
        <template #label>数据维护</template>
        <div v-if="completenessRows.length" class="admin-completeness">
          <div class="insight-block-head">
            <span>关键字段完整率（实测）</span>
            <b>分子为已收录字段数，分母为当前总记录数</b>
          </div>
          <div class="completeness-grid">
            <div v-for="row in completenessRows" :key="row.name" class="bar-row completeness">
              <div class="bar-label">
                <span>{{ row.name }}</span>
                <b>{{ row.percent }}% <small>{{ row.present }}/{{ row.total }}</small></b>
              </div>
              <div class="bar-track"><i :style="{ width: `${Math.max(2, row.percent)}%` }"></i></div>
            </div>
          </div>
        </div>
        <div class="toolbar-line">
          <el-input
            v-model="maintenanceKeyword"
            clearable
            placeholder="搜索小区名称或地址"
            class="maintenance-search"
            @keyup.enter="searchMaintenance"
          />
          <el-button type="primary" @click="searchMaintenance">查询</el-button>
          <el-button :loading="importingPrices" @click="triggerPriceImport">导入成交参考价 CSV</el-button>
          <el-button :loading="importing" @click="triggerImport">导入均价/建成年份 CSV（人工）</el-button>
          <el-button :loading="importingProperty" @click="triggerPropertyImport">导入物业项目 CSV</el-button>
          <el-button :loading="importingListing" @click="triggerListingImport">导入二手房源 CSV</el-button>
          <el-button :loading="importingRent" @click="triggerRentImport">导入租赁参考价 CSV</el-button>
          <el-button :loading="importingBuildYear" @click="triggerBuildYearImport">导入竣工验收备案 CSV</el-button>
          <el-button link @click="downloadImportTemplate">下载模板</el-button>
          <input ref="priceImportInput" type="file" accept=".csv,text/csv" hidden @change="handlePriceImportFile" />
          <input ref="importInput" type="file" accept=".csv,text/csv" hidden @change="handleImportFile" />
          <input ref="propertyImportInput" type="file" accept=".csv,text/csv" hidden @change="handlePropertyImportFile" />
          <input ref="listingImportInput" type="file" accept=".csv,text/csv" hidden @change="handleListingImportFile" />
          <input ref="rentImportInput" type="file" accept=".csv,text/csv" hidden @change="handleRentImportFile" />
          <input ref="buildYearImportInput" type="file" accept=".csv,text/csv" hidden @change="handleBuildYearImportFile" />
          <span class="muted">建成年份来自住建局竣工验收备案，均价来自官方二手成交参考价；月租金、物业费不再维护</span>
        </div>
        <el-table
          v-loading="maintenanceLoading"
          :data="maintenanceRecords"
          stripe
          class="data-table"
          empty-text="暂无小区数据"
        >
          <el-table-column prop="id" label="ID" width="70" />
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
          <el-table-column label="建成年份" width="150">
            <template #default="{ row }">
              {{ row.buildYear || '待补充' }}
              <small v-if="row.buildYearSource" class="muted">{{ row.buildYearSource }}</small>
            </template>
          </el-table-column>
          <el-table-column label="均价" width="110">
            <template #default="{ row }">
              {{ row.avgPrice ? Math.round(row.avgPrice / 10000) + ' 万/㎡' : '待补充' }}
            </template>
          </el-table-column>
          <el-table-column label="租赁参考价" width="150">
            <template #default="{ row }">
              {{ rentReferenceLabel(row) }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="100" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openCommunityEdit(row)">编辑</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="pagination-row">
          <el-pagination
            background
            layout="prev, pager, next, total"
            :current-page="maintenancePage"
            :page-size="12"
            :total="maintenanceTotal"
            @current-change="changeMaintenancePage"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane name="quality">
        <template #label>数据质量</template>
        <div class="toolbar-line">
          <el-select
            v-model="gapType"
            clearable
            placeholder="全部设施类型"
            style="width: 180px"
            @change="changeGapType"
          >
            <el-option
              v-for="item in gapTypeOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
          <el-button :loading="gapLoading" @click="loadGaps">刷新待补列表</el-button>
          <el-button :loading="batchGeocoding" @click="batchLocateGaps">批量定位当前页</el-button>
          <el-button @click="exportGaps">导出缺口 CSV</el-button>
          <span class="muted">待补坐标记录；点击“重新定位”会调用高德地理编码并写回坐标</span>
        </div>
        <el-table
          v-loading="gapLoading"
          :data="gaps"
          stripe
          class="data-table"
          empty-text="当前没有待补坐标记录"
        >
          <el-table-column prop="label" label="类型" width="110" />
          <el-table-column prop="name" label="名称" min-width="200" show-overflow-tooltip />
          <el-table-column prop="address" label="地址" min-width="280" show-overflow-tooltip>
            <template #default="{ row }">{{ row.address || '地址暂无' }}</template>
          </el-table-column>
          <el-table-column prop="district" label="区域" width="100">
            <template #default="{ row }">{{ row.district || '—' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                :loading="geocodingId === row.type + '-' + row.id"
                @click="locateGap(row)"
              >
                重新定位
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="pagination-row">
          <el-pagination
            background
            layout="prev, pager, next, total"
            :current-page="gapPage"
            :page-size="20"
            :total="gapTotal"
            @current-change="(value) => { gapPage = value; loadGaps() }"
          />
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="createVisible" title="创建区域抓取任务" width="540px">
      <el-alert
        title="任务将调用高德官方 Web 服务 API；未配置 AMAP_SERVER_KEY 时，任务会记录明确的失败原因。"
        type="info"
        :closable="false"
        show-icon
        class="dialog-alert"
      />
      <el-form ref="crawlFormRef" :model="crawlForm" :rules="crawlRules" label-position="top">
        <div class="form-grid">
          <el-form-item label="中心经度" prop="lng">
            <el-input-number v-model="crawlForm.lng" :precision="6" :step="0.001" controls-position="right" />
          </el-form-item>
          <el-form-item label="中心纬度" prop="lat">
            <el-input-number v-model="crawlForm.lat" :precision="6" :step="0.001" controls-position="right" />
          </el-form-item>
        </div>
        <div class="form-grid">
          <el-form-item label="抓取半径（米）" prop="radius">
            <el-input-number v-model="crawlForm.radius" :min="100" :max="5000" :step="100" controls-position="right" />
          </el-form-item>
          <el-form-item label="任务类型">
            <el-select v-model="crawlForm.taskType">
              <el-option label="银行网点" :value="1" />
              <el-option label="住宅小区" :value="2" />
              <el-option label="全部类型" :value="3" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="检索关键词">
          <el-input v-model="crawlForm.keyword" placeholder="例如：银行、小区" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCrawlTask">创建并执行</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="editVisible" title="维护小区业务信息" width="540px">
      <div class="dialog-heading" v-if="editingCommunity">
        <span class="dialog-icon">编</span>
        <div>
          <h3>{{ editingCommunity.name }}</h3>
          <p>修改会立即反映到列表、地图和统计，并写入数据更新日志。</p>
        </div>
      </div>
      <el-form label-position="top" class="maintenance-form">
        <el-form-item label="地址">
          <el-input v-model="communityForm.address" />
        </el-form-item>
        <div class="form-grid">
          <el-form-item label="建成年份">
            <el-input-number
              v-model="communityForm.buildYear"
              :min="1900"
              :max="2100"
              controls-position="right"
            />
          </el-form-item>
          <el-form-item label="参考均价（元/㎡）">
            <el-input-number
              v-model="communityForm.avgPrice"
              :min="0"
              :step="1000"
              controls-position="right"
            />
          </el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editing" @click="saveCommunity">保存修改</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="triageVisible" title="AI 反馈智能分诊" width="520px">
      <div v-loading="triageLoading" class="triage-panel">
        <template v-if="triageResult">
          <div class="triage-mode">
            {{ triageResult.mode === 'AI_MODEL' ? '大模型分析' : '规则兜底分析' }}
          </div>
          <div class="triage-target">
            <strong>反馈 #{{ triageTarget?.id }}</strong>
            <p>{{ triageTarget?.content }}</p>
          </div>
          <div class="triage-grid">
            <div>
              <span>问题类型</span>
              <strong>{{ triageResult.category }}</strong>
            </div>
            <div>
              <span>建议优先级</span>
              <strong :class="['priority', triageResult.priority]">
                {{ triageResult.priority }}
              </strong>
            </div>
          </div>
          <div class="triage-action">
            <span>建议处理动作</span>
            <p>{{ triageResult.suggestedAction }}</p>
          </div>
        </template>
      </div>
      <template #footer>
        <el-button @click="triageVisible = false">关闭</el-button>
        <el-button
          v-if="triageTarget?.status === 0"
          type="primary"
          @click="triageVisible = false; audit(triageTarget, 1)"
        >
          采纳并审核通过
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

