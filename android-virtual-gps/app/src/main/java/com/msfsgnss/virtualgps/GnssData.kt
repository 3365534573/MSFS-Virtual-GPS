package com.msfsgnss.virtualgps

import org.json.JSONObject

/**
 * Parsed GNSS sample pushed by the Python MSFS sender.
 * JSON shape:
 * {"timestamp":..., "gps":{"latitude":...,"longitude":...,"altitude_m":...,
 *   "ground_speed_kmph":...,"true_track_deg":...,"mag_track_deg":...,
 *   "vertical_speed_fps":...,"utc_time_s":...,"magvar_deg":...}}
 */
data class GnssData(
    val latitude: Double,
    val longitude: Double,
    val altitudeM: Double,
    val groundSpeedKmph: Double,
    val trueTrackDeg: Double,
    val magTrackDeg: Double,
    val verticalSpeedFps: Double?,
    val utcTimeS: Double?,
    val magvarDeg: Double?
) {
    companion object {
        fun fromJson(raw: String): GnssData? = try {
            val g = JSONObject(raw).getJSONObject("gps")
            fun d(key: String): Double = g.optDouble(key, Double.NaN)
            fun dn(key: String): Double? = d(key).let { if (it.isNaN()) null else it }
            GnssData(
                latitude = d("latitude"),
                longitude = d("longitude"),
                altitudeM = d("altitude_m"),
                groundSpeedKmph = d("ground_speed_kmph"),
                trueTrackDeg = d("true_track_deg"),
                magTrackDeg = d("mag_track_deg"),
                verticalSpeedFps = dn("vertical_speed_fps"),
                utcTimeS = dn("utc_time_s"),
                magvarDeg = dn("magvar_deg")
            )
        } catch (e: Exception) {
            null
        }
    }
}
