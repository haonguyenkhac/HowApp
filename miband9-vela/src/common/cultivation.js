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

export function qiBadge(qi) {
  if (qi === 'FIRE') return { label: 'HỎA', color: '#F97316' }
  if (qi === 'WATER') return { label: 'THỦY', color: '#38BDF8' }
  if (qi === 'WOOD') return { label: 'MỘC', color: '#4ADE80' }
  if (qi === 'METAL') return { label: 'KIM', color: '#E2E8F0' }
  return { label: 'THỔ', color: '#FACC15' }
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

function expandPath(code) {
  if (code === 'D') return 'DEMONIC'
  if (code === 'C') return 'CHAOS'
  if (code === 'O') return 'ORTHODOX'
  return code
}

export function isSyncStatePayload(payload) {
  return Boolean(payload && (payload.type === 'SYNC_STATE' || payload.t === 'S'))
}

/**
 * Áp dụng gói SYNC_STATE (cả bản đầy đủ lẫn bản nén khóa 2 ký tự) gửi từ HowAPP Android.
 * Trả về { state, navMilestoneAdvanced } để rung thông báo khi tiến gần mục tiêu.
 */
export function applySyncSnapshot(state, payload) {
  if (!isSyncStatePayload(payload)) {
    return { state, navMilestoneAdvanced: false }
  }
  const prevMilestone = state.navMilestone || ''

  state.userName = payload.userName || state.userName
  state.level = Math.max(1, Number(payload.level ?? payload.lv) || state.level)
  state.totalExp = Math.max(0, Number(payload.totalExp ?? payload.xp) || 0)
  state.expGoal = Math.max(1, Number(payload.expGoal ?? payload.xg) || 1000)
  const rawPath = payload.path || expandPath(payload.pa)
  if (rawPath) state.path = rawPath
  state.dominantQi = payload.dominantQi || state.dominantQi
  state.expMultiplier = Math.max(0.1, Number(payload.expMultiplier ?? payload.xm) || 1.0)
  const nextSteps = Number(payload.steps ?? payload.st)
  if (!Number.isNaN(nextSteps) && nextSteps >= 0) state.syncedSteps = nextSteps
  const nextHr = Number(payload.heartRate ?? payload.hr)
  if (nextHr > 0) state.heartRate = nextHr
  const nextSpo2 = Number(payload.spo2 ?? payload.o2)
  if (nextSpo2 > 0) state.spo2 = nextSpo2
  state.standingLinhDia = payload.standingLinhDia ?? payload.ld ?? ''
  if (payload.weatherName) state.weatherName = payload.weatherName
  state.breakthroughReady = Boolean(payload.breakthroughReady ?? payload.br)

  const navTarget = payload.navTarget ?? payload.nt ?? ''
  state.navTarget = navTarget
  state.navArrow = navTarget ? sanitizeArrow(payload.navArrow ?? payload.na) : ''
  state.navDistanceMeters = navTarget ? Math.max(0, Number(payload.navDistanceMeters ?? payload.nd) || 0) : 0
  state.navHint = navTarget ? (payload.navHint || '') : ''
  state.navEtaMinutes = navTarget ? Math.max(0, Number(payload.navEtaMinutes ?? payload.ne) || 0) : 0
  state.navMilestone = navTarget ? ((payload.navMilestone ?? payload.nm) || inferMilestone(state.navDistanceMeters)) : ''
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
