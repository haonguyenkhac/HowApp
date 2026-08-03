package com.example.howapp.utils

import com.example.howapp.data.QiType
import com.example.howapp.data.WeatherInfo

object CultivationUtils {

    /** Mỗi loại thời tiết ngoài đời thực gắn với một Linh Khí riêng (xem WeatherType). */
    fun determineQiType(weather: WeatherInfo): QiType = weather.type.qi


    fun isYin(hour: Int): Boolean {
        return hour in 18..23 || hour in 0..4
    }
    
    fun isYang(hour: Int): Boolean {
        return hour in 5..17
    }
}
