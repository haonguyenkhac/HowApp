package com.example.howapp.utils

import com.example.howapp.data.QiType

/**
 * Ngũ hành tương sinh tương khắc. Tách riêng khỏi BattleCalculator vì quan hệ ngũ hành
 * còn dùng cho thu phục, thiên thời và về sau là pháp bảo, không chỉ cho sát thương.
 *
 * Tương khắc: Kim khắc Mộc → Mộc khắc Thổ → Thổ khắc Thủy → Thủy khắc Hỏa → Hỏa khắc Kim.
 * Tương sinh: Mộc sinh Hỏa → Hỏa sinh Thổ → Thổ sinh Kim → Kim sinh Thủy → Thủy sinh Mộc.
 * CHAOS (Hỗn Độn) đứng ngoài vòng ngũ hành: đánh mạnh hơn nhưng cũng chịu đòn nặng hơn.
 */
object ElementSystem {

    private val KHAC: Map<QiType, QiType> = mapOf(
        QiType.METAL to QiType.WOOD,
        QiType.WOOD to QiType.EARTH,
        QiType.EARTH to QiType.WATER,
        QiType.WATER to QiType.FIRE,
        QiType.FIRE to QiType.METAL
    )

    private val SINH: Map<QiType, QiType> = mapOf(
        QiType.WOOD to QiType.FIRE,
        QiType.FIRE to QiType.EARTH,
        QiType.EARTH to QiType.METAL,
        QiType.METAL to QiType.WATER,
        QiType.WATER to QiType.WOOD
    )

    enum class Relation {
        /** Bên đánh khắc bên đỡ — sát thương tăng mạnh. */
        KHAC,
        /** Bên đánh bị bên đỡ khắc — sát thương giảm. */
        BI_KHAC,
        /** Bên đánh sinh bên đỡ — vô tình bồi bổ đối phương. */
        SINH,
        /** Có Hỗn Độn tham gia — ngoài vòng ngũ hành, hai bên đều dữ dội hơn. */
        HON_DON,
        TRUNG_TINH
    }

    fun relationOf(attacker: QiType, defender: QiType): Relation = when {
        attacker == QiType.CHAOS || defender == QiType.CHAOS -> Relation.HON_DON
        KHAC[attacker] == defender -> Relation.KHAC
        KHAC[defender] == attacker -> Relation.BI_KHAC
        SINH[attacker] == defender -> Relation.SINH
        else -> Relation.TRUNG_TINH
    }

    fun attackMultiplier(attacker: QiType, defender: QiType): Float =
        when (relationOf(attacker, defender)) {
            Relation.KHAC -> 1.35f
            Relation.BI_KHAC -> 0.75f
            Relation.SINH -> 0.90f
            Relation.HON_DON -> 1.15f
            Relation.TRUNG_TINH -> 1.0f
        }

    /** Câu mô tả cho battle log; trả null khi quan hệ trung tính (không cần nhắc). */
    fun logLine(attacker: QiType, defender: QiType): String? =
        when (relationOf(attacker, defender)) {
            Relation.KHAC -> "Ngũ hành tương khắc — ${label(attacker)} chế ${label(defender)}, sát thương tăng mạnh!"
            Relation.BI_KHAC -> "Bị ngũ hành áp chế — ${label(defender)} khắc ${label(attacker)}, sát thương suy giảm."
            Relation.SINH -> "${label(attacker)} sinh ${label(defender)}, vô tình bồi bổ đối phương."
            Relation.HON_DON -> "Hỗn Độn khí tràn ra, ngoài vòng ngũ hành, đòn đánh dữ dội hơn thường."
            Relation.TRUNG_TINH -> null
        }

    fun label(qi: QiType): String = when (qi) {
        QiType.FIRE -> "Hỏa"
        QiType.WATER -> "Thủy"
        QiType.WOOD -> "Mộc"
        QiType.METAL -> "Kim"
        QiType.EARTH -> "Thổ"
        QiType.CHAOS -> "Hỗn Độn"
    }
}
