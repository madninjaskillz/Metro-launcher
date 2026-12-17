package dev.metro.launcher.data

import android.Manifest
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume

/**
 * The local weather for the weather tile, from Open-Meteo (free, no account or key). Uses your
 * rough location only; nothing else leaves the phone.
 */
object Weather {
    data class Now(
        val tempC: Double,
        val code: Int,
        val highC: Double?,
        val lowC: Double?,
        val isDay: Boolean,
        val place: String?,
        val fetchedAt: Long,
    )

    enum class Kind { Clear, PartCloud, Cloud, Fog, Drizzle, Rain, Snow, Storm }

    val now = MutableStateFlow<Now?>(null)
    val status = MutableStateFlow("")

    private const val PREFS = "weather"
    private const val FRESH_MS = 30L * 60 * 1000

    /** The key of the built-in weather tile, used when the phone has no weather app of its own. */
    const val BUILT_IN_KEY = "dev.metro.launcher/dev.metro.launcher.WeatherOpener"

    fun restore(context: Context) {
        if (now.value != null) return
        val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("last", null) ?: return
        now.value = runCatching { decode(JSONObject(json)) }.getOrNull()
    }

    /** Fetches fresh weather if the last reading is over half an hour old. Call off the main thread. */
    suspend fun refresh(context: Context, force: Boolean = false) {
        restore(context)
        val last = now.value
        if (!force && last != null && System.currentTimeMillis() - last.fetchedAt < FRESH_MS) return
        if (!Permissions.has(context, Manifest.permission.ACCESS_COARSE_LOCATION)) {
            status.value = "Needs location access."
            return
        }
        val location = locate(context) ?: run {
            status.value = "Couldn't find your location yet."
            return
        }
        val url = URL(
            "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f".format(java.util.Locale.US, location.latitude, location.longitude) +
                "&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1",
        )
        val body = runCatching {
            (url.openConnection() as HttpURLConnection).run {
                connectTimeout = 10_000
                readTimeout = 10_000
                try { inputStream.bufferedReader().use { it.readText() } } finally { disconnect() }
            }
        }.getOrElse {
            status.value = "Couldn't reach the weather service."
            return
        }
        val place = placeName(context, location)
        val reading = runCatching { parse(JSONObject(body), place, System.currentTimeMillis()) }.getOrNull() ?: return
        now.value = reading
        status.value = "Updated " + android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(reading.fetchedAt)) +
            (place?.let { " for $it" } ?: "") + "."
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("last", encode(reading).toString()).apply()
    }

    fun parse(o: JSONObject, place: String?, at: Long): Now {
        val cur = o.getJSONObject("current")
        val daily = o.optJSONObject("daily")
        return Now(
            tempC = cur.getDouble("temperature_2m"),
            code = cur.getInt("weather_code"),
            highC = daily?.optJSONArray("temperature_2m_max")?.optDouble(0)?.takeIf { !it.isNaN() },
            lowC = daily?.optJSONArray("temperature_2m_min")?.optDouble(0)?.takeIf { !it.isNaN() },
            isDay = cur.optInt("is_day", 1) == 1,
            place = place,
            fetchedAt = at,
        )
    }

    private fun encode(n: Now) = JSONObject().apply {
        put("t", n.tempC); put("c", n.code); put("d", n.isDay); put("at", n.fetchedAt)
        n.highC?.let { put("h", it) }; n.lowC?.let { put("l", it) }; n.place?.let { put("p", it) }
    }

    private fun decode(o: JSONObject) = Now(
        o.getDouble("t"), o.getInt("c"), o.optDouble("h").takeIf { !it.isNaN() }, o.optDouble("l").takeIf { !it.isNaN() },
        o.optBoolean("d", true), o.optString("p").ifBlank { null }, o.getLong("at"),
    )

    @Suppress("MissingPermission")
    private suspend fun locate(context: Context): Location? {
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val known = runCatching { lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time } }.getOrNull()
        if (known != null && System.currentTimeMillis() - known.time < 6L * 3600_000) return known
        if (Build.VERSION.SDK_INT >= 30) {
            val provider = when {
                Build.VERSION.SDK_INT >= 31 && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> null
            }
            if (provider != null) {
                val fresh = withTimeoutOrNull(12_000) {
                    suspendCancellableCoroutine<Location?> { cont ->
                        runCatching {
                            lm.getCurrentLocation(provider, null, context.mainExecutor) { cont.resume(it) }
                        }.onFailure { cont.resume(null) }
                    }
                }
                if (fresh != null) return fresh
            }
        }
        return known
    }

    @Suppress("DEPRECATION")
    private fun placeName(context: Context, location: Location): String? = runCatching {
        if (!Geocoder.isPresent()) return null
        Geocoder(context).getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()
            ?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
    }.getOrNull()

    fun kind(code: Int): Kind = when (code) {
        0 -> Kind.Clear
        1, 2 -> Kind.PartCloud
        3 -> Kind.Cloud
        45, 48 -> Kind.Fog
        in 51..57 -> Kind.Drizzle
        in 61..67, in 80..82 -> Kind.Rain
        in 71..77, 85, 86 -> Kind.Snow
        in 95..99 -> Kind.Storm
        else -> Kind.Cloud
    }

    fun describe(code: Int): String = when (code) {
        0 -> "clear"
        1 -> "mostly clear"
        2 -> "partly cloudy"
        3 -> "cloudy"
        45, 48 -> "fog"
        in 51..57 -> "drizzle"
        in 61..65 -> "rain"
        66, 67 -> "freezing rain"
        in 71..77 -> "snow"
        in 80..82 -> "showers"
        85, 86 -> "snow showers"
        in 95..99 -> "thunderstorms"
        else -> "cloudy"
    }

    fun degrees(c: Double, fahrenheit: Boolean): String =
        (if (fahrenheit) c * 9 / 5 + 32 else c).let { Math.round(it).toString() } + "°"

    /** True for an app that looks like a weather app, by name. */
    fun isWeather(key: String?, label: String?): Boolean =
        key == BUILT_IN_KEY || label != null && Regex("weather", RegexOption.IGNORE_CASE).containsMatchIn(label)
}
