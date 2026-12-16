package com.example.share_link

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.security.SecureRandom

/** User settings stored natively so the service can read them without Flutter. */
class ShareSettings(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("share_link_settings", Context.MODE_PRIVATE)

    /** "DIRECT-xy-" where xy is generated once, as Android requires for custom group names. */
    val ssidPrefix: String
        get() {
            val code = prefs.getString(KEY_CODE, null)
                ?: randomString(2, ALPHANUMERIC).also { prefs.edit { putString(KEY_CODE, it) } }
            return "DIRECT-$code-"
        }

    val networkName: String
        get() = prefs.getString(KEY_NAME, null) ?: DEFAULT_NAME

    val passphrase: String
        get() = prefs.getString(KEY_PASS, null)
            ?: randomString(10, PASS_CHARS).also { prefs.edit { putString(KEY_PASS, it) } }

    val port: Int
        get() = prefs.getInt(KEY_PORT, DEFAULT_PORT)

    val fullSsid: String
        get() = ssidPrefix + networkName

    /** Wi-Fi Direct band: "auto", "2.4" or "5" (Android 10+; see WifiBand.kt). */
    var band: String
        get() = prefs.getString(KEY_BAND, null) ?: BAND_AUTO
        set(value) = prefs.edit { putString(KEY_BAND, value) }

    /** UI language: "system", "en" or "ar". */
    var language: String
        get() = prefs.getString(KEY_LANGUAGE, null) ?: LANGUAGE_SYSTEM
        set(value) = prefs.edit { putString(KEY_LANGUAGE, value) }

    /** UI theme: "system", "light" or "dark". */
    var themeMode: String
        get() = prefs.getString(KEY_THEME_MODE, null) ?: THEME_SYSTEM
        set(value) = prefs.edit { putString(KEY_THEME_MODE, value) }

    /** Show an alert when the Wi-Fi (this phone's, or Phone A's in Receive mode) has no internet. */
    var noInternetAlert: Boolean
        get() = prefs.getBoolean(KEY_NO_INTERNET_ALERT, true)
        set(value) = prefs.edit { putBoolean(KEY_NO_INTERNET_ALERT, value) }

    /** Phone A: let a device cut off from the devices list see that it's blocked. */
    var tellBlockedDevices: Boolean
        get() = prefs.getBoolean(KEY_TELL_BLOCKED, false)
        set(value) = prefs.edit { putBoolean(KEY_TELL_BLOCKED, value) }

    /** Last thing started, "share" (Phone A) or "connect" (Phone B); the Quick Settings tile follows it. */
    var mode: String
        get() = prefs.getString(KEY_MODE, null) ?: MODE_SHARE
        set(value) = prefs.edit { putString(KEY_MODE, value) }

    // Client mode (Phone B): Phone A's port and network, as entered on Phone B.

    val clientPort: Int
        get() = prefs.getInt(KEY_CLIENT_PORT, DEFAULT_PORT)

    /** Phone A's network name; may be empty on Android 10+ (the user picks it from a list). */
    val clientSsid: String
        get() = prefs.getString(KEY_CLIENT_SSID, null) ?: ""

    val clientPassphrase: String
        get() = prefs.getString(KEY_CLIENT_PASS, null) ?: ""

    /** Join Phone A's network from the app when not already on it. */
    val clientAutoJoin: Boolean
        get() = prefs.getBoolean(KEY_CLIENT_AUTO_JOIN, true)

    fun toMap(): Map<String, Any> = mapOf(
        "ssidPrefix" to ssidPrefix,
        "networkName" to networkName,
        "passphrase" to passphrase,
        "port" to port,
        "band" to band,
        "language" to language,
        "themeMode" to themeMode,
        "noInternetAlert" to noInternetAlert,
        "tellBlockedDevices" to tellBlockedDevices,
        "blockedCount" to blockedDevices.size,
        "mode" to mode,
        "clientPort" to clientPort,
        "clientSsid" to clientSsid,
        "clientPassphrase" to clientPassphrase,
        "clientAutoJoin" to clientAutoJoin,
        "apiLevel" to Build.VERSION.SDK_INT,
        "customNetworkSupported" to (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q),
    )

    /** Validates and stores the settings. Returns an error code, or null on success. */
    fun save(name: String, pass: String, newPort: Int): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return ErrorCodes.INVALID_NAME
        if ((ssidPrefix + trimmed).toByteArray(Charsets.UTF_8).size > MAX_SSID_BYTES) return ErrorCodes.NAME_TOO_LONG
        if (!isValidPassphrase(pass)) return ErrorCodes.INVALID_PASSWORD
        if (newPort !in 1024..65535) return ErrorCodes.INVALID_PORT
        prefs.edit {
            putString(KEY_NAME, trimmed)
            putString(KEY_PASS, pass)
            putInt(KEY_PORT, newPort)
        }
        return null
    }

    /** Devices blocked from the devices list; they stay blocked across sessions (see BlockList.kt). */
    val blockedDevices: List<BlockedDevice>
        get() {
            val json = prefs.getString(KEY_BLOCKED_DEVICES, null) ?: return emptyList()
            return try {
                val array = JSONArray(json)
                (0 until array.length()).map { i ->
                    val item = array.getJSONObject(i)
                    BlockedDevice(
                        ip = item.getString("ip"),
                        mac = item.optString("mac").takeIf { it.isNotEmpty() },
                        name = item.optString("name").takeIf { it.isNotEmpty() },
                        blockedAt = item.optLong("blockedAt"),
                    )
                }
            } catch (e: JSONException) {
                emptyList()
            }
        }

    fun saveBlockedDevices(devices: List<BlockedDevice>) {
        val array = JSONArray()
        for (device in devices) {
            array.put(
                JSONObject()
                    .put("ip", device.ip)
                    .put("mac", device.mac ?: "")
                    .put("name", device.name ?: "")
                    .put("blockedAt", device.blockedAt),
            )
        }
        prefs.edit { putString(KEY_BLOCKED_DEVICES, array.toString()) }
    }

    fun addBlocked(device: BlockedDevice) =
        saveBlockedDevices(withBlocked(blockedDevices, device, MAX_BLOCKED))

    fun removeBlocked(ip: String) = saveBlockedDevices(withoutBlocked(blockedDevices, ip))

    /** Validates and stores Phone B's connection details. Returns an error code, or null on success. */
    fun saveClient(port: Int, ssid: String, passphrase: String, autoJoin: Boolean): String? {
        val name = ssid.trim()
        if (port !in 1024..65535) return ErrorCodes.INVALID_PORT
        if (autoJoin) {
            // Below Android 10 there's no network picker, so the exact name is needed.
            if (name.isEmpty() && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return ErrorCodes.INVALID_NAME
            if (!isValidPassphrase(passphrase)) return ErrorCodes.INVALID_PASSWORD
        }
        prefs.edit {
            putInt(KEY_CLIENT_PORT, port)
            putString(KEY_CLIENT_SSID, name)
            putString(KEY_CLIENT_PASS, passphrase)
            putBoolean(KEY_CLIENT_AUTO_JOIN, autoJoin)
        }
        return null
    }

    /** Remembers Phone A's exact network name, learned after connecting via Android's picker. */
    fun saveClientSsid(ssid: String) = prefs.edit { putString(KEY_CLIENT_SSID, ssid) }

    /** Names the user gave connected devices, by IP address. */
    val deviceNicknames: Map<String, String>
        get() {
            val json = prefs.getString(KEY_DEVICE_NICKNAMES, null) ?: return emptyMap()
            return try {
                val names = JSONObject(json)
                names.keys().asSequence().associateWith { names.getString(it) }
            } catch (e: JSONException) {
                emptyMap()
            }
        }

    /** Saves [nickname] for [address]; a blank nickname removes it. Returns the stored value. */
    fun saveDeviceNickname(address: String, nickname: String): String? {
        val names = LinkedHashMap(deviceNicknames)
        val clean = nickname.trim().take(MAX_NICKNAME_LENGTH).takeIf { it.isNotEmpty() }
        // Re-insert so a renamed device counts as the newest.
        names.remove(address)
        if (clean != null) names[address] = clean
        prefs.edit {
            putString(KEY_DEVICE_NICKNAMES, JSONObject(capNicknames(names, MAX_NICKNAMES)).toString())
        }
        return clean
    }

    /** WPA2 passphrase: 8–63 printable ASCII characters. */
    private fun isValidPassphrase(pass: String) = pass.length in 8..63 && pass.all { it.code in 32..126 }

    private fun randomString(length: Int, alphabet: String): String {
        val random = SecureRandom()
        return String(CharArray(length) { alphabet[random.nextInt(alphabet.length)] })
    }

    companion object {
        const val DEFAULT_NAME = "ShareLink"
        const val DEFAULT_PORT = 8282
        private const val MAX_SSID_BYTES = 32
        private const val KEY_CODE = "ssid_code"
        private const val KEY_NAME = "network_name"
        private const val KEY_PASS = "passphrase"
        private const val KEY_PORT = "port"
        private const val KEY_BAND = "band"
        val BANDS = setOf(BAND_AUTO, BAND_2GHZ, BAND_5GHZ)
        private const val KEY_LANGUAGE = "language"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_MODE = "mode"
        private const val KEY_CLIENT_PORT = "client_port"
        private const val KEY_CLIENT_SSID = "client_ssid"
        private const val KEY_CLIENT_PASS = "client_passphrase"
        private const val KEY_CLIENT_AUTO_JOIN = "client_auto_join"
        private const val KEY_DEVICE_NICKNAMES = "device_nicknames"
        private const val MAX_NICKNAME_LENGTH = 40
        private const val MAX_NICKNAMES = 50
        private const val KEY_BLOCKED_DEVICES = "blocked_devices"
        private const val MAX_BLOCKED = 100
        private const val KEY_NO_INTERNET_ALERT = "no_internet_alert"
        private const val KEY_TELL_BLOCKED = "tell_blocked_devices"
        const val MODE_SHARE = "share"
        const val MODE_CONNECT = "connect"
        private const val LANGUAGE_SYSTEM = "system"
        val LANGUAGES = setOf(LANGUAGE_SYSTEM, "en", "ar")
        private const val THEME_SYSTEM = "system"
        val THEME_MODES = setOf(THEME_SYSTEM, "light", "dark")
        private const val ALPHANUMERIC = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        // No look-alike characters (0/O, 1/l/I) so the password is easy to type on Phone B.
        private const val PASS_CHARS = "abcdefghjkmnpqrstuvwxyz23456789"
    }
}

/** The newest [max] entries of [names] (in insertion order), so the saved nicknames stay small. */
internal fun capNicknames(names: Map<String, String>, max: Int): Map<String, String> =
    if (names.size <= max) names else names.entries.drop(names.size - max).associate { it.key to it.value }
