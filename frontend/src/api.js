import axios from 'axios'

const client = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: 15000
})

client.interceptors.request.use((config) => {
  const token = sessionStorage.getItem('poi_admin_token')
  if (token) {
    config.headers['X-Admin-Token'] = token
  }
  return config
})

client.interceptors.response.use(
  (response) => {
    const payload = response.data
    if (payload && payload.success === false) {
      return Promise.reject(new Error(payload.message || '请求失败'))
    }
    return payload?.data ?? payload
  },
  (error) => {
    if (error.response?.status === 401) {
      return Promise.reject(new Error(error.response?.data?.message || '管理员令牌无效或缺失'))
    }
    const status = error.response?.status
    const message = error.response
      ? (error.response.data?.message || `后端响应异常（HTTP ${status}）`)
      : (error.code === 'ECONNABORTED'
          ? '请求超时，请稍后重试'
          : '无法连接后端服务，请确认后端已启动，且当前访问地址已加入 CORS 白名单')
    return Promise.reject(new Error(message))
  }
)

export function fetchStats() {
  return client.get('/stats')
}

export function fetchBankDensity() {
  return client.get('/stats/bank-density')
}

export function fetchCompleteness() {
  return client.get('/stats/completeness')
}

export function fetchBanks(params = {}) {
  return client.get('/banks', { params })
}

export function fetchAllBanks(params = {}) {
  return client.get('/banks/list', { params: { limit: 500, ...params } })
}

export function fetchAllCommunities(params = {}) {
  return client.get('/communities/list', { params: { limit: 500, ...params } })
}

export function fetchCommunities(params = {}) {
  return client.get('/communities', { params })
}

export function fetchNearbyBanks(communityId, radius = 1000, serviceType = '') {
  return client.get(`/communities/${communityId}/nearby-banks`, {
    params: { radius, limit: 100, serviceType: serviceType || undefined }
  })
}

export function fetchNearbyCommunities(bankId, radius = 1000) {
  return client.get(`/banks/${bankId}/nearby-communities`, {
    params: { radius, limit: 100 }
  })
}

export function fetchCommunityFacilities(communityId, radius = 1000) {
  return client.get(`/communities/${communityId}/facilities`, {
    params: { radius, limit: 10 }
  })
}

export function fetchCitySummary(params = {}) {
  return client.get('/city/summary', { params })
}

export function fetchCityFacilities(params = {}) {
  return client.get('/city/facilities', { params })
}

export function fetchCityFacilitiesMap(params = {}) {
  return client.get('/city/facilities/map', { params })
}

export function fetchCityDataQuality() {
  return client.get('/city/data-quality')
}

export function fetchGeocodeGaps(params = {}) {
  return client.get('/admin/city/geocode-gaps', { params })
}

export function geocodeFacility(payload) {
  return client.post('/admin/city/geocode', payload)
}

export function fetchCityRents(params = {}) {
  return client.get('/city/rents', { params })
}

export function fetchCityPresales(params = {}) {
  return client.get('/city/presales', { params })
}

export function fetchCityReferencePrices(params = {}) {
  return client.get('/city/reference-prices', { params })
}

export function fetchCityPropertyEvaluations(params = {}) {
  return client.get('/city/property-evaluations', { params })
}

export function fetchCityTransactions(params = {}) {
  return client.get('/city/transactions', { params })
}

export function fetchCityTransactionSummary(params = {}) {
  return client.get('/city/transactions/summary', { params })
}

export function submitFeedback(payload) {
  return client.post('/feedback/submit', payload)
}

export function fetchFeedback(params = {}) {
  return client.get('/feedback/list', { params })
}

export function auditFeedback(id, payload) {
  return client.post(`/feedback/${id}/audit`, payload)
}

export function fetchTasks(params = {}) {
  return client.get('/crawl/tasks', { params })
}

export function fetchTask(id) {
  return client.get(`/crawl/tasks/${id}`)
}

export function autoCrawlArea(lng, lat, radius = 1500) {
  return client.post('/auto-crawl', null, { params: { lng, lat, radius } })
}

export function fetchAutoCrawlTask(id) {
  return client.get(`/auto-crawl/${id}`)
}

export function runTask(id) {
  return client.post(`/crawl/tasks/${id}/run`)
}

export function createCrawlTask(payload) {
  return client.post('/crawl/manual', payload)
}

export function fetchHotspots(limit = 8) {
  return client.get('/hotspots', { params: { limit } })
}

export function refreshHotspots(limit = 5, execute = false) {
  return client.post('/crawl/hotspots/refresh', null, { params: { limit, execute } })
}

export function updateBank(id, payload) {
  return client.put(`/admin/banks/${id}`, payload)
}

export function updateCommunity(id, payload) {
  return client.put(`/admin/communities/${id}`, payload)
}

export function importPropertyProjects(file) {
  const form = new FormData()
  form.append('file', file)
  return client.post('/admin/property-projects/import', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function importHousingListings(file) {
  const form = new FormData()
  form.append('file', file)
  return client.post('/admin/housing-listings/import', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function importRentReferences(file) {
  const form = new FormData()
  form.append('file', file)
  return client.post('/admin/rent-references/import', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function importBuildYears(file) {
  const form = new FormData()
  form.append('file', file)
  return client.post('/admin/build-years/import', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function importReferencePrices(file) {
  const form = new FormData()
  form.append('file', file)
  return client.post('/admin/community-prices/import', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function importCommunityCsv(file) {
  const form = new FormData()
  form.append('file', file)
  return client.post('/admin/communities/import', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function getAdminToken() {
  return sessionStorage.getItem('poi_admin_token') || ''
}

export function setAdminToken(token) {
  if (token) {
    sessionStorage.setItem('poi_admin_token', token)
  } else {
    sessionStorage.removeItem('poi_admin_token')
  }
}

export function fetchAiStatus() {
  return client.get('/ai/status')
}

export function aiSearch(prompt) {
  return client.post('/ai/search', { prompt })
}

export function aiChat(prompt, history = []) {
  return client.post('/ai/chat', { prompt, history })
}

export function triageFeedback(id) {
  return client.post(`/admin/feedback/${id}/triage`)
}

export default client

