package com.example.howapp.utils

import com.example.howapp.data.QiType
import com.example.howapp.data.WeatherInfo

object CultivationUtils {
    
    fun determineQiType(hour: Int, weather: WeatherInfo): QiType {
        return when {
            hour in 5..10 && !weather.isRaining -> QiType.WOOD
            hour in 11..15 && weather.isSunny -> QiType.FIRE
            hour in 18..23 && weather.isRaining -> QiType.WATER
            hour in 17..21 && weather.temp < 25 -> QiType.METAL
            else -> QiType.EARTH
        }
    }
    
    fun isYin(hour: Int): Boolean {
        return hour in 18..23 || hour in 0..4
    }
    
    fun isYang(hour: Int): Boolean {
        return hour in 5..17
    }
}
