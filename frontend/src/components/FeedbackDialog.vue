<script setup>
import { computed, nextTick, onBeforeUnmount, reactive, ref, watch } from 'vue'
import AMapLoader from '@amap/amap-jsapi-loader'
import { ElMessage } from 'element-plus'
import { submitFeedback } from '../api'

const props = defineProps({
  modelValue: Boolean,
  target: {
    type: Object,
    default: null
  }
})
const emit = defineEmits(['update:modelValue', 'submitted'])
const submitting = ref(false)
const formRef = ref()
const form = reactive({
  targetType: 1,
  targetId: null,
  actionType: 1,
  content: '',
  lng: 114.06,
  lat: 22.54
})

const pickerEl = ref()
const pickerLoading = ref(false)
const pickerFailed = ref(false)
const pickerReady = ref(false)
const locating = ref(false)
let pickerMap = null
let pickerMarker = null
let pickerObserver = null

const amapKey = import.meta.env.VITE_AMAP_KEY
const securityCode = import.meta.env.VITE_AMAP_SECURITY_CODE

const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})

const targetTitle = computed(() => {
  if (!props.target) return '补充新的兴趣点'
  if (props.target.isNew) return '在地图选点新增 POI'
  const isBank = props.target.kind === 'bank' || props.target.targetType === 1
  return `${isBank ? '银行' : '小区'} · ${props.target.name}`
})

const coordLabel = computed(() => `${Number(form.lng).toFixed(6)}, ${Number(form.lat).toFixed(6)}`)

const rules = {
  content: [
    { required: true, message: '请描述需要纠错或补充的内容', trigger: 'blur' },
    { min: 4, message: '请至少填写4个字，便于审核人员判断', trigger: 'blur' }
  ],
  lng: [{ required: true, message: '请填写经度', trigger: 'blur' }],
  lat: [{ required: true, message: '请填写纬度', trigger: 'blur' }]
}

function resetFormState() {
  const target = props.target
  const isNew = !target || target.isNew
  const isBank = target?.kind === 'bank' || target?.targetType === 1
  form.targetType = target ? (target.targetType || (isBank ? 1 : 2)) : 2
  form.targetId = isNew ? null : (target?.id ?? null)
  form.actionType = isNew ? 2 : 1
  form.content = ''
  form.lng = Number(target?.lng ?? 114.06)
  form.lat = Number(target?.lat ?? 22.54)
}

watch(
  () => [props.modelValue, props.target],
  () => {
    if (!props.modelValue) return
    resetFormState()
    schedulePickerInit()
  },
  { deep: true, immediate: true }
)

watch(
  () => [form.lng, form.lat],
  () => {
    if (!pickerReady.value || !pickerMarker || !pickerMap) return
    const position = pickerMarker.getPosition()
    if (!position) return
    const lng = Number(form.lng)
    const lat = Number(form.lat)
    if (Math.abs(position.lng - lng) > 0.0000001 || Math.abs(position.lat - lat) > 0.0000001) {
      pickerMarker.setPosition([lng, lat])
      pickerMap.setCenter([lng, lat])
    }
  }
)

function setPoint(lng, lat, zoom) {
  const nextLng = Number(Number(lng).toFixed(6))
  const nextLat = Number(Number(lat).toFixed(6))
  if (!Number.isFinite(nextLng) || !Number.isFinite(nextLat)) return
  form.lng = nextLng
  form.lat = nextLat
  if (!pickerReady.value || !pickerMarker || !pickerMap) return
  pickerMarker.setPosition([nextLng, nextLat])
  if (zoom) {
    pickerMap.setZoomAndCenter(zoom, [nextLng, nextLat])
  } else {
    pickerMap.setCenter([nextLng, nextLat])
  }
}

async function loadPickerAmap() {
  if (window.AMap) return window.AMap
  const started = Date.now()
  while (Date.now() - started < 6000) {
    await new Promise((resolve) => window.setTimeout(resolve, 100))
    if (window.AMap) return window.AMap
  }
  return AMapLoader.load({
    key: amapKey,
    version: '2.0'
  })
}

async function initPicker() {
  if (pickerReady.value) {
    pickerMap?.resize()
    setPoint(form.lng, form.lat)
    return
  }
  if (pickerLoading.value || pickerFailed.value) return
  if (!amapKey || !pickerEl.value) {
    pickerFailed.value = true
    return
  }
  pickerLoading.value = true
  try {
    window._AMapSecurityConfig = { securityJsCode: securityCode || '' }
    const AMap = await loadPickerAmap()
    pickerMap = new AMap.Map(pickerEl.value, {
      zoom: 16,
      center: [Number(form.lng), Number(form.lat)],
      mapStyle: 'amap://styles/whitesmoke',
      viewMode: '2D'
    })
    pickerMarker = new AMap.Marker({
      position: [Number(form.lng), Number(form.lat)],
      title: '反馈位置',
      draggable: true,
      cursor: 'move',
      zIndex: 200
    })
    pickerMap.add(pickerMarker)
    pickerMap.on('click', (event) => {
      setPoint(event.lnglat.getLng(), event.lnglat.getLat())
    })
    pickerMarker.on('dragend', (event) => {
      setPoint(event.lnglat.getLng(), event.lnglat.getLat())
    })
    pickerReady.value = true
    pickerMap.on('complete', () => pickerMap?.resize())
    if (window.ResizeObserver) {
      pickerObserver?.disconnect()
      pickerObserver = new ResizeObserver(() => pickerMap?.resize())
      pickerObserver.observe(pickerEl.value)
    }
    pickerMap.resize()
  } catch (error) {
    console.warn('AMap picker initialization failed.', error)
    pickerFailed.value = true
    ElMessage.warning('地图选点加载失败，可手动输入经纬度')
  } finally {
    pickerLoading.value = false
  }
}

async function schedulePickerInit() {
  for (let attempt = 0; attempt < 20; attempt += 1) {
    await nextTick()
    if (pickerEl.value) break
    await new Promise((resolve) => window.setTimeout(resolve, 50))
  }
  if (!pickerEl.value) return
  await initPicker()
  pickerMap?.resize()
  setPoint(form.lng, form.lat)
  window.setTimeout(() => pickerMap?.resize(), 160)
}

async function handleOpened() {
  resetFormState()
  await schedulePickerInit()
}

async function convertGpsPoint(lng, lat) {
  if (!window.AMap?.convertFrom) return [lng, lat]
  return new Promise((resolve) => {
    window.AMap.convertFrom([lng, lat], 'gps', (status, result) => {
      const location = result?.locations?.[0]
      if (status === 'complete' && location) {
        resolve([location.getLng(), location.getLat()])
      } else {
        resolve([lng, lat])
      }
    })
  })
}

async function locateMe() {
  if (!navigator.geolocation) {
    ElMessage.warning('当前浏览器不支持定位，请直接在地图上点选')
    return
  }
  if (!pickerReady.value) {
    ElMessage.warning('地图尚未加载完成，请稍后重试')
    return
  }
  locating.value = true
  try {
    if (navigator.permissions?.query) {
      const permission = await navigator.permissions.query({ name: 'geolocation' })
      if (permission.state === 'denied') {
        locating.value = false
        ElMessage.warning('浏览器已拒绝定位权限：请点击地址栏左侧图标允许定位，或直接在地图上点选')
        return
      }
    }
    navigator.geolocation.getCurrentPosition(async (position) => {
      try {
        const [lng, lat] = await convertGpsPoint(
          position.coords.longitude,
          position.coords.latitude
        )
        setPoint(lng, lat, 17)
        ElMessage.success('已定位到当前位置')
      } finally {
        locating.value = false
      }
    }, (error) => {
      locating.value = false
      const message = error.code === 1
        ? '浏览器未授权定位：请允许位置权限，或直接在地图上点选'
        : '定位失败，请检查系统定位服务，或直接在地图上点选'
      ElMessage.warning(message)
    }, {
      enableHighAccuracy: true,
      timeout: 10000,
      maximumAge: 60000
    })
  } catch (error) {
    locating.value = false
    ElMessage.warning('定位失败，请直接在地图上点选')
  }
}

async function submit() {
  await formRef.value.validate()
  submitting.value = true
  try {
    await submitFeedback({
      ...form,
      lng: Number(form.lng),
      lat: Number(form.lat)
    })
    ElMessage.success('反馈已提交，等待管理员审核')
    visible.value = false
    emit('submitted')
  } catch (error) {
    ElMessage.error(error.message)
  } finally {
    submitting.value = false
  }
}

onBeforeUnmount(() => {
  pickerObserver?.disconnect()
  pickerObserver = null
  pickerMap?.destroy()
  pickerMap = null
  pickerMarker = null
})
</script>

<template>
  <el-dialog
    v-model="visible"
    width="820px"
    top="3vh"
    class="feedback-dialog"
    @opened="handleOpened"
  >
    <template #header>
      <div class="dialog-heading">
        <span class="dialog-icon">!</span>
        <div>
          <h3>{{ targetTitle }}</h3>
          <p>反馈审核通过后，系统会自动生成区域重抓任务。</p>
        </div>
      </div>
    </template>
    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <div class="feedback-layout">
        <div class="feedback-form-col">
          <div class="form-grid">
            <el-form-item label="反馈类型">
              <el-radio-group v-model="form.actionType">
                <el-radio-button :value="1">信息有误</el-radio-button>
                <el-radio-button :value="2">新增 POI</el-radio-button>
              </el-radio-group>
            </el-form-item>
            <el-form-item label="目标类别">
              <el-select v-model="form.targetType" :disabled="Boolean(form.targetId)">
                <el-option label="银行网点" :value="1" />
                <el-option label="小区" :value="2" />
              </el-select>
            </el-form-item>
          </div>
          <el-form-item label="问题或补充说明" prop="content">
            <el-input
              v-model="form.content"
              type="textarea"
              :rows="4"
              maxlength="2000"
              show-word-limit
              placeholder="例如：该网点已经关闭；或补充名称、地址、营业时间等信息"
            />
          </el-form-item>
          <div class="form-grid">
            <el-form-item label="经度" prop="lng">
              <el-input-number v-model="form.lng" :precision="6" :step="0.0001" controls-position="right" />
            </el-form-item>
            <el-form-item label="纬度" prop="lat">
              <el-input-number v-model="form.lat" :precision="6" :step="0.0001" controls-position="right" />
            </el-form-item>
          </div>
          <div class="dialog-tip">
            提交后将进入“待审核”队列。管理员确认后，错误数据会被修正或生成重新抓取任务。
          </div>
        </div>

        <div class="feedback-map-col">
          <el-form-item label="地图精准选点" class="picker-form-item">
            <div class="picker-shell">
              <div class="picker-toolbar">
                <span class="picker-tip">点击地图选点或拖动标记；定位需允许浏览器权限</span>
                <el-button :loading="locating" @click="locateMe">定位到我的位置</el-button>
              </div>
              <div v-if="!pickerFailed" ref="pickerEl" v-loading="pickerLoading" class="picker-map"></div>
              <div v-else class="picker-fallback">地图选点加载失败，可直接在左侧输入经纬度。</div>
              <div class="picker-coord">
                <span>当前选点</span>
                <strong>{{ coordLabel }}</strong>
                <em v-if="pickerReady">地图已就绪 · 点击地图或拖动标记，坐标自动回填</em>
                <em v-else>地图加载中…</em>
              </div>
            </div>
          </el-form-item>
        </div>
      </div>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">提交反馈</el-button>
    </template>
  </el-dialog>
</template>
