package com.example.howapp.data.map

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.osmdroid.util.GeoPoint
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Thin wrapper around OSM Nominatim's free, key-less search API — used so the
 * player can jump the map camera (and, in Thần Hành mode, their simulated
 * position) to any real-world place by name.
 */
object GeocodingService {

    suspend fun search(query: String, userAgent: String): GeoPoint? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = URL("https://nominatim.openstreetmap.org/search?q=$encoded&format=json&limit=1")
            connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            // Nominatim's usage policy requires a valid identifying User-Agent header.
            connection.setRequestProperty("User-Agent", userAgent)

            if (connection.responseCode != 200) return@withContext null
            val text = connection.inputStream.bufferedReader().use { it.readText() }
            val results = JSONArray(text)
            if (results.length() == 0) return@withContext null

            val first = results.getJSONObject(0)
            val lat = first.getString("lat").toDouble()
            val lon = first.getString("lon").toDouble()
            if (!lat.isFinite() || !lon.isFinite()) return@withContext null
            GeoPoint(lat, lon)
        } catch (e: Exception) {
            Log.e("GeocodingService", "Nominatim search error: ${e.message}")
            null
        } finally {
            runCatching { connection?.disconnect() }
        }
    }
}
