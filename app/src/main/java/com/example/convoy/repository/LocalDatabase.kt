package com.example.convoy.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.convoy.model.Convoy
import com.example.convoy.model.ConvoyMember
import com.example.convoy.model.ConvoyRole
import com.example.convoy.model.Destination
import com.example.convoy.model.DestinationStop
import com.example.convoy.model.MemberLocation
import org.json.JSONArray
import org.json.JSONObject

/**
 * On-device persistence for local mode (no Firebase configured).
 *
 * Stores convoys, the invite-code -> convoyId index and the last active convoy per user so
 * that "create convoy -> close app -> reopen" restores the same account + convoy.
 */
object LocalDatabase {
    private const val PREFS = "convoy_local_db"
    private const val KEY_CONVOY_PREFIX = "convoy_"
    private const val KEY_CODE_PREFIX = "code_"
    private const val KEY_ACTIVE_ID = "active_convoy_id"
    private const val KEY_ACTIVE_UID = "active_convoy_uid"

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        }
    }

    fun saveConvoy(convoy: Convoy) {
        val p = prefs ?: return
        p.edit()
            .putString(KEY_CONVOY_PREFIX + convoy.convoyId, convoyToJson(convoy))
            .putString(KEY_CODE_PREFIX + convoy.invitationCode, convoy.convoyId)
            .apply()
    }

    fun loadConvoy(convoyId: String): Convoy? {
        val json = prefs?.getString(KEY_CONVOY_PREFIX + convoyId, null) ?: return null
        return convoyFromJson(json)
    }

    fun deleteConvoy(convoy: Convoy) {
        val p = prefs ?: return
        val editor = p.edit()
            .remove(KEY_CONVOY_PREFIX + convoy.convoyId)
            .remove(KEY_CODE_PREFIX + convoy.invitationCode)
        if (p.getString(KEY_ACTIVE_ID, null) == convoy.convoyId) {
            editor.remove(KEY_ACTIVE_ID).remove(KEY_ACTIVE_UID)
        }
        editor.apply()
    }

    fun isCodeTaken(code: String): Boolean = prefs?.contains(KEY_CODE_PREFIX + code) == true

    fun findConvoyIdByCode(code: String): String? = prefs?.getString(KEY_CODE_PREFIX + code, null)

    fun setActiveConvoy(convoyId: String, userId: String) {
        prefs?.edit()
            ?.putString(KEY_ACTIVE_ID, convoyId)
            ?.putString(KEY_ACTIVE_UID, userId)
            ?.apply()
    }

    fun getActiveConvoyId(userId: String): String? {
        val p = prefs ?: return null
        if (p.getString(KEY_ACTIVE_UID, null) != userId) return null
        return p.getString(KEY_ACTIVE_ID, null)
    }

    fun clearActiveConvoy() {
        prefs?.edit()?.remove(KEY_ACTIVE_ID)?.remove(KEY_ACTIVE_UID)?.apply()
    }

    /** Wipes every locally stored convoy, code and pointer (used on account deletion). */
    fun clearAll() {
        prefs?.edit()?.clear()?.apply()
    }
}

// ---------------------------------------------------------------------------
// JSON serialisation (org.json is available on Android and in unit tests via the
// org.json:json test dependency).
// ---------------------------------------------------------------------------

internal fun convoyToJson(convoy: Convoy): String {
    val root = JSONObject()
    root.put("convoyId", convoy.convoyId)
    root.put("name", convoy.name)
    root.put("leaderId", convoy.leaderId)
    root.put("invitationCode", convoy.invitationCode)
    root.put("createdAt", convoy.createdAt)
    convoy.destination?.let { d ->
        root.put("destination", JSONObject().apply {
            put("latitude", d.latitude)
            put("longitude", d.longitude)
            put("name", d.name)
            put("address", d.address)
            put("updatedBy", d.updatedBy)
            put("stops", JSONArray().apply {
                d.stops.forEach { stop ->
                    put(JSONObject().apply {
                        put("stopId", stop.stopId)
                        put("name", stop.name)
                        put("address", stop.address)
                        put("latitude", stop.latitude)
                        put("longitude", stop.longitude)
                    })
                }
            })
        })
    }
    val members = JSONObject()
    convoy.members.forEach { (uid, m) ->
        members.put(uid, JSONObject().apply {
            put("userId", m.userId)
            put("username", m.username)
            put("role", m.role.name)
            put("vehicleInfo", m.vehicleInfo)
            put("joinedAt", m.joinedAt)
            put("isOnline", m.isOnline)
            m.location?.let { loc ->
                put("location", JSONObject().apply {
                    put("latitude", loc.latitude)
                    put("longitude", loc.longitude)
                    put("heading", loc.heading.toDouble())
                    put("speed", loc.speed.toDouble())
                    put("accuracy", loc.accuracy.toDouble())
                    put("updatedAt", loc.updatedAt)
                })
            }
        })
    }
    root.put("members", members)
    return root.toString()
}

internal fun convoyFromJson(json: String): Convoy? {
    return try {
        val root = JSONObject(json)
        val members = mutableMapOf<String, ConvoyMember>()
        root.optJSONObject("members")?.let { membersObj ->
            for (key in membersObj.keys()) {
                val m = membersObj.optJSONObject(key) ?: continue
                val location = m.optJSONObject("location")?.let { l ->
                    MemberLocation(
                        latitude = l.optDouble("latitude", 0.0),
                        longitude = l.optDouble("longitude", 0.0),
                        heading = l.optDouble("heading", 0.0).toFloat(),
                        speed = l.optDouble("speed", 0.0).toFloat(),
                        accuracy = l.optDouble("accuracy", 0.0).toFloat(),
                        updatedAt = l.optLong("updatedAt", 0L)
                    )
                }
                members[key] = ConvoyMember(
                    userId = m.optString("userId", key),
                    username = m.optString("username", ""),
                    role = runCatching { ConvoyRole.valueOf(m.optString("role", ConvoyRole.MEMBER.name)) }
                        .getOrDefault(ConvoyRole.MEMBER),
                    vehicleInfo = m.optString("vehicleInfo", ""),
                    joinedAt = m.optLong("joinedAt", 0L),
                    isOnline = m.optBoolean("isOnline", true),
                    location = location
                )
            }
        }
        val destination = root.optJSONObject("destination")?.let { d ->
            val stops = buildList {
                val jsonStops = d.optJSONArray("stops") ?: JSONArray()
                for (index in 0 until jsonStops.length()) {
                    val stop = jsonStops.optJSONObject(index) ?: continue
                    add(
                        DestinationStop(
                            stopId = stop.optString("stopId", ""),
                            name = stop.optString("name", ""),
                            address = stop.optString("address", ""),
                            latitude = stop.optDouble("latitude", 0.0),
                            longitude = stop.optDouble("longitude", 0.0)
                        )
                    )
                }
            }
            Destination(
                latitude = d.optDouble("latitude", 0.0),
                longitude = d.optDouble("longitude", 0.0),
                name = d.optString("name", ""),
                address = d.optString("address", ""),
                updatedBy = d.optString("updatedBy", ""),
                stops = stops
            )
        }
        Convoy(
            convoyId = root.optString("convoyId", ""),
            name = root.optString("name", ""),
            leaderId = root.optString("leaderId", ""),
            invitationCode = root.optString("invitationCode", ""),
            createdAt = root.optLong("createdAt", System.currentTimeMillis()),
            destination = destination,
            members = members
        )
    } catch (_: Exception) {
        null
    }
}
