import storage from '@system.storage'

const STORAGE_KEY = 'HOWAPP_VELA_STATE_V1'

const MAJOR_REALMS = [
  'Luyện Khí', 'Trúc Cơ', 'Kim Đan', 'Nguyên Anh', 'Hóa Thần',
  'Luyện Hư', 'Hợp Thể', 'Đại Thừa', 'Độ Kiếp', 'Chân Tiên',
  'Kim Tiên', 'Thái Ất', 'Đại La', 'Đạo Tổ', 'Thần Linh',
  'Vĩnh Hằng', 'Hư Vô', 'Sáng Thế', 'Hỗn Độn', 'Thái Sơ'
]

const SUB_SUFFIXES = [
  'Sơ Kỳ', 'Trung Kỳ', 'Hậu Kỳ', 'Viên Mãn', 'Đỉnh Phong',
  'Nửa Bước Đột Phá', 'Củng Cố Căn Cơ', 'Chạm Quy Luật',
  'Dung Hợp Thiên Địa', 'Nghịch Thiên'
]

export function getRealmParts(level) {
  const safe = Math.max(0, Math.floor(level || 1))
  const majorIdx = Math.floor(safe / 10)
  const minorIdx = safe % 10
  const major = majorIdx < MAJOR_REALMS.length
    ? MAJOR_REALMS[majorIdx]
    : `Thượng Cổ T.${majorIdx - MAJOR_REALMS.length + 1}`
  return { major, minor: SUB_SUFFIXES[minorIdx] }
}

export function isYangHour(hour) {
  return hour >= 5 && hour <= 17
}

export function pathPalette(path) {
  if (path === 'DEMONIC') {
    return { accent: '#EF4444', secondary: '#FF4D4D', bgTint: '#260B0F', label: 'Ma Đạo' }
  }
  if (path === 'CHAOS') {
    return { accent: '#00FFFF', secondary: '#FFD700', bgTint: '#0A1E26', label: 'Hỗn Độn' }
  }
  return { accent: '#FACC15', secondary: '#00FFFF', bgTint: '#1F1B0B', label: 'Chính Đạo' }
}

export function defaultState() {
  return {
    userName: 'Đạo Hữu',
    level: 1,
    totalExp: 0,
    expGoal: 1000,
    path: 'ORTHODOX',
    dominantQi: 'EARTH',
    expMultiplier: 1.0,
    syncedSteps: 0,
    lastSensorSteps: -1,
    pendingDeltaSteps: 0,
    pendingMeditationSec: 0,
    heartRate: 0,
    hrSum: 0,
    hrCount: 0,
    hrMax: 0,
    hrMin: 0,
    spo2: 0,
    standingLinhDia: '',
    weatherName: 'Bình Lặng',
    breakthroughReady: false,
    navTarget: '',
    navArrow: '',
    navDistanceMeters: 0,
    navHint: '',
    lastSyncTs: 0
  }
}

export function loadState(callback) {
  try {
    storage.get({
      key: STORAGE_KEY,
      success(raw) {
        if (!raw) {
          callback(defaultState())
          return
        }
        try {
          callback(Object.assign(defaultState(), JSON.parse(raw)))
        } catch (e) {
          callback(defaultState())
        }
      },
      fail() {
        callback(defaultState())
      }
    })
  } catch (e) {
    callback(defaultState())
  }
}

export function saveState(state) {
  try {
    storage.set({
      key: STORAGE_KEY,
      value: JSON.stringify(state)
    })
  } catch (e) {
    // Bỏ qua lỗi ghi storage tạm thời
  }
}

/**
 * Cộng dồn bước mới đo được từ cảm biến trên vòng và tính EXP dự kiến
 * theo đúng hệ số đã đồng bộ từ HowAPP (deltaSteps * 0.1 * expMultiplier).
 */
export function recordSensorSteps(state, rawSteps) {
  if (typeof rawSteps !== 'number' || rawSteps < 0) return state
  if (state.lastSensorSteps < 0 || rawSteps < state.lastSensorSteps) {
    state.lastSensorSteps = rawSteps
    return state
  }
  const delta = rawSteps - state.lastSensorSteps
  if (delta <= 0) return state
  state.lastSensorSteps = rawSteps
  state.pendingDeltaSteps += delta
  state.totalExp += delta * 0.1 * (state.expMultiplier || 1.0)
  if (state.totalExp >= state.expGoal) {
    state.breakthroughReady = true
  }
  return state
}

export function recordHeartRate(state, bpm) {
  if (typeof bpm !== 'number' || bpm < 30 || bpm > 240) return state
  state.heartRate = Math.round(bpm)
  state.hrSum += state.heartRate
  state.hrCount += 1
  if (state.hrMax === 0 || state.heartRate > state.hrMax) state.hrMax = state.heartRate
  if (state.hrMin === 0 || state.heartRate < state.hrMin) state.hrMin = state.heartRate
  return state
}

export function recordStillSecond(state) {
  state.pendingMeditationSec += 1
  // 4.0 EXP mỗi phút tĩnh tọa khớp với CultivationViewModel.applyWatchReportJson
  state.totalExp += (4.0 / 60.0)
  if (state.totalExp >= state.expGoal) {
    state.breakthroughReady = true
  }
  return state
}

/** Tạo gói tin WATCH_REPORT khớp với WatchSyncProtocol.kt phía Android. */
export function buildWatchReport(state) {
  const avgHr = state.hrCount > 0 ? Math.round(state.hrSum / state.hrCount) : state.heartRate
  return {
    v: 1,
    type: 'WATCH_REPORT',
    deltaSteps: Math.max(0, Math.floor(state.pendingDeltaSteps)),
    meditationMinutes: Math.max(0, Math.floor(state.pendingMeditationSec / 60)),
    avgHr: avgHr || 0,
    maxHr: state.hrMax || 0,
    minHr: state.hrMin || 0,
    spo2: state.spo2 || 0,
    breakthroughRequested: Boolean(state.breakthroughReady),
    source: 'miband9-vela',
    ts: Date.now()
  }
}

/** Áp dụng gói SYNC_STATE gửi từ HowAPP Android và đặt lại bộ đếm delta đã gửi. */
export function applySyncSnapshot(state, payload) {
  if (!payload || payload.type !== 'SYNC_STATE') return state
  state.userName = payload.userName || state.userName
  state.level = Math.max(1, Number(payload.level) || state.level)
  state.totalExp = Math.max(0, Number(payload.totalExp) || 0)
  state.expGoal = Math.max(1, Number(payload.expGoal) || 1000)
  state.path = payload.path || state.path
  state.dominantQi = payload.dominantQi || state.dominantQi
  state.expMultiplier = Math.max(0.1, Number(payload.expMultiplier) || 1.0)
  state.syncedSteps = Math.max(0, Number(payload.steps) || 0)
  if (Number(payload.heartRate) > 0) state.heartRate = Number(payload.heartRate)
  if (Number(payload.spo2) > 0) state.spo2 = Number(payload.spo2)
  state.standingLinhDia = payload.standingLinhDia || ''
  state.weatherName = payload.weatherName || 'Bình Lặng'
  state.breakthroughReady = Boolean(payload.breakthroughReady)
  state.navTarget = payload.navTarget || ''
  state.navArrow = payload.navArrow || ''
  state.navDistanceMeters = Math.max(0, Number(payload.navDistanceMeters) || 0)
  state.navHint = payload.navHint || ''
  state.pendingDeltaSteps = 0
  state.pendingMeditationSec = 0
  state.hrSum = 0
  state.hrCount = 0
  state.hrMax = state.heartRate
  state.hrMin = state.heartRate
  state.lastSyncTs = Date.now()
  return state
}
