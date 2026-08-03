package com.example.howapp.data

enum class StatKey { STR, DEX, CON, INT, WIS, WIL, CHA, LUK, PER, RES }

enum class WeatherType(
    val label: String,
    val flavorText: String,
    val qi: QiType,
    val expMultiplier: Float,
    val bonusStat: StatKey? = null,
    val bonusAmount: Float = 0f,
    val penaltyStat: StatKey? = null,
    val penaltyAmount: Float = 0f
) {
    CLEAR(
        label = "Quang Đãng",
        flavorText = "Trời trong, Hỏa khí bộc phát, khí sắc Đạo Hữu rạng rỡ.",
        qi = QiType.FIRE,
        expMultiplier = 1.15f,
        bonusStat = StatKey.CHA,
        bonusAmount = 0.5f
    ),
    PARTLY_CLOUDY(
        label = "Ít Mây",
        flavorText = "Tiết trời dễ chịu, thích hợp vận động gân cốt.",
        qi = QiType.WOOD,
        expMultiplier = 1.0f,
        bonusStat = StatKey.DEX,
        bonusAmount = 0.2f
    ),
    OVERCAST(
        label = "Âm U",
        flavorText = "Mây đen che phủ trời đất, tâm trí tĩnh lặng dễ tập trung tư duy.",
        qi = QiType.EARTH,
        expMultiplier = 0.9f,
        bonusStat = StatKey.INT,
        bonusAmount = 0.3f
    ),
    FOG(
        label = "Sương Mù",
        flavorText = "Sương mù mờ ảo che khuất tầm nhìn nhưng ẩn chứa kỳ ngộ bất ngờ.",
        qi = QiType.EARTH,
        expMultiplier = 0.85f,
        bonusStat = StatKey.WIS,
        bonusAmount = 0.3f,
        penaltyStat = StatKey.PER,
        penaltyAmount = 0.2f
    ),
    DRIZZLE(
        label = "Mưa Phùn",
        flavorText = "Mưa phùn nhẹ nhàng, Thủy khí thấm nhuần cơ thể.",
        qi = QiType.WATER,
        expMultiplier = 1.0f,
        bonusStat = StatKey.CON,
        bonusAmount = 0.3f
    ),
    RAIN(
        label = "Mưa",
        flavorText = "Mưa lớn tầm tã, Thủy khí nồng đậm bồi bổ căn cơ.",
        qi = QiType.WATER,
        expMultiplier = 1.05f,
        bonusStat = StatKey.CON,
        bonusAmount = 0.5f
    ),
    RAIN_SHOWER(
        label = "Mưa Rào",
        flavorText = "Mưa rào bất chợt, phản xạ né tránh giúp luyện thân pháp.",
        qi = QiType.WATER,
        expMultiplier = 1.1f,
        bonusStat = StatKey.DEX,
        bonusAmount = 0.4f
    ),
    FREEZING_RAIN(
        label = "Mưa Băng",
        flavorText = "Mưa lạnh buốt giá, Kim khí sắc lạnh tôi luyện kháng tính.",
        qi = QiType.METAL,
        expMultiplier = 1.0f,
        bonusStat = StatKey.RES,
        bonusAmount = 0.5f,
        penaltyStat = StatKey.CHA,
        penaltyAmount = 0.2f
    ),
    SNOW(
        label = "Tuyết Rơi",
        flavorText = "Cảnh tuyết hiếm có, tâm trí thanh tịnh khai mở ngộ tính.",
        qi = QiType.METAL,
        expMultiplier = 1.25f,
        bonusStat = StatKey.WIS,
        bonusAmount = 0.5f
    ),
    THUNDERSTORM(
        label = "Giông Sét",
        flavorText = "Sấm sét gầm vang tựa lôi kiếp nhỏ, tôi luyện đạo tâm kiên định.",
        qi = QiType.CHAOS,
        expMultiplier = 1.3f,
        bonusStat = StatKey.WIL,
        bonusAmount = 0.6f
    ),
    HAILSTORM(
        label = "Mưa Đá",
        flavorText = "Mưa đá tàn khốc, rèn luyện thân thể cường tráng nhưng gây tổn thương.",
        qi = QiType.CHAOS,
        expMultiplier = 1.2f,
        bonusStat = StatKey.STR,
        bonusAmount = 0.6f,
        penaltyStat = StatKey.CON,
        penaltyAmount = 0.2f
    ),
    WINDY(
        label = "Cuồng Phong",
        flavorText = "Gió lớn thổi qua, Mộc khí dồi dào giúp luyện thân pháp linh hoạt.",
        qi = QiType.WOOD,
        expMultiplier = 1.1f,
        bonusStat = StatKey.DEX,
        bonusAmount = 0.5f
    );

    companion object {
        private const val WINDY_THRESHOLD_KMH = 30.0

        /** Map mã thời tiết WMO (Open-Meteo) sang loại thời tiết trong game. */
        fun fromWmoCode(code: Int, windSpeedKmh: Double): WeatherType {
            val isWindy = windSpeedKmh >= WINDY_THRESHOLD_KMH
            return when (code) {
                0 -> if (isWindy) WINDY else CLEAR
                1, 2 -> if (isWindy) WINDY else PARTLY_CLOUDY
                3 -> OVERCAST
                45, 48 -> FOG
                51, 53, 55, 56, 57 -> DRIZZLE
                61, 63, 65 -> RAIN
                66, 67 -> FREEZING_RAIN
                71, 73, 75, 77, 85, 86 -> SNOW
                80, 81, 82 -> RAIN_SHOWER
                95 -> THUNDERSTORM
                96, 99 -> HAILSTORM
                else -> PARTLY_CLOUDY
            }
        }
    }
}

data class WeatherInfo(
    val type: WeatherType = WeatherType.PARTLY_CLOUDY,
    val temp: Double = 27.0,
    val windSpeedKmh: Double = 0.0,
    val precipitationChance: Int = 0
)
