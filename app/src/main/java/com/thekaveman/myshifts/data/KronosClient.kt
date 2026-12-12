package com.thekaveman.myshifts.data

import android.webkit.CookieManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/** The UKG session is gone (expired, or never signed in); the user has to sign in again in the WebView. */
class SessionExpiredException : IOException("Signed out of UKG")

/**
 * Talks to Costco's UKG Dimensions tenant with the session the user created by signing in through
 * the in-app WebView. It never sees the password or MFA: it only reuses the cookies the WebView keeps,
 * the same way the UKG web page does.
 */
class KronosClient(userAgentProvider: () -> String) {
    // Looking up the user agent loads the WebView engine (slow), so only do it on the first request,
    // which runs on a background thread.
    private val userAgent by lazy(userAgentProvider)

    /** The user's calendar configuration in UKG, looked up once per client (see [calendarConfigId]). */
    @Volatile private var configId: Long? = null

    companion object {
        const val BASE = "https://costcowhlsus-sso.prd.mykronos.com"
        const val SCHEDULE_PAGE = "$BASE/wfd/ess/myschedule#/"

        /** The web page asks for two weeks per request; stay within that. */
        private const val MAX_DAYS_PER_REQUEST = 14L

        /** True once the WebView holds a UKG session (UKG sets XSRF-TOKEN only after sign-in). */
        fun hasSessionCookies(): Boolean = xsrfToken() != null

        /**
         * Signs out of UKG only. Expires every cookie UKG's domain receives, but keeps the
         * login cookies (on the sign-in domain), so the sign-in page still recognizes this device and skips MFA.
         * Returns true if no cookie at all is left for UKG. Call off the main thread.
         */
        fun clearSession(): Boolean {
            val cm = CookieManager.getInstance()
            val names = cm.getCookie(BASE).orEmpty().split(';')
                .map { it.substringBefore('=').trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            // A cookie is only replaced by one with the same name, domain and path. We can't read those
            // attributes back, so cover the host-only cookie plus each parent domain UKG could have used.
            val host = URL(BASE).host // costcowhlsus-sso.prd.mykronos.com
            val labels = host.split('.')
            val domains = listOf<String?>(null) +
                (0..labels.size - 2).map { "." + labels.drop(it).joinToString(".") }
            for (name in names) for (domain in domains) for (path in listOf("/", "/wfd")) {
                val expired = buildString {
                    append("$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=$path; Secure")
                    if (domain != null) append("; Domain=$domain")
                }
                cm.setCookie(BASE, expired)
            }
            cm.flush()
            return cm.getCookie(BASE).isNullOrBlank()
        }

        private fun xsrfToken(): String? =
            CookieManager.getInstance().getCookie(BASE)
                ?.split(';')
                ?.map { it.trim() }
                ?.firstOrNull { it.startsWith("XSRF-TOKEN=") }
                ?.substringAfter('=')
                ?.takeIf { it.isNotEmpty() }
    }

    /** Downloads shifts and holidays from [start] to [end] inclusive. Call off the main thread. */
    fun fetchSchedule(start: LocalDate, end: LocalDate): Schedule {
        val shifts = LinkedHashMap<Long, Shift>()
        val holidays = LinkedHashSet<Holiday>()
        var chunkStart = start
        while (!chunkStart.isAfter(end)) {
            val chunkEnd = minOf(chunkStart.plusDays(MAX_DAYS_PER_REQUEST - 1), end)
            val json = requestJson("/myschedule/events", eventsRequest(calendarConfigId(), chunkStart, chunkEnd))
            ScheduleParser.parseShifts(json).forEach { shifts[it.id] = it }
            holidays += ScheduleParser.parseHolidays(json)
            chunkStart = chunkEnd.plusDays(1)
        }
        return Schedule(
            shifts = shifts.values.sortedBy { it.start },
            holidays = holidays.sortedBy { it.date },
            fetchedAt = System.currentTimeMillis(),
            rangeStart = start,
            rangeEnd = end,
        )
    }

    /**
     * The calendar configuration the web page uses. It differs between employee groups, so ask UKG
     * instead of hard-coding one: with configurationId=null it returns the user's default.
     */
    private fun calendarConfigId(): Long {
        configId?.let { return it }
        val json = requestJson(
            "/myschedule/calendar/resources/get?configurationId=null&includeAvailabilityTypes=false" +
                "&includeConfiguration=true&includeCalendarUrls=false",
            body = null,
        )
        val id = json.optJSONObject("configuration")?.optLong("id", 0L) ?: 0L
        if (id == 0L) throw IOException("UKG didn't return a calendar configuration")
        configId = id
        return id
    }

    private fun eventsRequest(configId: Long, start: LocalDate, end: LocalDate) = JSONObject().put(
        "data", JSONObject()
            .put("calendarConfigId", configId)
            .put(
                "includedEntities", JSONArray(
                    listOf(
                        "entity.paycodeedit", "entity.transfershift", "entity.regularshift",
                        "entity.holiday", "entity.timeoffrequest",
                    )
                )
            )
            .put("includedCoverRequestsStatuses", JSONArray())
            .put("includedSwapRequestsStatuses", JSONArray())
            .put("includedTimeOffRequestsStatuses", JSONArray())
            .put("includedOpenShiftRequestsStatuses", JSONArray())
            .put("includedSelfScheduleRequestsStatuses", JSONArray())
            .put("includedAvailabilityRequestsStatuses", JSONArray())
            .put("includedAvailabilityPatternRequestsStatuses", JSONArray())
            .put("dateSpan", JSONObject().put("start", start.toString()).put("end", end.toString()))
            .put("showJobColoring", true)
            .put("showOrgPathToDisplay", true)
            .put("includeEmployeePreferences", true)
            .put("includeNodeAddress", true)
            .put("removeDuplicatedEntities", true)
            .put("hideInvisibleTORPayCodes", true)
    )

    /** POSTs [body] as JSON, or GETs when [body] is null, and returns the JSON response. */
    private fun requestJson(path: String, body: JSONObject?): JSONObject {
        val cookies = CookieManager.getInstance()
        val cookieHeader = cookies.getCookie(BASE) ?: throw SessionExpiredException()
        // UKG rotates this token on responses, so read it fresh for every request.
        val xsrf = xsrfToken() ?: throw SessionExpiredException()

        val conn = (URL(BASE + path).openConnection() as HttpURLConnection).apply {
            requestMethod = if (body != null) "POST" else "GET"
            // A redirect means UKG is sending us to the sign-in page: treat it as signed out.
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 30_000
            doOutput = body != null
            setRequestProperty("Cookie", cookieHeader)
            setRequestProperty("X-XSRF-TOKEN", xsrf)
            if (body != null) setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json, text/plain, */*")
            setRequestProperty("page", "ess")
            setRequestProperty("device-type", "desktop")
            setRequestProperty("User-Agent", userAgent)
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode

            // Keep the WebView's cookie jar current (new XSRF token, extended session cookies).
            conn.headerFields.entries
                .filter { it.key.equals("Set-Cookie", ignoreCase = true) }
                .flatMap { it.value }
                .forEach { cookies.setCookie(BASE, it) }
            cookies.flush()

            if (code == 401 || code == 403 || code in 300..399) throw SessionExpiredException()
            if (code !in 200..299) throw IOException("UKG returned HTTP $code")

            val text = conn.inputStream.bufferedReader().use { it.readText() }
            if (!text.trimStart().startsWith("{")) throw SessionExpiredException() // HTML sign-in page
            return JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }
}
