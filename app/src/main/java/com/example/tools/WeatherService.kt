package com.example.tools

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class WeatherSummary(
    val available: Boolean,
    val summary: String
)

object WeatherService {

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun fetchCurrentWeather(
        context: Context,
        toolsExecutor: DeviceToolsExecutor
    ): WeatherSummary {
        if (!isOnline(context)) {
            return WeatherSummary(false, "Weather unavailable while offline.")
        }
        val loc = toolsExecutor.getOneShotLocationLink()
        if (!loc.success) {
            return WeatherSummary(
                false,
                "Weather skipped because location is unavailable (${loc.message})."
            )
        }
        val lat = loc.data["latitude"] ?: return WeatherSummary(false, "Latitude unavailable.")
        val lng = loc.data["longitude"] ?: return WeatherSummary(false, "Longitude unavailable.")

        return withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                val url = URL(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lng&current=temperature_2m,weather_code,wind_speed_10m"
                )
                conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
                    requestMethod = "GET"
                }
                if (conn.responseCode != 200) {
                    return@withContext WeatherSummary(false, "Weather service returned HTTP ${conn.responseCode}.")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val current = json.getJSONObject("current")
                val temp = current.optDouble("temperature_2m", Double.NaN)
                val wind = current.optDouble("wind_speed_10m", Double.NaN)
                val code = current.optInt("weather_code", -1)
                val cond = describeWmoCode(code)
                val tempStr = if (temp.isNaN()) "" else "${temp.toInt()}°C"
                val windStr = if (wind.isNaN()) "" else ", wind ${wind.toInt()} km/h"
                WeatherSummary(true, "$cond, $tempStr$windStr".trim(',', ' '))
            } catch (e: Exception) {
                WeatherSummary(false, "Could not fetch weather: ${e.localizedMessage ?: "network error"}")
            } finally {
                conn?.disconnect()
            }
        }
    }

    private fun describeWmoCode(code: Int): String = when (code) {
        0 -> "Clear sky"
        1, 2, 3 -> "Partly cloudy"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Light drizzle"
        61, 63, 65 -> "Rain"
        71, 73, 75 -> "Snow"
        80, 81, 82 -> "Rain showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Moderate weather"
    }
}
