<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import AMapLoader from '@amap/amap-jsapi-loader'
import { ElMessage } from 'element-plus'
import {
  autoCrawlArea,
  fetchAutoCrawlTask,
  fetchBanks,
  fetchCityFacilitiesMap,
  fetchCommunities
} from '../api'

const props = defineProps({
  stats: {
    type: Object,
    required: true
  },
  focusRecord: {
    type: Object,
    default: null
  },
  queryFocus: {
    type: Object,
    default: null
  }
})
const emit = defineEmits(['feedback', 'pick-location', 'data-changed', 'open-query'])

const mapElement = ref()
const loading = ref(false)
const amapReady = ref(false)
const mapFailed = ref(false)
const boxSelecting = ref(false)
const crawling = ref(false)
const viewportLoading = ref(false)
const autoCrawling = ref(false)
const selected = ref(null)
const mapBanks = ref([])
const mapCommunities = ref([])
const mapFacilities = ref([])
const selectedFacility = ref(null)
const facilityTypes = ref(['bus_stop'])
const viewportTotalBanks = ref(0)
const viewportTotalCommunities = ref(0)
const viewportLabel = ref('')
const layerState = reactive({ banks: true, communities: true, facilities: false })
const MAP_DETAIL_ZOOM = 16
const CLUSTER_SLOT_STEP = 34
let clusterCellSlots = new Map()
function clusterCellSize(zoom) {
  return Math.max(0.0006, 0.05 / Math.pow(2, Math.max(0, zoom - 12)))
}
function resetClusterSlots() {
  clusterCellSlots = new Map()
}
function clusterSlotOffset(cellKey, layerKey) {
  if (!clusterCellSlots.has(cellKey)) clusterCellSlots.set(cellKey, new Map())
  const slots = clusterCellSlots.get(cellKey)
  if (!slots.has(layerKey)) {
    const used = new Set(slots.values())
    let index = 0
    while (used.has(index)) index += 1
    slots.set(layerKey, index)
  }
  const index = slots.get(layerKey)
  if (!index) return { x: 0, y: 0 }
  const positions = [
    { x: 0, y: 0 },
    { x: -CLUSTER_SLOT_STEP, y: 0 },
    { x: CLUSTER_SLOT_STEP, y: 0 },
    { x: 0, y: -CLUSTER_SLOT_STEP },
    { x: 0, y: CLUSTER_SLOT_STEP },
    { x: -CLUSTER_SLOT_STEP, y: -CLUSTER_SLOT_STEP },
    { x: CLUSTER_SLOT_STEP, y: -CLUSTER_SLOT_STEP },
    { x: -CLUSTER_SLOT_STEP, y: CLUSTER_SLOT_STEP },
    { x: CLUSTER_SLOT_STEP, y: CLUSTER_SLOT_STEP }
  ]
  return positions[index] || { x: 0, y: 0 }
}
const facilityTypeOptions = [
  { value: 'bus_stop', label: '公交站', shortLabel: '公交站', icon: '公', color: '#2f7d8a' },
  { value: 'parking_lot', label: '停车场', shortLabel: '停车场', icon: 'P', color: '#3b6ea5' },
  { value: 'community_health_station', label: '社康', shortLabel: '社康', icon: '医', color: '#c47a2c' },
  { value: 'kindergarten', label: '幼儿园', shortLabel: '幼儿园', icon: '幼', color: '#b25d8f' },
  { value: 'school', label: '学校', shortLabel: '学校', icon: '学', color: '#6a8f3a' },
  { value: 'district_medical_institution', label: '医院/诊所', shortLabel: '医院', icon: '医', color: '#c54a43' },
  { value: 'housing_project', label: '保障房', shortLabel: '保障房', icon: '保', color: '#8a6d3b' }
]
let map = null
let markers = []
let facilityMarkers = []
let mouseTool = null
let mapResizeObserver = null
let viewportTimer = null
let viewportRequestId = 0
let facilityRequestId = 0
let pendingQueryFocus = null
let suppressViewportUntil = 0
let suppressFacilityUntil = 0
const autoCrawlAttempted = new Set()

const amapKey = import.meta.env.VITE_AMAP_KEY
const securityCode = import.meta.env.VITE_AMAP_SECURITY_CODE

const taggedRecords = computed(() => {
  const result = []
  if (layerState.banks) {
    result.push(
      ...mapBanks.value.map((item) => ({
        ...item,
        kind: 'bank',
        targetType: 1,
        serviceLabel: item.serviceType || '银行网点'
      }))
    )
  }
  if (layerState.communities) {
    result.push(
      ...mapCommunities.value.map((item) => ({
        ...item,
        kind: 'community',
        targetType: 2,
        serviceLabel: item.avgPrice
          ? `${Math.round(item.avgPrice / 10000)}万/㎡`
          : (item.rentUnitPrice ? `租 ${item.rentUnitPrice} 元/㎡/月` : '住宅小区')
      }))
    )
  }
  const seen = new Set()
  return result.filter((item) => {
    const lng = Number(item.lng)
    const lat = Number(item.lat)
    if (!Number.isFinite(lng) || !Number.isFinite(lat)) return false
    const key = [
      item.kind,
      item.name || '',
      lng.toFixed(4),
      lat.toFixed(4)
    ].join('|')
    if (seen.has(key)) return false
    seen.add(key)
    return true
  })
})

const bounds = computed(() => {
  if (!taggedRecords.value.length) {
    return { minLng: 114.04, maxLng: 114.09, minLat: 22.52, maxLat: 22.56 }
  }
  const lngs = taggedRecords.value.map((item) => Number(item.lng))
  const lats = taggedRecords.value.map((item) => Number(item.lat))
  const raw = {
    minLng: Math.min(...lngs),
    maxLng: Math.max(...lngs),
    minLat: Math.min(...lats),
    maxLat: Math.max(...lats)
  }
  const paddingLng = Math.max((raw.maxLng - raw.minLng) * 0.18, 0.006)
  const paddingLat = Math.max((raw.maxLat - raw.minLat) * 0.18, 0.006)
  return {
    minLng: raw.minLng - paddingLng,
    maxLng: raw.maxLng + paddingLng,
    minLat: raw.minLat - paddingLat,
    maxLat: raw.maxLat + paddingLat
  }
})

const mapPoints = computed(() => {
  const box = bounds.value
  const width = box.maxLng - box.minLng || 1
  const height = box.maxLat - box.minLat || 1
  return taggedRecords.value.map((item) => ({
    ...item,
    x: ((Number(item.lng) - box.minLng) / width) * 100,
    y: 100 - ((Number(item.lat) - box.minLat) / height) * 100
  }))
})

const selectedPosition = computed(() => mapPoints.value.find((item) => sameItem(item, selected.value)))

const visibleBanks = computed(() => (layerState.banks ? mapBanks.value : []))
const visibleCommunities = computed(() => (layerState.communities ? mapCommunities.value : []))
function facilityOption(type) {
  return facilityTypeOptions.find((item) => item.value === type) || facilityTypeOptions[0]
}

const facilityTypeCounts = computed(() => {
  const counts = {}
  mapFacilities.value.forEach((item) => {
    counts[item.facilityType] = (counts[item.facilityType] || 0) + 1
  })
  return facilityTypes.value
    .map((type) => ({ ...facilityOption(type), count: counts[type] || 0 }))
    .filter((item) => item.count > 0)
})

const facilitySidebarRecords = computed(() => {
  const groups = facilityTypes.value.map((type) =>
    mapFacilities.value.filter((item) => item.facilityType === type)
  )
  if (!groups.length) return []
  const perType = Math.max(2, Math.floor(30 / groups.length))
  const rows = []
  for (let index = 0; index < perType; index += 1) {
    for (const group of groups) {
      if (group[index]) rows.push(group[index])
    }
  }
  return rows.slice(0, 30)
})

function sameItem(a, b) {
  return Boolean(a && b && a.kind === b.kind && a.id === b.id)
}

function rentTierDetail(item) {
  const parts = []
  if (Number(item.rentLowDensity) > 0) parts.push(`低密度 ${item.rentLowDensity}`)
  if (Number(item.rentMultiStorey) > 0) parts.push(`多层 ${item.rentMultiStorey}`)
  if (Number(item.rentHighRise) > 0) parts.push(`高层 ${item.rentHighRise}`)
  return parts.join(' · ')
}

function selectRecord(record) {
  selected.value = record
  selectedFacility.value = null
  if (map && amapReady.value) {
    map.setCenter([Number(record.lng), Number(record.lat)])
  }
}

function applyFocusRecord(record) {
  if (!record || !map || !amapReady.value) return
  const target = taggedRecords.value.find((item) => sameItem(item, record)) || record
  selected.value = target
  selectedFacility.value = null
  if (Number.isFinite(Number(target.lng)) && Number.isFinite(Number(target.lat))) {
    map.setZoomAndCenter(16, [Number(target.lng), Number(target.lat)])
  }
}

function openFeedback(record = selected.value) {
  emit('feedback', record)
}

function confirmCurrentLocation() {
  if (!map || !amapReady.value) {
    ElMessage.info('地图加载完成后才能确定当前位置')
    return
  }
  const center = map.getCenter()
  emit('pick-location', {
    lng: center.getLng(),
    lat: center.getLat()
  })
}

async function crawlCurrentArea() {
  if (!map || !amapReady.value) {
    ElMessage.info('地图加载完成后才能抓取当前区域')
    return
  }
  crawling.value = true
  try {
    const center = map.getCenter()
    await runAutoCrawl(center.getLng(), center.getLat(), 1500, false)
  } finally {
    crawling.value = false
  }
}

function startAreaSelect() {
  if (!amapReady.value || !mouseTool) {
    ElMessage.info('框选功能仅在高德地图加载后可用')
    return
  }
  boxSelecting.value = true
  mouseTool.rectangle({
    strokeColor: '#176b50',
    strokeOpacity: 0.85,
    strokeWeight: 2,
    fillColor: '#176b50',
    fillOpacity: 0.12
  })
  mouseTool.once('draw', (event) => {
    const bounds = event.obj.getBounds()
    const southWest = bounds.getSouthWest()
    const northEast = bounds.getNorthEast()
    boxSelecting.value = false
    map.remove(event.obj)
    loadViewportData({
      minLng: southWest.lng,
      maxLng: northEast.lng,
      minLat: southWest.lat,
      maxLat: northEast.lat
    })
  })
}

function clearAreaFilter() {
  boxSelecting.value = false
  mouseTool?.close(true)
  loadViewportData()
}

function selectFacilityFromList(item) {
  const option = facilityOption(item.facilityType)
  selected.value = null
  selectedFacility.value = {
    ...item,
    facilityLabel: option.label
  }
  if (map && Number.isFinite(Number(item.lng)) && Number.isFinite(Number(item.lat))) {
    map.setZoomAndCenter(17, [Number(item.lng), Number(item.lat)])
  }
}

function openAreaQuery() {
  if (!map || !amapReady.value) return
  const bounds = map.getBounds()
  if (!bounds) return
  const southWest = bounds.getSouthWest()
  const northEast = bounds.getNorthEast()
  const entity = layerState.banks && !layerState.communities ? 'bank' : 'community'
  emit('open-query', {
    entity,
    bounds: {
      minLng: southWest.lng,
      maxLng: northEast.lng,
      minLat: southWest.lat,
      maxLat: northEast.lat
    }
  })
}

function applyQueryFocus(payload) {
  if (!payload?.records?.length) return
  if (!map || !amapReady.value) {
    pendingQueryFocus = payload
    return
  }
  suppressViewportUntil = Date.now() + 1800
  const records = payload.records
    .filter((item) => Number.isFinite(Number(item.lng)) && Number.isFinite(Number(item.lat)))
    .map((item) => ({
      ...item,
      kind: item.kind || (payload.mode === 'banks' ? 'bank' : 'community'),
      targetType: item.targetType || (payload.mode === 'banks' ? 1 : 2),
      serviceLabel: item.serviceType
        || (item.avgPrice ? `${Math.round(item.avgPrice / 10000)}万/㎡` : '查询结果')
    }))
  if (!records.length) return
  if (payload.mode === 'facility') {
    suppressFacilityUntil = Date.now() + 1800
    const facilityType = payload.facilityType || records[0].facilityType || 'bus_stop'
    facilityTypes.value = [facilityType]
    mapFacilities.value = records.map((item) => ({ ...item, facilityType }))
    layerState.facilities = true
    resetClusterSlots()
    renderMarkers(false)
    viewportLabel.value = `查询结果 ${records.length} 条`
    renderFacilityMarkers()
    nextTick(() => {
      if (facilityMarkers.length && map) {
        map.setFitView(facilityMarkers, false, [80, 80, 80, 80], 18)
      }
    })
    return
  }
  mapBanks.value = records.filter((item) => item.kind === 'bank')
  mapCommunities.value = records.filter((item) => item.kind === 'community')
  layerState.banks = mapBanks.value.length > 0
  layerState.communities = mapCommunities.value.length > 0
  viewportLabel.value = `查询结果 ${records.length} 条`
  resetClusterSlots()
  renderMarkers(false)
  nextTick(() => {
    if (markers.length && map) {
      map.setFitView(markers, false, [80, 80, 80, 80], 18)
    }
  })
}

function markerContent(record) {
  return `<div class="map-marker ${record.kind}">
    <span></span>
    <b>${record.kind === 'bank' ? '银' : '住'}</b>
  </div>`
}

async function runAutoCrawl(lng, lat, radius = 1500, silent = false) {
  if (autoCrawling.value) return
  autoCrawling.value = true
  try {
    if (!silent) {
      ElMessage.info('当前视野暂无数据，正在自动从高德补充当前区域…')
    }
    const task = await autoCrawlArea(lng, lat, radius)
    for (let attempt = 0; attempt < 30; attempt += 1) {
      await new Promise((resolve) => window.setTimeout(resolve, 2000))
      const detail = await fetchAutoCrawlTask(task.id)
      if (detail.status === 2) {
        if (!silent) {
          ElMessage.success(`当前区域已补充：新增 ${detail.insertedCount || 0} 条`)
        }
        await loadViewportData()
        emit('data-changed')
        return
      }
      if (detail.status === 3) {
        if (!silent) {
          ElMessage.error(detail.errorMessage || '当前区域补充失败')
        }
        return
      }
    }
  } catch (error) {
    if (!silent && !String(error.message || '').includes('刚刚更新')) {
      ElMessage.warning(error.message)
    }
  } finally {
    autoCrawling.value = false
  }
}

async function loadViewportData(explicitBounds) {
  if (!map || !amapReady.value) return
  if (Date.now() < suppressViewportUntil) return
  const bounds = explicitBounds || map.getBounds()
  if (!bounds) return
  const southWest = bounds.getSouthWest ? bounds.getSouthWest() : bounds
  const northEast = bounds.getNorthEast ? bounds.getNorthEast() : bounds
  const params = {
    minLng: Number(southWest.lng ?? explicitBounds?.minLng),
    maxLng: Number(northEast.lng ?? explicitBounds?.maxLng),
    minLat: Number(southWest.lat ?? explicitBounds?.minLat),
    maxLat: Number(northEast.lat ?? explicitBounds?.maxLat),
    page: 1,
    size: 100
  }
  const requestId = ++viewportRequestId
  viewportLoading.value = true
  try {
    const [bankPage, communityPage] = await Promise.all([
      fetchBanks(params),
      fetchCommunities(params)
    ])
    if (requestId !== viewportRequestId) return
    mapBanks.value = bankPage?.records || []
    mapCommunities.value = communityPage?.records || []
    viewportTotalBanks.value = bankPage?.total || 0
    viewportTotalCommunities.value = communityPage?.total || 0
    const labelParts = []
    if (layerState.banks) {
      labelParts.push(`银行 ${mapBanks.value.length}/${viewportTotalBanks.value}`)
    }
    if (layerState.communities) {
      labelParts.push(`小区 ${mapCommunities.value.length}/${viewportTotalCommunities.value}`)
    }
    viewportLabel.value = `当前视野${labelParts.length ? ' ' + labelParts.join(' · ') : ''}`
    resetClusterSlots()
    renderMarkers(false)
    if (layerState.facilities) {
      loadFacilityMarkers(params)
    }

    if (!layerState.facilities
        && viewportTotalBanks.value === 0 && viewportTotalCommunities.value === 0) {
      const center = map.getCenter()
      const gridKey = `${center.getLng().toFixed(2)}:${center.getLat().toFixed(2)}`
      if (!autoCrawlAttempted.has(gridKey)) {
        autoCrawlAttempted.add(gridKey)
        runAutoCrawl(center.getLng(), center.getLat(), 1500, false)
      }
    }
  } catch (error) {
    if (requestId === viewportRequestId) {
      ElMessage.error(error.message)
    }
  } finally {
    if (requestId === viewportRequestId) {
      viewportLoading.value = false
    }
  }
}

function scheduleViewportLoad() {
  window.clearTimeout(viewportTimer)
  if (Date.now() < suppressViewportUntil) return
  viewportTimer = window.setTimeout(() => loadViewportData(), 280)
}

function renderMarkers(fitView = false) {
  if (!map || !amapReady.value) return
  markers.forEach((marker) => marker.setMap(null))
  markers = []
  const zoom = map.getZoom()
  const useClusters = zoom < MAP_DETAIL_ZOOM
  const cellSize = clusterCellSize(zoom)
  const coordinateBuckets = new Map()
  if (!useClusters) {
    taggedRecords.value.forEach((record) => {
      const key = `${Number(record.lng).toFixed(5)}:${Number(record.lat).toFixed(5)}`
      if (!coordinateBuckets.has(key)) {
        coordinateBuckets.set(key, [])
      }
      coordinateBuckets.get(key).push(record)
    })
  }

  const groups = new Map()
  taggedRecords.value.forEach((record, index) => {
    const lng = Number(record.lng)
    const lat = Number(record.lat)
    if (!Number.isFinite(lng) || !Number.isFinite(lat)) return
    const key = useClusters
      ? `${Math.round(lng / cellSize)}:${Math.round(lat / cellSize)}:${record.kind}`
      : `single-${index}`
    if (!groups.has(key)) groups.set(key, [])
    groups.get(key).push(record)
  })

  const cellGroups = new Map()
  groups.forEach((group, key) => {
    const cellKey = useClusters ? key.split(':').slice(0, 2).join(':') : key
    if (!cellGroups.has(cellKey)) cellGroups.set(cellKey, [])
    cellGroups.get(cellKey).push(group)
  })

  cellGroups.forEach((entries, cellKey) => {
    entries.forEach((group) => {
      const record = group[0]
      const offset = useClusters
        ? clusterSlotOffset(cellKey, record.kind)
        : { x: 0, y: 0 }
      if (useClusters) {
        const center = [
          group.reduce((sum, item) => sum + Number(item.lng), 0) / group.length,
          group.reduce((sum, item) => sum + Number(item.lat), 0) / group.length
        ]
        const marker = new window.AMap.Marker({
          position: center,
          title: `${group.length} 个${record.kind === 'bank' ? '银行' : '小区'}`,
          content: `<div class="map-cluster ${record.kind}"><b>${group.length}</b></div>`,
          offset: new window.AMap.Pixel(-18 + offset.x, -18 + offset.y),
          zIndex: record.kind === 'bank' ? 132 : 128
        })
        marker.on('click', () => {
          map.setZoomAndCenter(Math.min(18, map.getZoom() + 2), center)
        })
        marker.setMap(map)
        markers.push(marker)
        return
      }

      const bucketKey = `${Number(record.lng).toFixed(5)}:${Number(record.lat).toFixed(5)}`
      const bucket = coordinateBuckets.get(bucketKey) || [record]
      const bucketIndex = bucket.findIndex((item) => sameItem(item, record))
      const radius = bucket.length <= 2 ? 16 : 22
      const angle = (Math.PI * 2 * Math.max(0, bucketIndex)) / bucket.length - Math.PI / 2
      const offsetX = bucket.length > 1 ? Math.cos(angle) * radius : 0
      const offsetY = bucket.length > 1 ? Math.sin(angle) * radius : 0
      const marker = new window.AMap.Marker({
        position: [Number(record.lng), Number(record.lat)],
        title: record.name,
        content: markerContent(record),
        offset: new window.AMap.Pixel(-14 + offsetX, -14 + offsetY),
        zIndex: record.kind === 'bank' ? 120 : 110
      })
      marker.on('click', () => {
        selected.value = record
      })
      marker.setMap(map)
      markers.push(marker)
    })
  })

  if (fitView && taggedRecords.value.length) {
    map.setFitView(markers, false, [70, 70, 70, 70], 15)
  }
}

async function loadFacilityMarkers(params) {
  if (Date.now() < suppressFacilityUntil) return
  if (!map || !amapReady.value || !layerState.facilities) {
    clearFacilityMarkers()
    return
  }
  const selectedTypes = facilityTypes.value
  const requestId = ++facilityRequestId
  if (!selectedTypes.length) {
    clearFacilityMarkers()
    return
  }
  const perTypeLimit = Math.max(20, Math.floor(200 / selectedTypes.length))
  try {
    const pages = await Promise.all(selectedTypes.map((type) => fetchCityFacilitiesMap({
      type,
      minLng: params.minLng,
      maxLng: params.maxLng,
      minLat: params.minLat,
      maxLat: params.maxLat,
      limit: perTypeLimit
    })))
    if (requestId !== facilityRequestId) return
    const merged = []
    pages.forEach((rows, index) => {
      const type = selectedTypes[index]
      if (type === 'bank_reference') return
      ;(rows || []).forEach((row) => merged.push({ ...row, facilityType: type }))
    })
    const seen = new Set()
    const unique = []
    for (const item of merged) {
      const key = [
        item.facilityType,
        item.name || '',
        Number(item.lng).toFixed(4),
        Number(item.lat).toFixed(4)
      ].join('|')
      if (seen.has(key)) continue
      seen.add(key)
      unique.push(item)
    }
    mapFacilities.value = unique.slice(0, 200)
    viewportLabel.value = viewportLabel.value.replace(/ · 配套 \d+$/, '') +
      ` · 配套 ${mapFacilities.value.length}`
    renderFacilityMarkers()
  } catch (error) {
    if (requestId === facilityRequestId) {
      mapFacilities.value = []
      clearFacilityMarkers()
      ElMessage.error(error.message)
    }
  }
}

function reloadFacilityLayer() {
  if (Date.now() < suppressFacilityUntil) return
  if (!map || !amapReady.value) return
  if (!layerState.facilities) {
    clearFacilityMarkers()
    return
  }
  const bounds = map.getBounds()
  if (!bounds) return
  const southWest = bounds.getSouthWest()
  const northEast = bounds.getNorthEast()
  loadFacilityMarkers({
    minLng: southWest.lng,
    maxLng: northEast.lng,
    minLat: southWest.lat,
    maxLat: northEast.lat
  })
}

function clearFacilityMarkers() {
  removeFacilityMarkers()
  mapFacilities.value = []
  selectedFacility.value = null
  viewportLabel.value = viewportLabel.value.replace(/ · 配套 \d+$/, '')
}

function removeFacilityMarkers() {
  facilityMarkers.forEach((marker) => marker.setMap(null))
  facilityMarkers = []
}

function renderFacilityMarkers() {
  removeFacilityMarkers()
  if (!map || !amapReady.value || !layerState.facilities) return
  const zoom = map.getZoom()
  const useClusters = zoom < MAP_DETAIL_ZOOM
  const cellSize = clusterCellSize(zoom)
  const groups = new Map()
  mapFacilities.value.forEach((item) => {
    const lng = Number(item.lng)
    const lat = Number(item.lat)
    if (!Number.isFinite(lng) || !Number.isFinite(lat)) return
    const type = item.facilityType || 'facility'
    const key = useClusters
      ? `${Math.round(lng / cellSize)}:${Math.round(lat / cellSize)}:${type}`
      : `single-${type}-${item.id}`
    if (!groups.has(key)) groups.set(key, [])
    groups.get(key).push({ ...item, lng, lat })
  })

  const cellGroups = new Map()
  groups.forEach((group, key) => {
    const cellKey = useClusters ? key.split(':').slice(0, 2).join(':') : key
    if (!cellGroups.has(cellKey)) cellGroups.set(cellKey, [])
    cellGroups.get(cellKey).push(group)
  })

  cellGroups.forEach((entries, cellKey) => {
    entries.forEach((group) => {
      const option = facilityOption(group[0].facilityType)
      const offset = useClusters
        ? clusterSlotOffset(cellKey, `facility:${group[0].facilityType || 'facility'}`)
        : { x: 0, y: 0 }
      const center = [
        group.reduce((sum, item) => sum + item.lng, 0) / group.length,
        group.reduce((sum, item) => sum + item.lat, 0) / group.length
      ]

      if (!useClusters) {
        const item = group[0]
        const label = option.shortLabel || option.label
        const width = Math.max(34, label.length * 11 + 18)
        const marker = new window.AMap.Marker({
          position: [item.lng, item.lat],
          title: `${option.label} · ${item.name}`,
          content: `<div class="map-facility-pill" style="--facility-color:${option.color}"><i></i>${label}</div>`,
          offset: new window.AMap.Pixel(-width / 2, -12),
          zIndex: 150
        })
        marker.on('click', () => {
          selected.value = null
          selectedFacility.value = {
            ...item,
            facilityType: item.facilityType,
            facilityLabel: option.label
          }
        })
        marker.setMap(map)
        facilityMarkers.push(marker)
        return
      }

      const marker = new window.AMap.Marker({
        position: center,
        title: `${group.length} 个${option.label}`,
        content: `<div class="map-cluster facility" style="background:${option.color}"><b>${group.length}</b></div>`,
        offset: new window.AMap.Pixel(-18 + offset.x, -18 + offset.y),
        zIndex: 145
      })
      marker.on('click', () => {
        map.setZoomAndCenter(Math.min(18, map.getZoom() + 2), center)
      })
      marker.setMap(map)
      facilityMarkers.push(marker)
    })
  })
}

async function initAmap() {
  if (!amapKey || !mapElement.value) return
  loading.value = true
  mapFailed.value = false
  try {
    window._AMapSecurityConfig = { securityJsCode: securityCode || '' }
    const AMap = await AMapLoader.load({
      key: amapKey,
      version: '2.0',
      plugins: ['AMap.Scale', 'AMap.ToolBar', 'AMap.MouseTool']
    })
    window.AMap = AMap
    map = new AMap.Map(mapElement.value, {
      zoom: 14,
      center: [114.06, 22.54],
      mapStyle: 'amap://styles/whitesmoke',
      viewMode: '2D',
      features: ['bg', 'road', 'building']
    })
    map.addControl(new AMap.Scale())
    map.addControl(new AMap.ToolBar({ position: { right: '18px', bottom: '24px' } }))
    mouseTool = new AMap.MouseTool(map)
    map.on('moveend', scheduleViewportLoad)
    map.on('zoomend', scheduleViewportLoad)
    if (window.ResizeObserver && mapElement.value) {
      mapResizeObserver?.disconnect()
      mapResizeObserver = new ResizeObserver(() => map?.resize())
      mapResizeObserver.observe(mapElement.value)
    }
    amapReady.value = true
    await nextTick()
    map.resize()
    window.setTimeout(() => map?.resize(), 180)
    await loadViewportData()
    if (pendingQueryFocus) {
      const pending = pendingQueryFocus
      pendingQueryFocus = null
      applyQueryFocus(pending)
    }
    if (props.focusRecord) {
      applyFocusRecord(props.focusRecord)
    }
  } catch (error) {
    console.warn('AMap initialization failed, fallback map is used.', error)
    ElMessage.warning('高德地图加载失败，已切换为示意地图')
    amapReady.value = false
    mapFailed.value = true
  } finally {
    loading.value = false
  }
}

watch(
  () => [layerState.banks, layerState.communities],
  () => renderMarkers(false),
  { deep: true }
)

watch(
  () => layerState.facilities,
  (enabled) => {
    if (enabled) {
      reloadFacilityLayer()
    } else {
      clearFacilityMarkers()
      viewportLabel.value = viewportLabel.value.replace(/ · 配套 \d+$/, '')
    }
  }
)

watch(
  () => facilityTypes.value,
  () => {
    if (layerState.facilities) reloadFacilityLayer()
  },
  { deep: true }
)

watch(
  () => props.focusRecord,
  (record) => {
    if (record) applyFocusRecord(record)
  },
  { deep: true }
)

watch(
  () => props.queryFocus,
  (payload) => applyQueryFocus(payload),
  { deep: true, immediate: true }
)

onMounted(initAmap)
onBeforeUnmount(() => {
  window.clearTimeout(viewportTimer)
  mapResizeObserver?.disconnect()
  mapResizeObserver = null
  markers.forEach((marker) => marker.setMap(null))
  markers = []
  facilityMarkers.forEach((marker) => marker.setMap(null))
  facilityMarkers = []
  map?.destroy()
  map = null
})
</script>

<template>
  <div class="map-workspace">
    <div class="map-stage">
      <div class="map-toolbar">
        <div>
          <span class="section-kicker">EXPLORE THE NEIGHBORHOOD</span>
          <h2>周边信息地图</h2>
        </div>
        <div class="map-control-stack">
          <div class="map-area-actions" v-if="amapReady">
            <el-button size="small" :loading="boxSelecting" @click="startAreaSelect">
              {{ boxSelecting ? '请在地图拖拽框选' : '框选区域' }}
            </el-button>
            <el-button size="small" @click="openAreaQuery">查看此区域列表</el-button>
            <el-button size="small" text @click="clearAreaFilter">清除筛选</el-button>
          </div>
        </div>
      </div>

      <div v-if="amapKey && !mapFailed" ref="mapElement" class="amap-container"></div>
      <div v-if="loading" class="map-loading-pill">
        <span class="map-loading-dot"></span> 地图加载中…
      </div>
      <button
        v-if="amapKey && !mapFailed && amapReady"
        class="map-crawl-area"
        type="button"
        :disabled="crawling"
        @click="crawlCurrentArea"
      >
        <span>{{ crawling ? '…' : '⟳' }}</span>
        {{ crawling ? '正在抓取' : '抓取当前区域' }}
      </button>
      <button
        v-if="amapKey && !mapFailed && amapReady"
        class="map-location-confirm"
        type="button"
        @click="confirmCurrentLocation"
      >
        <span>◎</span>
        确定当前位置
      </button>
      <div v-if="!amapKey || mapFailed" class="fallback-map">
        <div class="map-grid-lines"></div>
        <div class="fallback-road road-a"></div>
        <div class="fallback-road road-b"></div>
        <div class="fallback-road road-c"></div>
        <div class="fallback-center-label">深圳 · 福田示意区域</div>
        <button
          v-for="record in mapPoints"
          :key="`${record.kind}-${record.id}`"
          :class="['fallback-marker', record.kind, { active: sameItem(record, selected) }]"
          :style="{ left: `${record.x}%`, top: `${record.y}%` }"
          :title="record.name"
          type="button"
          @click="selectRecord(record)"
        >
          {{ record.kind === 'bank' ? '银' : '住' }}
        </button>
        <div class="map-disclaimer">
          <span class="pulse-dot"></span>
          未配置高德 Key，当前为可交互示意地图
        </div>
      </div>

      <aside v-if="selected" class="map-detail-card">
        <button class="detail-close" type="button" @click="selected = null">×</button>
        <div :class="['detail-kind', selected.kind]">
          {{ selected.kind === 'bank' ? '银行网点' : '住宅小区' }}
        </div>
        <h3>{{ selected.name }}</h3>
        <p class="detail-address">{{ selected.address || '暂无地址' }}</p>
        <dl>
          <template v-if="selected.kind === 'bank'">
            <dt>服务类型</dt><dd>{{ selected.serviceType || '未分类' }}</dd>
            <dt>营业时间</dt><dd>{{ selected.openTime || '暂未收录' }}</dd>
            <dt>联系电话</dt><dd>{{ selected.phone || '暂未收录' }}</dd>
          </template>
          <template v-else>
            <dt>建成年代</dt>
            <dd>
              {{ selected.buildYear || '暂未收录' }}
              <small v-if="selected.buildYearSource" class="muted">{{ selected.buildYearSource }}</small>
            </dd>
            <dt>参考均价</dt>
            <dd>{{ selected.avgPrice ? Math.round(selected.avgPrice / 10000) + ' 万/㎡' : '暂未收录' }}</dd>
            <dt>租赁参考价</dt>
            <dd>
              <template v-if="selected.rentUnitPrice">
                {{ selected.rentUnitPrice }} 元/㎡/月
                <small v-if="rentTierDetail(selected)" class="muted">{{ rentTierDetail(selected) }}</small>
              </template>
              <template v-else>暂未收录</template>
            </dd>
            <dt>城市 / 区域</dt>
            <dd>{{ selected.city || '深圳' }} · {{ selected.district || '暂未收录' }}{{ selected.street ? ' · ' + selected.street : '' }}</dd>
            <dt>物业公司</dt><dd>{{ selected.propertyCompany || '暂未收录' }}</dd>
            <dt>历史挂牌</dt><dd>{{ selected.listingCount ? selected.listingCount + ' 条' : '暂无记录' }}</dd>
            <dt>数据来源</dt><dd>{{ selected.source || '高德公开 POI' }}</dd>
          </template>
        </dl>
        <el-button type="primary" class="full-button" @click="openFeedback(selected)">
          反馈或补充信息
        </el-button>
      </aside>

      <aside v-if="selectedFacility" class="map-detail-card facility-detail-card">
        <button class="detail-close" type="button" @click="selectedFacility = null">×</button>
        <div class="detail-kind facility">城市配套</div>
        <h3>{{ selectedFacility.name }}</h3>
        <p class="detail-address">{{ selectedFacility.address || '暂无地址' }}</p>
        <dl>
          <dt>类型</dt><dd>{{ selectedFacility.facilityLabel }}</dd>
          <dt>所属区</dt><dd>{{ selectedFacility.district || selectedFacility.city || '暂未收录' }}</dd>
          <dt>坐标</dt>
          <dd>{{ Number(selectedFacility.lng).toFixed(5) }}, {{ Number(selectedFacility.lat).toFixed(5) }}</dd>
          <dt>数据来源</dt><dd>深圳市政府数据开放平台</dd>
        </dl>
      </aside>
    </div>

    <aside class="map-sidebar">
      <div class="sidebar-heading">
        <div>
          <span class="section-kicker">LIVE DATA</span>
          <h3>当前图层</h3>
        </div>
        <el-button circle text @click="openFeedback(null)">＋</el-button>
      </div>

      <div class="sidebar-layer-controls">
        <div class="layer-switch">
          <el-checkbox v-model="layerState.banks">
            <i class="legend-dot bank"></i> 银行 {{ visibleBanks.length }}
          </el-checkbox>
          <el-checkbox v-model="layerState.communities">
            <i class="legend-dot community"></i> 小区 {{ visibleCommunities.length }}
          </el-checkbox>
          <el-checkbox v-model="layerState.facilities">
            <i class="legend-dot facility"></i> 配套 {{ mapFacilities.length }}
          </el-checkbox>
        </div>
        <el-select
          v-if="layerState.facilities"
          v-model="facilityTypes"
          multiple
          collapse-tags
          collapse-tags-tooltip
          size="small"
          class="facility-type-select"
          placeholder="选择配套类型"
        >
          <el-option
            v-for="item in facilityTypeOptions"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          >
            <span class="facility-option">
              <i :style="{ background: item.color }"></i>
              {{ item.label }}
            </span>
          </el-option>
        </el-select>
        <div v-if="layerState.facilities && facilityTypeCounts.length" class="sidebar-facility-legend">
          <span v-for="item in facilityTypeCounts" :key="item.value">
            <i :style="{ background: item.color }"></i>
            {{ item.label }}
            <b>{{ item.count }}</b>
          </span>
        </div>
        <div v-if="viewportLabel" class="map-viewport-status">
          <span v-if="viewportLoading" class="viewport-loading"></span>
          {{ viewportLoading ? '正在加载当前视野…' : viewportLabel }}
        </div>
      </div>

      <div class="sidebar-summary">
        <div>
          <span>银行（累计）</span>
          <strong>{{ stats.bankCount }}</strong>
        </div>
        <div>
          <span>小区（累计）</span>
          <strong>{{ stats.communityCount }}</strong>
        </div>
      </div>
      <div class="sidebar-list">
        <div
          v-for="record in taggedRecords.slice(0, 30)"
          :key="`${record.kind}-${record.id}`"
          class="sidebar-record-row"
        >
          <button
            :class="['sidebar-record', { active: sameItem(record, selected) }]"
            type="button"
            @click="selectRecord(record)"
          >
            <span :class="['record-icon', record.kind]">{{ record.kind === 'bank' ? '银' : '住' }}</span>
            <span class="record-copy">
              <b>{{ record.name }}</b>
              <small>{{ record.serviceLabel }}</small>
            </span>
            <span class="record-arrow">›</span>
          </button>
          <button class="sidebar-feedback" type="button" @click="openFeedback(record)">反馈</button>
        </div>
        <template v-if="layerState.facilities">
          <div class="sidebar-subhead">配套设施</div>
          <div
            v-for="item in facilitySidebarRecords.slice(0, 12)"
            :key="`${item.facilityType}-${item.id}`"
            class="sidebar-record-row"
          >
            <button class="sidebar-record" type="button" @click="selectFacilityFromList(item)">
              <span class="record-icon facility" :style="{ background: facilityOption(item.facilityType).color }">配</span>
              <span class="record-copy">
                <b>{{ item.name }}</b>
                <small>
                  <i class="record-color" :style="{ background: facilityOption(item.facilityType).color }"></i>
                  {{ facilityOption(item.facilityType).label }} · {{ item.district || '深圳' }}
                </small>
              </span>
              <span class="record-arrow">›</span>
            </button>
          </div>
        </template>
        <el-empty
          v-if="!taggedRecords.length && !(layerState.facilities && mapFacilities.length)"
          description="当前图层暂无数据"
          :image-size="72"
        />
      </div>
      <div v-if="selectedPosition" class="coordinate-strip">
        <span>LNG</span>{{ Number(selected.lng).toFixed(5) }}
        <span>LAT</span>{{ Number(selected.lat).toFixed(5) }}
      </div>
    </aside>
  </div>
</template>

