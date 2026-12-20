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

const MILESTONE_ORDER = {
  '': 0,
  FAR: 1,
  APPROACHING: 2,
  NEAR: 3,
  ARRIVED: 4
}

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
    return { accent: '#EF4444', secondary: '#FF6B6B', bgTint: '#260B0F', label: 'Ma' }
  }
  if (path === 'CHAOS') {
    return { accent: '#22D3EE', secondary: '#FACC15', bgTint: '#081C24', label: 'Hỗn' }
  }
  return { accent: '#FACC15', secondary: '#22D3EE', bgTint: '#1E1A08', label: 'Chính' }
}

export function milestoneStyle(milestone) {
  if (milestone === 'ARRIVED') return { color: '#4ADE80', label: 'ĐÃ TỚI' }
  if (milestone === 'NEAR') return { color: '#FACC15', label: 'GẦN ĐÍCH' }
  if (milestone === 'APPROACHING') return { color: '#22D3EE', label: 'SẮP TỚI' }
  return { color: '#94A3B8', label: 'ĐANG DẪN' }
}

export function sanitizeArrow(raw) {
  if (!raw) return '↑'
  if (raw === '⬆') return '↑'
  if (raw === '➡') return '→'
  if (raw === '⬇') return '↓'
  if (raw === '⬅') return '←'
  return raw
}

export function formatSyncAge(ts) {
  if (!ts || ts <= 0) return 'Chưa ĐB'
  const diffSec = Math.max(0, Math.floor((Date.now() - ts) / 1000))
  if (diffSec < 60) return 'Vừa xong'
  const diffMin = Math.floor(diffSec / 60)
  if (diffMin < 60) return `${diffMin}p trước`
  const diffHr = Math.floor(diffMin / 60)
  if (diffHr < 24) return `${diffHr}g trước`
  return `${Math.floor(diffHr / 24)}n trước`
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
    navEtaMinutes: 0,
    navMilestone: '',
    lastNavMilestone: '',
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

/** Cộng dồn bước mới từ cảm biến trên vòng theo hệ số EXP từ HowAPP. */
export function recordSensorSteps(state, rawSteps) {
  if (typeof rawSteps !== 'number' || rawSteps < 0) return false
  if (state.lastSensorSteps < 0 || rawSteps < state.lastSensorSteps) {
    state.lastSensorSteps = rawSteps
    return false
  }
  const delta = rawSteps - state.lastSensorSteps
  if (delta <= 0) return false
  state.lastSensorSteps = rawSteps
  state.pendingDeltaSteps += delta
  state.totalExp += delta * 0.1 * (state.expMultiplier || 1.0)
  if (state.totalExp >= state.expGoal) {
    state.breakthroughReady = true
  }
  return true
}

export function recordHeartRate(state, bpm) {
  if (typeof bpm !== 'number' || bpm < 30 || bpm > 240) return false
  state.heartRate = Math.round(bpm)
  state.hrSum += state.heartRate
  state.hrCount += 1
  if (state.hrMax === 0 || state.heartRate > state.hrMax) state.hrMax = state.heartRate
  if (state.hrMin === 0 || state.heartRate < state.hrMin) state.hrMin = state.heartRate
  return true
}

export function recordStillSecond(state) {
  state.pendingMeditationSec += 1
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

/**
 * Áp dụng gói SYNC_STATE gửi từ HowAPP Android.
 * Trả về { state, navMilestoneAdvanced } để rung thông báo khi tiến gần mục tiêu.
 */
export function applySyncSnapshot(state, payload) {
  if (!payload || payload.type !== 'SYNC_STATE') {
    return { state, navMilestoneAdvanced: false }
  }
  const prevMilestone = state.navMilestone || ''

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
  state.navArrow = payload.navTarget ? sanitizeArrow(payload.navArrow) : ''
  state.navDistanceMeters = payload.navTarget ? Math.max(0, Number(payload.navDistanceMeters) || 0) : 0
  state.navHint = payload.navTarget ? (payload.navHint || '') : ''
  state.navEtaMinutes = payload.navTarget ? Math.max(0, Number(payload.navEtaMinutes) || 0) : 0
  state.navMilestone = payload.navTarget ? (payload.navMilestone || inferMilestone(state.navDistanceMeters)) : ''
  state.lastNavMilestone = prevMilestone
  state.pendingDeltaSteps = 0
  state.pendingMeditationSec = 0
  state.hrSum = 0
  state.hrCount = 0
  state.hrMax = state.heartRate
  state.hrMin = state.heartRate
  state.lastSyncTs = Date.now()

  const advanced = Boolean(
    state.navTarget &&
    (MILESTONE_ORDER[state.navMilestone] || 0) > (MILESTONE_ORDER[prevMilestone] || 0) &&
    (state.navMilestone === 'NEAR' || state.navMilestone === 'ARRIVED')
  )
  return { state, navMilestoneAdvanced: advanced }
}

function inferMilestone(distanceMeters) {
  if (distanceMeters <= 15) return 'ARRIVED'
  if (distanceMeters <= 40) return 'NEAR'
  if (distanceMeters <= 100) return 'APPROACHING'
  return 'FAR'
}
