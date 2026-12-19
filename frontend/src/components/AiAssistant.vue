<script setup>
import { computed, nextTick, onMounted, ref } from 'vue'
import {
  aiChat,
  aiSearch,
  fetchAiStatus,
  fetchBanks,
  fetchCityRents,
  fetchCommunities,
  fetchNearbyBanks,
  fetchNearbyCommunities,
  fetchStats
} from '../api'

const emit = defineEmits(['focus-records', 'feedback', 'open-facilities', 'open-query', 'open-city-query', 'show-on-map'])

const open = ref(false)
const loading = ref(false)
const prompt = ref('')
const messageList = ref()
const aiStatus = ref({ configured: false, mode: 'RULE_FALLBACK' })
const mascotFailed = ref(false)
const lastData = ref(null)
const messages = ref([
  {
    role: 'assistant',
    text: '你好，我是小邻。我可以帮你找银行网点、ATM 或小区，也能做周边关联查询。点位来自高德公开 POI，租金参考价来自深圳市住建局公开数据，不会凭空生成。',
    welcome: true
  }
])

const suggestions = [
  '我想在福田买房，总价500万，90平左右',
  '我想租房，福田 3000 元/月 单间',
  '福田区有哪些 ATM？',
  '福田区租金 80 元/㎡/月以下的小区'
]

const statusLabel = computed(() => aiStatus.value.configured ? 'AI 模型解析' : '本地规则解析')
const statusTone = computed(() => aiStatus.value.configured ? 'model' : 'rule')

onMounted(async () => {
  try {
    aiStatus.value = await fetchAiStatus()
  } catch {
    aiStatus.value = { configured: false, mode: 'RULE_FALLBACK' }
  }
})

function scrollToBottom() {
  nextTick(() => {
    if (messageList.value) {
      messageList.value.scrollTop = messageList.value.scrollHeight
    }
  })
}

function toggle() {
  open.value = !open.value
  if (open.value) scrollToBottom()
}

function parseRadius(text) {
  const match = text.match(/(\d+(?:\.\d+)?)\s*(公里|千米|km|米|m)/i)
  if (!match) return 1000
  const value = Number(match[1])
  const unit = match[2].toLowerCase()
  const meters = (unit === '公里' || unit === '千米' || unit === 'km') ? value * 1000 : value
  return Math.min(5000, Math.max(100, Math.round(meters)))
}

function isNearbyQuery(text) {
  return /(周边|附近|周围|公里内|米内|以内)/.test(text)
}

function normalizeBank(item) {
  return {
    ...item,
    kind: 'bank',
    targetType: 1,
    serviceType: item.serviceType || item.service_type,
    distanceMeters: item.distanceMeters ?? item.distance_meters
  }
}

function normalizeCommunity(item) {
  return {
    ...item,
    kind: 'community',
    targetType: 2,
    buildYear: item.buildYear ?? item.build_year,
    avgPrice: item.avgPrice ?? item.avg_price,
    rentUnitPrice: item.rentUnitPrice ?? item.rent_unit_price,
    rentLowDensity: item.rentLowDensity ?? item.rent_low_density,
    rentMultiStorey: item.rentMultiStorey ?? item.rent_multi_storey,
    rentHighRise: item.rentHighRise ?? item.rent_high_rise,
    district: item.district,
    street: item.street,
    source: item.source,
    distanceMeters: item.distanceMeters ?? item.distance_meters
  }
}

function anchorKeyword(text) {
  return text
    .replace(/^(帮我|请|查询|查找|看看|找一下|找)/, '')
    .split(/周边|附近|周围|公里内|米内|以内|的/)[0]
    .replace(/[\s，,。.!！?？]/g, '')
    .trim()
}

const DISTRICT_BOUNDS = {
  福田: { minLng: 114.02, maxLng: 114.13, minLat: 22.50, maxLat: 22.58 },
  罗湖: { minLng: 114.09, maxLng: 114.20, minLat: 22.53, maxLat: 22.60 },
  南山: { minLng: 113.90, maxLng: 114.05, minLat: 22.48, maxLat: 22.60 },
  宝安: { minLng: 113.75, maxLng: 113.95, minLat: 22.55, maxLat: 22.75 },
  龙岗: { minLng: 114.10, maxLng: 114.35, minLat: 22.55, maxLat: 22.75 },
  龙华: { minLng: 113.98, maxLng: 114.10, minLat: 22.60, maxLat: 22.73 },
  盐田: { minLng: 114.18, maxLng: 114.32, minLat: 22.54, maxLat: 22.64 },
  光明: { minLng: 113.82, maxLng: 113.98, minLat: 22.68, maxLat: 22.82 },
  坪山: { minLng: 114.25, maxLng: 114.45, minLat: 22.62, maxLat: 22.78 },
  大鹏: { minLng: 114.35, maxLng: 114.60, minLat: 22.50, maxLat: 22.65 }
}

function detectDistrict(text) {
  return ['福田', '罗湖', '南山', '宝安', '龙岗', '龙华', '盐田', '光明', '坪山', '大鹏']
    .find((name) => text.includes(name)) || null
}

function usableKeyword(value) {
  if (!value) return null
  if (/\d|元|租金|房租|月租|以下|以上|以内|预算/.test(value)) return null
  return value
}

async function enrichCommunityIntent(text, result) {
  if (result?.interpretation?.type !== 'community') return result
  const rentIntent = /租金|房租|月租|租赁|一个月\s*\d+|元\s*\/\s*月/.test(text)
  const rentUnitIntent = /每\s*(?:㎡|平方米|平|平米)|元\s*\/\s*(?:㎡|平方米|平|平米)|租金单价|租赁单价/.test(text)
  const metroIntent = /地铁|地铁站/.test(text)
  if (!rentIntent && !metroIntent) return result

  const district = detectDistrict(text)
  const bounds = DISTRICT_BOUNDS[district] || {}
  const anchor = usableKeyword(result.interpretation.keyword)
  const keyword = metroIntent ? '地铁' : (district || anchor || undefined)
  const unitBudgetMatch = text.match(/(\d{2,6})\s*元?\s*\/?\s*(?:㎡|平方米|平|平米)\s*\/?\s*月?/)
  const monthlyBudgetMatch = text.match(/(\d{3,6})\s*元?\s*(?:\/\s*月|每月|一个月)/)
    || text.match(/(?:一个月|月租|租金)\s*(\d{3,6})/)
    || text.match(/(\d{3,6})\s*元/)
  const rentBudget = rentIntent && rentUnitIntent
    ? Number(unitBudgetMatch?.[1]) || null
    : null
  const monthlyBudget = rentIntent && !rentUnitIntent
    ? Number(monthlyBudgetMatch?.[1]) || null
    : null
  try {
    const page = await fetchCommunities({
      keyword,
      ...bounds,
      page: 1,
      size: 100
    })
    let records = (page?.records || []).map(normalizeCommunity)
    let rentFiltered = false
    if (rentBudget) {
      const filtered = records.filter((item) => {
        const value = Number(item.rentUnitPrice)
        return value > 0 && value <= rentBudget
      })
      if (filtered.length) {
        records = filtered
        rentFiltered = true
      }
    }
    if (rentIntent) {
      records = [...records].sort((a, b) => {
        const left = Number(a.rentUnitPrice) || Number.POSITIVE_INFINITY
        const right = Number(b.rentUnitPrice) || Number.POSITIVE_INFINITY
        return left - right
      })
    }
    records = records.slice(0, 20)
    const scope = district ? `${district}区` : '深圳'
    let note
    if (rentFiltered) {
      note = `已按租赁参考单价 ≤ ${rentBudget} 元/㎡/月筛选。`
    } else if (rentIntent && rentUnitIntent) {
      note = '当前没有匹配的租赁参考单价，下面先给区域候选。'
    } else if (rentIntent) {
      note = '系统只收录官方租赁参考单价（元/㎡/月），不提供整套房月租和物业费；下面按参考单价排序给候选。'
    } else {
      note = '当前按地址中出现“地铁站”的小区做筛选，不是严格步行距离。'
    }
    return {
      ...result,
      interpretation: {
        ...result.interpretation,
        keyword: district || anchor || null,
        minPrice: null,
        maxPrice: null,
        rentIntent,
        rentUnitIntent,
        rentFiltered,
        metroIntent,
        rentBudget,
        monthlyBudget,
        explanation: `你问的是${scope}${metroIntent ? '靠近地铁' : ''}${rentIntent ? '、租金参考单价' : ''}的小区。${note}先给你 ${records.length || page?.total || 0} 个候选，点“地图”可以逐个看位置。`
      },
      records
    }
  } catch {
    return result
  }
}

async function enrichNearby(text, result) {
  if (!isNearbyQuery(text)) return result
  const radius = parseRadius(text)
  const serviceType = /atm|取款|自助/i.test(text) ? 'ATM' : ''
  const keyword = anchorKeyword(text)
  if (!keyword || keyword.length < 2) return result

  try {
    const communityPage = await fetchCommunities({ keyword, page: 1, size: 1 })
    const anchor = communityPage?.records?.[0]
    if (anchor) {
      const nearby = await fetchNearbyBanks(anchor.id, radius, serviceType)
      return {
        ...result,
        interpretation: {
          ...result.interpretation,
          type: 'bank',
          explanation: `以「${anchor.name}」为中心，查询 ${radius} 米内的${serviceType || '银行网点'}。AI 只负责理解条件，点位来自高德公开 POI 库。`,
          anchor,
          radius
        },
        records: (nearby || []).map(normalizeBank)
      }
    }
  } catch {
    // 继续尝试银行中心点
  }

  try {
    const bankPage = await fetchBanks({ keyword, page: 1, size: 1 })
    const anchor = bankPage?.records?.[0]
    if (anchor) {
      const nearby = await fetchNearbyCommunities(anchor.id, radius)
      return {
        ...result,
        interpretation: {
          ...result.interpretation,
          type: 'community',
          explanation: `以「${anchor.name}」为中心，查询 ${radius} 米内的小区。AI 只负责理解条件，点位来自高德公开 POI 库。`,
          anchor,
          radius
        },
        records: (nearby || []).map(normalizeCommunity)
      }
    }
  } catch {
    // 返回普通检索结果
  }
  return result
}

async function localAnswer(text) {
  const normalized = text.replace(/\s+/g, '')
  if (/^(你好|您好|hi|hello|嗨|在吗|小邻)[呀啊哈！!。.]*$/i.test(normalized)) {
    return '你好呀，我是小邻。你可以直接告诉我区域、类型或预算，例如“福田区 ATM”“10 万以下、2010 年后的小区”，我会把真实 POI 找出来并联动地图。'
  }
  if (/你是谁|你叫什么|能做什么|会什么|怎么用|使用帮助|^帮助$|^help$/i.test(normalized)) {
    return '我是这个 POI 系统的自然语言助手。我擅长：①按区域/类型找银行网点或 ATM；②按价格、建成年份筛小区；③按租赁参考单价筛小区；④查某个小区 1 公里内的银行或 ATM；⑤把结果联动到地图，并接收纠错反馈。我不编造地点，点位来自高德公开 POI，租金来自深圳市住建局公开参考数据。'
  }
  if (/谢谢|感谢|辛苦/.test(normalized)) {
    return '不客气～如果还需要查某个区域或小区周边，直接告诉我就好。'
  }
  if (/多少|数据量|统计|收录|总量|有几条/.test(normalized)) {
    try {
      const stats = await fetchStats()
      return `当前累计入库 ${stats.bankCount} 家银行网点、${stats.communityCount} 个小区，合计 ${stats.bankCount + stats.communityCount} 条 POI。数据来自高德公开接口和深圳市住建局公开参考数据；地图仅加载当前视野，不代表深圳市全量 POI。`
    } catch {
      return '当前数据量获取失败了，稍后再试试。'
    }
  }
  if (/^(附近|周边|周围)[^小银行]*$/.test(normalized)) {
    return '可以告诉我要以哪个小区或银行作为中心吗？例如“宏欣豪园周边 1 公里 ATM”。'
  }
  if (/^(找房|找小区|买房|租房|看房|找银行|找网点)[？?]?$/.test(normalized)) {
    return '可以再给我一点条件吗？比如区域（福田/南山）、预算（10 万以下）、建成年份（2010 年后），或者直接说“某小区周边 1 公里 ATM”。'
  }
  return null
}

function isPoiQuery(text) {
  return /银行|网点|ATM|取款|自助|小区|住宅|楼盘|房价|均价|物业|建成|租金|房租|月租|租赁|周边|附近|公里|米内|公交|停车|社康|幼儿园|学校|医院|诊所|保障房|人才房|公租房/.test(text)
    || /(找|查|推荐|有哪|多少)[^。！？?]{0,12}(房|居住|小区)/.test(text)
}

function isBuyingIntent(text) {
  return /买房|购房|看房|找房|房源|楼盘|预算|总价|首付|单价|自住|投资|学区|学位|通勤|刚需|改善|三房|两房|对比前/.test(text)
}

function conversationText(limit = 10) {
  return messages.value
    .filter((message) => !message.welcome && message.text)
    .slice(-limit)
    .map((message) => message.text)
    .join(' ')
}

function isPropertyContext(text) {
  return /买房|购房|看房|找房|小区|住宅|楼盘|房源|房价|均价|预算|总价|首付|单价|户型|学区|学位|三房|两房/.test(text)
}

function isConstraintFollowUp(text) {
  return /\d+(?:\.\d+)?\s*(?:万|㎡|平|年|房)|福田|罗湖|南山|盐田|宝安|龙岗|龙华|坪山|光明|大鹏|学区|地铁|通勤|自住|投资|刚需|改善|不限区域|便宜一点|为什么|对比/.test(text)
}

function isGeneralQuestion(text) {
  return /区别|有什么不同|是什么意思|怎么理解|如何理解|哪个好|注意什么|注意哪些|流程|政策|怎么查|如何查|怎么用|如何使用|怎么操作|怎么选|如何选|怎么算|如何算|介绍一下|还是/.test(text)
    && !/\d+(?:\.\d+)?\s*(?:万|元|㎡|平|年|房)/.test(text)
}

const RENT_ROOM_FIELDS = {
  single: 'low_price',
  one: 'one_price',
  two: 'two_price',
  three: 'three_price'
}
const RENT_ROOM_LABELS = {
  single: '单间（19㎡）',
  one: '一房一厅（35㎡）',
  two: '两房（60㎡）',
  three: '三房及以上（85㎡）'
}

function rentalRoomType(text) {
  if (/单间/.test(text)) return 'single'
  if (/一房|一室/.test(text)) return 'one'
  if (/两房|二房/.test(text)) return 'two'
  if (/三房/.test(text)) return 'three'
  return null
}

function isVillageRentalIntent(text) {
  if (/买房|购房|总价|首付/.test(text)) return false
  if (/小区|公寓|㎡|平方米|每平|单价/.test(text)) return false
  return /租房|整租|合租|城中村|农民房|单间|一房一厅|两房|三房|月租/.test(text)
}

async function rentalAnswer(text) {
  if (isGeneralQuestion(text)) return null
  if (!isVillageRentalIntent(text)) return null
  const district = detectDistrict(text)
  const roomType = rentalRoomType(text)
  const budgetMatch = text.match(/(\d{3,6})\s*元?(?:\s*\/\s*月|\s*每月|\s*一个月)?/)
  const budget = Number(budgetMatch?.[1]) || null
  if (!district || !roomType || !budget) {
    const missing = []
    if (!district) missing.push('区域')
    if (!budget) missing.push('月租预算')
    if (!roomType) missing.push('房型')
    return {
      text: `租房可以按深圳市住建局公开租赁参考价查城中村整套月租。还差${missing.join('、')}，例如“福田 3000 元/月 单间”。标准户型：单间 19㎡、一房一厅 35㎡、两房 60㎡、三房及以上 85㎡。`
    }
  }
  const priceField = RENT_ROOM_FIELDS[roomType]
  const roomLabel = RENT_ROOM_LABELS[roomType]
  try {
    const page = await fetchCityRents({
      kind: 'village',
      city: '深圳',
      district,
      maxRent: budget,
      roomType,
      page: 1,
      size: 20
    })
    const records = (page?.records || [])
      .filter((row) => Number(row[priceField]) > 0)
      .map((row) => ({
        id: row.id,
        kind: 'rent',
        name: row.name,
        address: row.address,
        district: row.district,
        street: row.street,
        roomType: roomLabel,
        rent: Number(row[priceField]),
        unit: '元/套·月',
        lng: row.lng,
        lat: row.lat
      }))
      .sort((left, right) => left.rent - right.rent)
    const text = records.length
      ? `按${district}、${roomLabel}、月租 ≤ ${budget} 元，找到 ${records.length} 个城中村参考。价格是官方整套月租参考，不含水电、物业和中介费。`
      : `按${district}、${roomLabel}、月租 ≤ ${budget} 元，暂时没有匹配的城中村参考。可以放宽预算或换一个房型。`
    return {
      text,
      data: {
        records,
        interpretation: {
          type: 'rent',
          rentKind: 'village',
          district,
          roomType: roomLabel,
          maxRent: budget,
          keyword: district,
          source: '深圳市住房和建设局《房屋租赁参考价格》',
          explanation: `城中村整套月租参考，标准户型 ${roomLabel}，单位元/套·月。`
        }
      }
    }
  } catch (error) {
    return { text: `这次租房查询没有成功：${error.message}` }
  }
}

function chatHistory() {
  return messages.value
    .filter((message) => !message.welcome && !message.data && message.text)
    .slice(-8)
    .map((message) => ({ role: message.role, content: message.text }))
}

function querySummary(text, data) {
  const count = data?.records?.length || 0
  const interpretation = data?.interpretation || {}
  if (interpretation.type === 'facility') {
    const label = interpretation.facilityLabel || '城市配套'
    const where = interpretation.keyword ? `在「${interpretation.keyword}」` : ''
    if (!count) {
      return `我按「${text}」${where}查了${label}，暂时没有匹配记录。可以换一个区域或放宽关键词。`
    }
    return `我帮你找到 ${count} 条${where}${label}。可以继续在城市配套里筛选，或直接看地图分布。`
  }
  if ((interpretation.radius || interpretation.rentIntent || interpretation.metroIntent)
      && interpretation.explanation) {
    return interpretation.explanation
  }
  const where = interpretation.keyword ? `在「${interpretation.keyword}」` : ''
  const type = interpretation.type === 'community'
    ? '小区'
    : (interpretation.serviceType || '银行网点')
  if (!count) {
    if (interpretation.type === 'community') {
      if (interpretation.rentIntent) {
        return `我按「${text}」${where}查了小区，暂时没有匹配的租金数据。当前租金来自深圳市住建局租赁参考价，单位是“元/㎡/月”，系统不提供整套房月租和物业费；可以放宽区域或单价条件再试。`
      }
      return `我按「${text}」${where}查了小区，暂时没有匹配数据。高德公开 POI 通常不提供均价和建成年份，系统不会编造这些值；可以在管理端补录，或先放宽价格/年代条件。`
    }
    return `我按「${text}」${where}查了${type}，暂时没有匹配数据。可以放宽区域、价格或年代条件再试。`
  }
  return `我帮你找到 ${count} 条${where}${type}。先列出前 6 条，点“地图”可以直接定位，点“反馈”可以提交纠错。`
}

async function send(text) {
  const content = (text || prompt.value).trim()
  if (!content || loading.value) return
  prompt.value = ''
  messages.value.push({ role: 'user', text: content })
  loading.value = true
  scrollToBottom()
  const contextText = conversationText()
  const generalQuestion = isGeneralQuestion(content)
  const isRentQuery = /租|房租|月租/.test(content) && !/买房|购房|总价|首付/.test(content)
  const propertyFollowUp = !generalQuestion && !isRentQuery && isPropertyContext(contextText) && isConstraintFollowUp(content)
  try {
    const rental = await rentalAnswer(content)
    if (rental) {
      messages.value.push({
        role: 'assistant',
        text: rental.text,
        ...(rental.data ? { data: rental.data } : {})
      })
      return
    }
    if (!generalQuestion && !isRentQuery && (isBuyingIntent(content) || propertyFollowUp)) {
      const history = chatHistory()
      if (history.length && history[history.length - 1].content === content) {
        history.pop()
      }
      const advisorPrompt = isBuyingIntent(content)
        ? content
        : `${content}（继续刚才的小区购房查询）`
      const advisor = await aiChat(advisorPrompt, history)
      if (advisor?.mode === 'BUYING_ADVISOR') {
        messages.value.push({
          role: 'assistant',
          text: advisor.reply || '我先把条件记下来，你可以继续补充区域、预算或面积。',
          advisor
        })
        return
      }
    }
    const local = await localAnswer(content)
    if (local) {
      messages.value.push({ role: 'assistant', text: local })
      return
    }
    if (generalQuestion || !isPoiQuery(content)) {
      const history = chatHistory()
      if (history.length && history[history.length - 1].content === content) {
        history.pop()
      }
      const chatResult = await aiChat(content, history)
      let reply = chatResult?.reply || '我刚刚走神了，可以再说一遍吗？'
      if (/稍等|正在查|帮您查|将帮您|马上帮您|稍后告知/.test(reply)) {
        reply = '我没法在后台自动查询。你可以直接告诉我区域、预算、面积或配套类型，例如“福田区 300 万以内、90 平”，我会立即帮你筛选。'
      }
      messages.value.push({
        role: 'assistant',
        text: reply
      })
      return
    }
    let result = await aiSearch(content)
    result = await enrichNearby(content, result)
    result = await enrichCommunityIntent(content, result)
    lastData.value = result
    messages.value.push({
      role: 'assistant',
      text: querySummary(content, result),
      data: result
    })
  } catch (error) {
    messages.value.push({
      role: 'assistant',
      text: `这次没有查成功：${error.message}`,
      error: true
    })
  } finally {
    loading.value = false
    scrollToBottom()
  }
}

function buyingPrice(item) {
  if (!item.avgPrice) return '参考均价暂未收录'
  return `参考均价 ${Math.round(item.avgPrice / 10000)} 万/㎡`
}

function buyingMeta(item) {
  const parts = []
  if (item.buildYear) parts.push(`${item.buildYear} 年建成`)
  if (item.rentUnitPrice) parts.push(`租赁参考 ${item.rentUnitPrice} 元/㎡/月`)
  if (item.propertyCompany) parts.push(item.propertyCompany)
  return parts.join(' · ') || '年代和物业信息暂未收录'
}

function facilityText(item) {
  const facilities = item.facilities || {}
  const parts = []
  if (facilities.busStop) parts.push(`公交 ${facilities.busStop}`)
  if (facilities.school) parts.push(`学校 ${facilities.school}`)
  if (facilities.kindergarten) parts.push(`幼儿园 ${facilities.kindergarten}`)
  if (facilities.hospital) parts.push(`医疗 ${facilities.hospital}`)
  if (facilities.parking) parts.push(`停车 ${facilities.parking}`)
  return parts.length ? parts.join(' · ') : '1 公里内配套暂未匹配'
}

function resultTags(data) {
  const interpretation = data?.interpretation || {}
  const tags = []
  if (interpretation.type === 'community') tags.push('住宅小区')
  if (interpretation.type === 'bank') tags.push(interpretation.serviceType || '银行网点')
  if (interpretation.type === 'facility') tags.push(interpretation.facilityLabel || '城市配套')
  if (interpretation.type === 'rent') {
    tags.push('城中村整套月租')
    if (interpretation.roomType) tags.push(interpretation.roomType)
    if (interpretation.maxRent) tags.push(`≤ ${interpretation.maxRent} 元/月`)
  }
  if (interpretation.keyword) tags.push(interpretation.keyword)
  if (interpretation.minPrice || interpretation.maxPrice) {
    const min = interpretation.minPrice ? Math.round(interpretation.minPrice / 10000) : ''
    const max = interpretation.maxPrice ? Math.round(interpretation.maxPrice / 10000) : ''
    tags.push(`${min}${min && max ? '–' : ''}${max} 万`)
  }
  if (interpretation.buildYearFrom) tags.push(`${interpretation.buildYearFrom} 年后`)
  if (interpretation.radius) tags.push(`${interpretation.radius} 米内`)
  if (interpretation.metroIntent) tags.push('地铁附近')
  if (interpretation.rentIntent) {
    if (interpretation.rentBudget) {
      if (interpretation.rentUnitIntent) {
        tags.push(interpretation.rentFiltered === false
          ? `租赁单价 ≤ ${interpretation.rentBudget} 元/㎡/月（未匹配）`
          : `租赁单价 ≤ ${interpretation.rentBudget} 元/㎡/月`)
      } else {
        tags.push(`月租 ${interpretation.rentBudget} 元/月 · 无总月租数据`)
      }
    } else if (interpretation.monthlyBudget) {
      tags.push(`月租 ${interpretation.monthlyBudget} 元/月 · 无总月租数据`)
    } else {
      tags.push('租赁参考单价')
    }
  }
  return tags
}

function itemMeta(item) {
  if (item.kind === 'rent') {
    return `${item.roomType || '城中村'} · ${item.rent} 元/套·月`
  }
  if (item.kind === 'facility') {
    return `${item.facilityLabel || '城市配套'}${item.district ? ` · ${item.district}` : ''}${item.address ? ` · ${item.address}` : ''}`
  }
  if (item.kind === 'community') {
    const price = item.avgPrice ? `${Math.round(item.avgPrice / 10000)} 万/㎡` : '均价暂未收录'
    const rent = item.rentUnitPrice ? `参考 ${item.rentUnitPrice} 元/㎡/月` : '租金暂未收录'
    return `${price} · ${rent} · ${item.buildYear || '年代暂未收录'}`
  }
  return `${item.serviceType || '银行网点'}${item.distanceMeters ? ` · ${Math.round(item.distanceMeters)} 米` : ''}`
}

function mapRecords(data) {
  const records = data?.records || []
  if (!records.length) return
  const interpretation = data?.interpretation || {}
  if (interpretation.type === 'facility') {
    emit('show-on-map', {
      records,
      mode: 'facility',
      facilityType: interpretation.facilityType
    })
  } else {
    emit('focus-records', records)
  }
  open.value = false
}

function openQuery(data) {
  const interpretation = data?.interpretation || {}
  if (interpretation.type === 'facility') {
    emit('open-city-query', {
      facilityType: interpretation.facilityType,
      district: interpretation.keywordFallback ? '' : (interpretation.keyword || ''),
      keyword: interpretation.keywordFallback ? (interpretation.keyword || '') : ''
    })
    open.value = false
    return
  }
  const entity = interpretation.type === 'community' ? 'community' : 'bank'
  emit('open-query', {
    entity,
    keyword: interpretation.keyword,
    serviceType: interpretation.serviceType,
    minPrice: interpretation.minPrice,
    maxPrice: interpretation.maxPrice,
    buildYearFrom: interpretation.buildYearFrom,
    sort: 'updated'
  })
  open.value = false
}

function mapOne(item) {
  if (item.kind === 'facility') {
    emit('show-on-map', {
      records: [item],
      mode: 'facility',
      facilityType: item.facilityType
    })
  } else {
    emit('focus-records', [item])
  }
  open.value = false
}

function openFacilities(item) {
  emit('open-facilities', item)
  open.value = false
}

function feedback(item) {
  const kind = item.kind || (item.targetType === 2 ? 'community' : 'bank')
  emit('feedback', {
    ...item,
    kind,
    targetType: item.targetType || (kind === 'bank' ? 1 : 2)
  })
}
</script>

<template>
  <div class="ai-assistant">
    <transition name="ai-panel">
      <section v-if="open" class="ai-panel">
        <header class="ai-panel-head">
          <div class="ai-head-avatar">
            <img v-if="!mascotFailed" src="/ai-mascot.svg" alt="小邻" @error="mascotFailed = true" />
            <span v-else>邻</span>
          </div>
          <div class="ai-head-copy">
            <div class="ai-name">小邻 <span>AI 助手</span></div>
            <div class="ai-status"><i :class="statusTone"></i>{{ statusLabel }} · 数据来自高德 POI 与深圳住建局公开参考数据</div>
          </div>
          <button class="ai-close" type="button" aria-label="关闭助手" @click="open = false">×</button>
        </header>

        <div ref="messageList" class="ai-messages">
          <article
            v-for="(message, index) in messages"
            :key="index"
            :class="['ai-message', message.role, { error: message.error }]"
          >
            <div v-if="message.role === 'assistant'" class="ai-message-avatar">
              <img v-if="!mascotFailed" src="/ai-mascot.svg" alt="" @error="mascotFailed = true" />
              <span v-else>邻</span>
            </div>
            <div class="ai-message-body">
              <p>{{ message.text }}</p>
              <div v-if="message.welcome" class="ai-suggestions">
                <button v-for="item in suggestions" :key="item" type="button" @click="send(item)">
                  {{ item }}
                </button>
              </div>
              <template v-if="message.advisor">
                <div v-if="message.advisor.quickReplies?.length" class="ai-quick-replies">
                  <button
                    v-for="reply in message.advisor.quickReplies"
                    :key="reply"
                    type="button"
                    @click="send(reply)"
                  >
                    {{ reply }}
                  </button>
                </div>
                <div v-if="message.advisor.recommendations?.length" class="ai-buying-list">
                  <article
                    v-for="item in message.advisor.recommendations"
                    :key="`buy-${item.id}`"
                    class="ai-buying-card"
                  >
                    <header>
                      <b>{{ item.name }}</b>
                      <span>{{ item.district || '深圳' }}</span>
                    </header>
                    <p class="ai-buying-address">{{ item.address || '地址暂未收录' }}</p>
                    <p class="ai-buying-price">{{ buyingPrice(item) }}</p>
                    <p class="ai-buying-meta">{{ buyingMeta(item) }}</p>
                    <div class="ai-buying-facilities">{{ facilityText(item) }}</div>
                    <ul class="ai-buying-reasons">
                      <li v-for="reason in item.reasons" :key="reason">{{ reason }}</li>
                    </ul>
                    <div class="ai-buying-actions">
                      <button type="button" @click="mapOne(item)">地图定位</button>
                      <button type="button" @click="openFacilities(item)">周边配套</button>
                      <button type="button" @click="send('对比前两个')">对比前两个</button>
                    </div>
                  </article>
                </div>
                <div v-if="message.advisor.comparison?.length" class="ai-comparison">
                  <div class="ai-comparison-head">候选对比</div>
                  <table>
                    <thead>
                      <tr>
                        <th>指标</th>
                        <th v-for="item in message.advisor.comparison" :key="`cmp-${item.id}`">{{ item.name }}</th>
                      </tr>
                    </thead>
                    <tbody>
                      <tr>
                        <td>参考均价</td>
                        <td v-for="item in message.advisor.comparison" :key="`p-${item.id}`">
                          {{ item.avgPrice ? Math.round(item.avgPrice / 10000) + ' 万/㎡' : '—' }}
                        </td>
                      </tr>
                      <tr>
                        <td>建成年份</td>
                        <td v-for="item in message.advisor.comparison" :key="`y-${item.id}`">{{ item.buildYear || '—' }}</td>
                      </tr>
                      <tr>
                        <td>公交 / 学校</td>
                        <td v-for="item in message.advisor.comparison" :key="`s-${item.id}`">
                          {{ item.facilities?.busStop ?? 0 }} / {{ item.facilities?.school ?? 0 }}
                        </td>
                      </tr>
                      <tr>
                        <td>幼儿园 / 医疗</td>
                        <td v-for="item in message.advisor.comparison" :key="`h-${item.id}`">
                          {{ item.facilities?.kindergarten ?? 0 }} / {{ item.facilities?.hospital ?? 0 }}
                        </td>
                      </tr>
                      <tr>
                        <td>租赁参考</td>
                        <td v-for="item in message.advisor.comparison" :key="`r-${item.id}`">
                          {{ item.rentUnitPrice ? item.rentUnitPrice + ' 元/㎡/月' : '—' }}
                        </td>
                      </tr>
                    </tbody>
                  </table>
                </div>
              </template>
              <template v-if="message.data">
                <div class="ai-tags">
                  <span v-for="tag in resultTags(message.data)" :key="tag">{{ tag }}</span>
                  <strong>{{ message.data.records?.length || 0 }} 条结果</strong>
                </div>
                <div v-if="message.data.records?.length" class="ai-results">
                  <article
                    v-for="item in message.data.records.slice(0, 6)"
                    :key="`${item.kind}-${item.id}`"
                    class="ai-result-item"
                  >
                    <span :class="['ai-result-icon', item.kind]">{{ item.kind === 'bank' ? '银' : item.kind === 'facility' ? '配' : item.kind === 'rent' ? '租' : '住' }}</span>
                    <div class="ai-result-copy">
                      <b>{{ item.name }}</b>
                      <small>{{ item.address || '地址暂未收录' }}</small>
                      <em>{{ itemMeta(item) }}</em>
                    </div>
                    <div class="ai-result-actions">
                      <button v-if="!['facility', 'rent'].includes(item.kind)" type="button" @click="mapOne(item)">地图</button>
                      <button v-if="!['facility', 'rent'].includes(item.kind)" type="button" @click="feedback(item)">反馈</button>
                    </div>
                  </article>
                </div>
                <div v-else class="ai-empty">没有找到匹配数据，可以换个条件，或直接在地图上框选区域。</div>
                <button
                  v-if="message.data.records?.length && !['facility', 'rent'].includes(message.data.interpretation?.type)"
                  class="ai-map-all"
                  type="button"
                  @click="mapRecords(message.data)"
                >
                  在地图上查看全部 {{ message.data.records.length }} 条
                </button>
                <button
                  v-if="message.data.records?.length && message.data.interpretation?.type !== 'rent'"
                  class="ai-map-all secondary"
                  type="button"
                  @click="openQuery(message.data)"
                >
                  {{ message.data.interpretation?.type === 'facility' ? '在城市配套查看' : '在查询台继续筛选' }}
                </button>
              </template>
            </div>
          </article>

          <article v-if="loading" class="ai-message assistant">
            <div class="ai-message-avatar">
              <img v-if="!mascotFailed" src="/ai-mascot.svg" alt="" @error="mascotFailed = true" />
              <span v-else>邻</span>
            </div>
            <div class="ai-message-body">
              <div class="ai-typing"><i></i><i></i><i></i></div>
            </div>
          </article>
        </div>

        <footer class="ai-composer">
          <textarea
            v-model="prompt"
            rows="2"
            placeholder="试试：福田区 ATM、10 万以下小区、中心区花园周边 1 公里…"
            @keydown.enter.exact.prevent="send()"
          ></textarea>
          <button type="button" :disabled="loading || !prompt.trim()" @click="send()">发送</button>
        </footer>
      </section>
    </transition>

    <button class="ai-fab" type="button" @click="toggle">
      <span class="ai-fab-avatar">
        <img v-if="!mascotFailed" src="/ai-mascot.svg" alt="小邻" @error="mascotFailed = true" />
        <span v-else>邻</span>
      </span>
      <span class="ai-fab-copy">
        <b>问问小邻</b>
        <small>AI 找房 · 找银行</small>
      </span>
      <span class="ai-fab-dot"></span>
    </button>
  </div>
</template>

<style scoped>
.ai-assistant {
  position: fixed;
  right: 22px;
  bottom: 22px;
  z-index: 120;
  font-family: "Noto Sans SC", "Microsoft YaHei", sans-serif;
}
.ai-fab {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 7px 14px 7px 8px;
  border: 1px solid #d7e8de;
  border-radius: 999px;
  color: #174c38;
  background: rgba(255, 255, 255, .96);
  box-shadow: 0 10px 32px rgba(28, 78, 57, .18);
  cursor: pointer;
  transition: transform .18s ease, box-shadow .18s ease;
}
.ai-fab:hover { transform: translateY(-2px); box-shadow: 0 14px 38px rgba(28, 78, 57, .24); }
.ai-fab-avatar, .ai-head-avatar, .ai-message-avatar {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  overflow: hidden;
  border-radius: 50%;
  background: #e9f5ee;
  color: #1f6a4d;
  font-weight: 800;
}
.ai-head-avatar, .ai-message-avatar { width: 34px; height: 34px; flex: 0 0 auto; }
.ai-fab-avatar img, .ai-head-avatar img, .ai-message-avatar img { width: 100%; height: 100%; object-fit: cover; }
.ai-fab-copy { display: flex; flex-direction: column; align-items: flex-start; line-height: 1.2; }
.ai-fab-copy b { font-size: 13px; }
.ai-fab-copy small { color: #7a9185; font-size: 9px; margin-top: 3px; }
.ai-fab-dot { width: 7px; height: 7px; border-radius: 50%; background: #4fb47f; box-shadow: 0 0 0 4px rgba(79, 180, 127, .13); }
.ai-panel {
  position: absolute;
  right: 0;
  bottom: 64px;
  width: min(390px, calc(100vw - 32px));
  height: min(620px, calc(100vh - 110px));
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border: 1px solid #d6e6dc;
  border-radius: 24px;
  background: #fbfefc;
  box-shadow: 0 24px 70px rgba(24, 60, 44, .25);
}
.ai-panel-head { display: flex; align-items: center; gap: 10px; padding: 15px 16px 12px; border-bottom: 1px solid #e4eee8; background: linear-gradient(120deg, #f3faf6, #fbfefc); }
.ai-head-copy { flex: 1; min-width: 0; }
.ai-name { color: #173f2e; font-weight: 800; font-size: 14px; }
.ai-name span { color: #2d7f5d; font-size: 10px; font-weight: 600; margin-left: 2px; }
.ai-status { display: flex; align-items: center; gap: 5px; margin-top: 4px; color: #80948a; font-size: 9px; }
.ai-status i { width: 6px; height: 6px; border-radius: 50%; background: #d2a24b; }
.ai-status i.model { background: #3ead77; box-shadow: 0 0 0 3px rgba(62, 173, 119, .14); }
.ai-close { width: 28px; height: 28px; border: 0; border-radius: 50%; color: #7c9186; background: #eef5f0; font-size: 18px; line-height: 1; cursor: pointer; }
.ai-messages { flex: 1; overflow-y: auto; padding: 15px 14px 8px; background: linear-gradient(180deg, rgba(242, 249, 245, .55), transparent 30%); }
.ai-message { display: flex; gap: 8px; margin-bottom: 14px; }
.ai-message.user { justify-content: flex-end; }
.ai-message-body { max-width: 85%; }
.ai-message.user .ai-message-body { max-width: 82%; }
.ai-message-body > p { margin: 0; padding: 10px 12px; border-radius: 4px 14px 14px 14px; color: #315344; background: #fff; border: 1px solid #e0eee6; font-size: 11px; line-height: 1.65; box-shadow: 0 2px 8px rgba(31, 106, 77, .04); }
.ai-message.user .ai-message-body > p { border-radius: 14px 4px 14px 14px; color: #fff; background: #1f6a4d; border-color: #1f6a4d; }
.ai-message.error .ai-message-body > p { color: #9a4d40; background: #fff5f1; border-color: #f1d8cf; }
.ai-suggestions { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 8px; }
.ai-suggestions button { padding: 6px 9px; border: 1px solid #cfe5d7; border-radius: 999px; color: #2d7355; background: #f5fbf7; font-size: 9px; cursor: pointer; }
.ai-suggestions button:hover { background: #e9f6ee; }
.ai-tags { display: flex; flex-wrap: wrap; align-items: center; gap: 5px; margin: 7px 0 6px; }
.ai-tags span { padding: 3px 7px; border-radius: 999px; color: #4f7562; background: #eaf4ee; font-size: 8px; }
.ai-tags strong { margin-left: auto; color: #1f6a4d; font-size: 9px; }
.ai-results { display: grid; gap: 7px; }
.ai-result-item { display: flex; gap: 8px; padding: 9px; border: 1px solid #e1ece5; border-radius: 13px; background: #fff; }
.ai-result-icon { flex: 0 0 auto; width: 30px; height: 30px; display: grid; place-items: center; border-radius: 9px 9px 9px 3px; color: #fff; font-size: 10px; font-weight: 800; background: #1f6a4d; }
.ai-result-icon.community { background: #c78635; }
.ai-result-icon.facility { background: #2f7d8a; }
.ai-result-icon.rent { background: #8a6d3b; }
.ai-result-copy { flex: 1; min-width: 0; }
.ai-result-copy b { display: block; overflow: hidden; color: #24493a; font-size: 10px; text-overflow: ellipsis; white-space: nowrap; }
.ai-result-copy small { display: block; overflow: hidden; margin-top: 2px; color: #8a9b92; font-size: 8px; text-overflow: ellipsis; white-space: nowrap; }
.ai-result-copy em { display: block; margin-top: 4px; color: #2f7a59; font-size: 8px; font-style: normal; }
.ai-result-actions { display: flex; flex-direction: column; gap: 3px; }
.ai-result-actions button { padding: 3px 5px; border: 0; border-radius: 6px; color: #2b7455; background: #eef7f1; font-size: 8px; cursor: pointer; }
.ai-empty { padding: 10px; border-radius: 10px; color: #8b9a92; background: #f5f9f6; font-size: 10px; line-height: 1.6; }
.ai-map-all { width: 100%; margin-top: 8px; padding: 8px; border: 1px solid #cde4d6; border-radius: 10px; color: #1f6a4d; background: #f1faf4; font-size: 10px; font-weight: 700; cursor: pointer; }
.ai-map-all.secondary { margin-top: 5px; background: #fff; }
.ai-quick-replies { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 8px; }
.ai-quick-replies button { padding: 5px 8px; border: 1px solid #cfe5d7; border-radius: 999px; color: #2d7355; background: #fff; font-size: 9px; cursor: pointer; }
.ai-quick-replies button:hover { background: #e9f6ee; }
.ai-buying-list { display: grid; gap: 8px; margin-top: 9px; }
.ai-buying-card { padding: 10px; border: 1px solid #e0ece5; border-radius: 13px; background: #fff; }
.ai-buying-card header { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.ai-buying-card header b { overflow: hidden; color: #214839; font-size: 11px; text-overflow: ellipsis; white-space: nowrap; }
.ai-buying-card header span { flex: 0 0 auto; padding: 2px 6px; border-radius: 999px; color: #2d7355; background: #edf7f1; font-size: 8px; }
.ai-buying-address { overflow: hidden; margin: 4px 0 5px; color: #8a9b92; font-size: 8px; text-overflow: ellipsis; white-space: nowrap; }
.ai-buying-price { margin: 0 0 3px; color: #1f6a4d; font-size: 11px; font-weight: 800; }
.ai-buying-meta { margin: 0 0 5px; color: #6d8176; font-size: 9px; line-height: 1.5; }
.ai-buying-facilities { padding: 5px 7px; border-radius: 8px; color: #315f49; background: #f2f9f4; font-size: 9px; line-height: 1.5; }
.ai-buying-reasons { margin: 6px 0 0; padding-left: 14px; color: #65786d; font-size: 9px; line-height: 1.55; }
.ai-buying-actions { display: flex; gap: 6px; margin-top: 7px; }
.ai-buying-actions button { padding: 4px 8px; border: 1px solid #cde4d6; border-radius: 7px; color: #1f6a4d; background: #f4fbf6; font-size: 8px; cursor: pointer; }
.ai-comparison { margin-top: 9px; padding: 9px; border: 1px solid #e0ece5; border-radius: 12px; background: #fff; overflow-x: auto; }
.ai-comparison-head { margin-bottom: 6px; color: #214839; font-size: 10px; font-weight: 800; }
.ai-comparison table { width: 100%; border-collapse: collapse; font-size: 8px; }
.ai-comparison th, .ai-comparison td { padding: 5px 4px; border-bottom: 1px solid #eef4f0; text-align: left; white-space: nowrap; }
.ai-comparison th { color: #6d8176; font-weight: 600; }
.ai-comparison td:first-child { color: #8a9b92; }
.ai-composer { display: flex; gap: 7px; padding: 10px 12px 12px; border-top: 1px solid #e3ede7; background: rgba(255, 255, 255, .92); }
.ai-composer textarea { flex: 1; resize: none; min-height: 40px; max-height: 84px; padding: 9px 10px; border: 1px solid #d8e7de; border-radius: 12px; outline: none; color: #2e5141; background: #f7fbf8; font: inherit; font-size: 10px; line-height: 1.5; }
.ai-composer textarea:focus { border-color: #8ec6a8; box-shadow: 0 0 0 3px rgba(70, 160, 112, .1); }
.ai-composer > button { align-self: flex-end; padding: 9px 13px; border: 0; border-radius: 10px; color: #fff; background: #1f6a4d; font-size: 10px; font-weight: 700; cursor: pointer; }
.ai-composer > button:disabled { opacity: .42; cursor: not-allowed; }
.ai-typing { display: flex; gap: 4px; padding: 12px; border: 1px solid #e0eee6; border-radius: 4px 14px 14px 14px; background: #fff; }
.ai-typing i { width: 5px; height: 5px; border-radius: 50%; background: #76b294; animation: ai-blink 1s infinite alternate; }
.ai-typing i:nth-child(2) { animation-delay: .2s; }
.ai-typing i:nth-child(3) { animation-delay: .4s; }
@keyframes ai-blink { to { opacity: .25; transform: translateY(-2px); } }
.ai-panel-enter-active, .ai-panel-leave-active { transition: opacity .18s ease, transform .18s ease; }
.ai-panel-enter-from, .ai-panel-leave-to { opacity: 0; transform: translateY(8px) scale(.98); }
@media (max-width: 760px) {
  .ai-assistant { right: 12px; bottom: 12px; }
  .ai-fab-copy { display: none; }
  .ai-fab { padding: 6px; }
  .ai-panel { right: 0; bottom: 58px; height: min(70vh, 560px); }
}
</style>
