package com.thekaveman.myshifts.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Asks GitHub for the newest published release of this app. The request carries no cookies,
 * account or device details: only the generic User-Agent GitHub's API requires.
 */
object UpdateChecker {
    const val REPO = "The-Kaveman12/pallet-shifts"

    /** Where the user downloads it. Built here, not taken from the response, so it always points to this repo. */
    const val RELEASES_PAGE = "https://github.com/$REPO/releases/latest"

    private const val API = "https://api.github.com/repos/$REPO/releases/latest"

    /** Tag of the latest release without the leading "v" (e.g. "0.2"), or null if it can't be read. Blocking. */
    fun latestVersion(): String? {
        val conn = (URL(API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "PalletShifts-UpdateCheck")
        }
        return try {
            if (conn.responseCode != 200) return null
            val tag = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optString("tag_name")
            tag.removePrefix("v").takeIf { parse(it) != null }
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    /** True if [latest] is a higher version than [current]. Suffixes like "-demo" are ignored. */
    fun isNewer(latest: String, current: String): Boolean {
        val a = parse(latest) ?: return false
        val b = parse(current) ?: return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /**
     * "0.1.1" -> [0, 1, 1]. A letter on the last part is a patch after it: "0.1.1a" -> [0, 1, 1, 1],
     * so 0.1.1 < 0.1.1a < 0.1.1b < 0.1.2.
     */
    private fun parse(v: String): List<Int>? {
        val parts = v.lowercase().removePrefix("v").substringBefore('-').split('.')
        val out = mutableListOf<Int>()
        parts.forEachIndexed { i, part ->
            val m = PART.matchEntire(part) ?: return null
            out += m.groupValues[1].toIntOrNull() ?: return null
            val letter = m.groupValues[2]
            if (letter.isNotEmpty()) {
                if (i != parts.lastIndex) return null
                out += letter[0] - 'a' + 1
            }
        }
        return out
    }

    private val PART = Regex("""(\d+)([a-z]?)""")
}
