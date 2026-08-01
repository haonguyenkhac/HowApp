package com.example.howapp.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.howapp.data.map.Rarity
import com.example.howapp.ui.theme.CyanEnergy
import com.example.howapp.ui.theme.GoldTien
import com.example.howapp.ui.theme.GreenLife
import com.example.howapp.ui.theme.PurpleQi
import com.example.howapp.ui.theme.RedBlood

fun rarityColor(rarity: Rarity): Color = when (rarity) {
    Rarity.COMMON -> GreenLife
    Rarity.UNCOMMON -> CyanEnergy
    Rarity.RARE -> PurpleQi
    Rarity.EPIC -> RedBlood
    Rarity.LEGENDARY -> GoldTien
}

fun rarityColorArgb(rarity: Rarity): Int = rarityColor(rarity).toArgb()
