package com.thekaveman.myshifts.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.webkit.WebSettings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.thekaveman.myshifts.BuildConfig
import com.thekaveman.myshifts.calendar.CalendarExporter
import com.thekaveman.myshifts.calendar.DeviceCalendar
import com.thekaveman.myshifts.calendar.ExportResult
import com.thekaveman.myshifts.calendar.LOCAL_CALENDAR_NAME
import com.thekaveman.myshifts.data.UpdateChecker
import com.thekaveman.myshifts.widget.NextShiftWidget
import com.thekaveman.myshifts.data.KronosClient
import com.thekaveman.myshifts.data.EventTitle
import com.thekaveman.myshifts.data.JobNames
import com.thekaveman.myshifts.data.PaySettings
import com.thekaveman.myshifts.data.PostReminder
import com.thekaveman.myshifts.notify.PostReminderReceiver
import com.thekaveman.myshifts.data.TaxTableStore
import com.thekaveman.myshifts.data.TaxTables
import com.thekaveman.myshifts.data.ReminderSettings
import com.thekaveman.myshifts.data.Schedule
import com.thekaveman.myshifts.data.ScheduleRepository
import com.thekaveman.myshifts.data.SessionExpiredException
import com.thekaveman.myshifts.data.Settings
import com.thekaveman.myshifts.data.ShiftSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class UiState(
    val schedule: Schedule? = null,
    val loading: Boolean = false,
    /** UKG session is gone; the cached schedule (if any) is still shown. */
    val signedOut: Boolean = false,
    val showLogin: Boolean = false,
    val showSettings: Boolean = false,
    /** Non-null while the calendar picker is open. */
    val calendarChoices: List<DeviceCalendar>? = null,
    val reminder: ReminderSettings = ReminderSettings(),
    val eventTitle: EventTitle = EventTitle(),
    /** Friendly names for job codes, and the codes there are to rename. */
    val jobNames: Map<String, String> = emptyMap(),
    val jobCodes: List<String> = emptyList(),
    val showNames: Boolean = false,
    /** Calendars shifts are exported to; empty when not exporting. */
    val calendarIds: Set<Long> = emptySet(),
    val calendarNames: List<String> = emptyList(),
    /** One-off message for a snackbar. */
    val message: String? = null,
    val checkForUpdates: Boolean = true,
    val showPeriodTotal: Boolean = true,
    val postReminder: PostReminder? = null,
    val payEnabled: Boolean = true,
    val pay: PaySettings = PaySettings(),
    val showPaySetup: Boolean = false,
    /** Whether the open pay dialog offers detailed taxes (opened from Settings or the breakdown). */
    val paySetupDetailed: Boolean = false,
    /** Federal tax tables for the pay estimate; null until loaded. */
    val taxTables: TaxTables? = null,
    /** The past-weeks page, while it's open. */
    val pastWeek: PastWeek? = null,
    /** A newer release on GitHub (e.g. "0.2") the user hasn't dismissed this session, or null. */
    val updateVersion: String? = null,
)

private const val SIGN_IN_FOR_WEEK = "Sign in to load this week"

/**
 * One past week on the past-weeks page. [schedule] is the saved copy until a download replaces it;
 * [problem] says why a download didn't happen (signed out, offline) while the saved copy, if any, shows.
 */
data class PastWeek(
    val weekStart: LocalDate,
    val schedule: Schedule? = null,
    val loading: Boolean = false,
    val problem: String? = null,
)

class ScheduleViewModel(app: Application) : AndroidViewModel(app) {
    private val settings = Settings(app)
    private val client = KronosClient { WebSettings.getDefaultUserAgent(app) }
    private val repo = ScheduleRepository(app, client)
    private val exporter = CalendarExporter(app, settings)
    private val taxStore = TaxTableStore(app)

    private val _state = MutableStateFlow(
        UiState(
            reminder = settings.reminder,
            eventTitle = settings.eventTitle,
            jobNames = settings.jobNames,
            calendarIds = settings.calendarIds,
            checkForUpdates = settings.checkForUpdates,
            showPeriodTotal = settings.showPeriodTotal,
            postReminder = settings.postReminder,
            payEnabled = settings.payEnabled,
            pay = settings.pay,
        )
    )
    val state: StateFlow<UiState> = _state

    /** The schedule as downloaded (job codes); the state holds it with friendly job names applied. */
    private var rawSchedule: Schedule? = null

    private fun showSchedule(raw: Schedule?) {
        rawSchedule = raw
        val names = settings.jobNames
        _state.update {
            it.copy(
                schedule = raw?.let { s -> JobNames.apply(s, names) },
                jobNames = names,
                jobCodes = JobNames.codes(raw, names),
            )
        }
    }

    /** False until the startup check below has run, so onResume doesn't race it. */
    private var started = false

    init {
        // Re-arm the weekly reminder in case the alarm was lost (force stop, restored backup).
        PostReminderReceiver.schedule(app)
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) { repo.cached() }
            showSchedule(cached)
            val tables = withContext(Dispatchers.IO) { runCatching { taxStore.load() }.getOrNull() }
            _state.update { it.copy(taxTables = tables) }
            loadCalendarNames()
            // CookieManager starts the WebView engine; keep that off the main thread.
            val signedIn = BuildConfig.DEMO || withContext(Dispatchers.IO) { KronosClient.hasSessionCookies() }
            if (signedIn) refresh()
            else _state.update { it.copy(signedOut = true, showLogin = cached == null) }
            started = true
            checkForUpdate()
            refreshTaxTables()
        }
    }

    /**
     * Fetches this year's and next year's tax tables from the repo (next year's appears each fall), so
     * new rates arrive without an app update. Weekly, or daily while this year's official table is
     * missing. Off along with the update check.
     */
    private suspend fun refreshTaxTables() {
        // Only detailed taxes use the tables; nothing to fetch otherwise.
        if (!settings.checkForUpdates || !settings.payEnabled || !settings.pay.detailed) return
        val year = LocalDate.now().year
        val known = _state.value.taxTables
        val every = if (known != null && known.has(year)) 7 * 24 * 60 * 60_000L else 24 * 60 * 60_000L
        val now = System.currentTimeMillis()
        if (now - settings.lastTaxCheck < every) return
        val changed = withContext(Dispatchers.IO) { runCatching { taxStore.fetch(listOf(year, year + 1)) }.getOrNull() }
            ?: return
        settings.lastTaxCheck = now
        if (changed) {
            val tables = withContext(Dispatchers.IO) { runCatching { taxStore.load() }.getOrNull() }
            if (tables != null) _state.update { it.copy(taxTables = tables) }
        }
    }

    /** Asks GitHub for a newer release, at most every 12 hours; remembers the answer between launches. */
    private suspend fun checkForUpdate() {
        if (!settings.checkForUpdates) return
        val now = System.currentTimeMillis()
        if (now - settings.lastUpdateCheck > 12 * 60 * 60_000L) {
            val latest = withContext(Dispatchers.IO) { UpdateChecker.latestVersion() }
            if (latest != null) {
                settings.latestVersion = latest
                settings.lastUpdateCheck = now
            }
        }
        val latest = settings.latestVersion ?: return
        if (UpdateChecker.isNewer(latest, BuildConfig.VERSION_NAME)) {
            _state.update { it.copy(updateVersion = latest) }
        }
    }

    /** "Later": hide the update prompt until the next launch. */
    fun dismissUpdate() = _state.update { it.copy(updateVersion = null) }

    /** Turns the weekly "new schedule posted?" notification on, off, or to another day or time. */
    fun setPostReminder(reminder: PostReminder?) {
        settings.postReminder = reminder
        PostReminderReceiver.schedule(getApplication())
        _state.update { it.copy(postReminder = reminder) }
    }

    fun onNotificationPermissionDenied() = _state.update {
        it.copy(message = "Allow notifications for Pallet Shifts to get the schedule reminder")
    }

    fun setPayEnabled(enabled: Boolean) {
        settings.payEnabled = enabled
        _state.update { it.copy(payEnabled = enabled) }
    }

    fun openPaySetup(detailed: Boolean) = _state.update { it.copy(showPaySetup = true, paySetupDetailed = detailed) }
    fun closePaySetup() = _state.update { it.copy(showPaySetup = false) }

    fun savePay(pay: PaySettings) {
        settings.pay = pay
        _state.update { it.copy(pay = pay, showPaySetup = false) }
        if (pay.detailed) viewModelScope.launch { refreshTaxTables() }
    }

    fun setShowPeriodTotal(show: Boolean) {
        settings.showPeriodTotal = show
        _state.update { it.copy(showPeriodTotal = show) }
    }

    fun setCheckForUpdates(enabled: Boolean) {
        settings.checkForUpdates = enabled
        if (!enabled) settings.latestVersion = null
        _state.update { it.copy(checkForUpdates = enabled, updateVersion = if (enabled) it.updateVersion else null) }
        if (enabled) {
            settings.lastUpdateCheck = 0
            viewModelScope.launch { checkForUpdate() }
        }
    }

    fun refresh() {
        if (_state.value.loading) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            try {
                val schedule = withContext(Dispatchers.IO) {
                    repo.refresh().also { NextShiftWidget.updateAll(getApplication()) }
                }
                showSchedule(schedule)
                _state.update { it.copy(signedOut = false, loading = false) }
                // Once a calendar is chosen, keep it in step with every refresh.
                if (settings.calendarIds.isNotEmpty() && hasCalendarPermission()) syncCalendars(quiet = true)
            } catch (e: SessionExpiredException) {
                _state.update { it.copy(loading = false, signedOut = true) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, message = "Couldn't refresh: ${e.message ?: e.javaClass.simpleName}") }
            }
        }
    }

    /** On returning to the app: refresh unless signed out, mid-login, or fetched in the last 2 minutes. */
    fun refreshIfStale() {
        val s = _state.value
        if (!started || s.signedOut || s.showLogin) return
        val age = System.currentTimeMillis() - (s.schedule?.fetchedAt ?: 0L)
        if (age > 2 * 60_000) refresh()
    }

    fun openLogin() {
        if (BuildConfig.DEMO) {
            // Demo build: no real sign-in page; pretend it succeeded.
            _state.update { it.copy(message = "Demo: signed in without a login page") }
            onLoggedIn()
            return
        }
        _state.update { it.copy(showLogin = true) }
    }
    fun closeLogin() = _state.update { it.copy(showLogin = false) }

    /** The login WebView reached the schedule page with a session. */
    fun onLoggedIn() {
        _state.update { it.copy(showLogin = false, signedOut = false) }
        refresh()
    }

    /** Signs out of UKG but keeps the sign-in page's device trust, so the next sign-in can skip MFA. */
    fun signOut() {
        viewModelScope.launch {
            val clean = BuildConfig.DEMO || withContext(Dispatchers.IO) { KronosClient.clearSession() }
            _state.update {
                it.copy(
                    signedOut = true,
                    showSettings = false,
                    message = if (clean) "Signed out of UKG" else "Signed out, but some UKG cookies couldn't be removed",
                )
            }
        }
    }

    private var pastWeekLoad: Job? = null

    /** Opens the past-weeks page on last week. */
    fun openPastWeeks() = showPastWeek(ShiftSummary.weekStart(LocalDate.now()).minusWeeks(1))

    fun closePastWeeks() {
        pastWeekLoad?.cancel()
        _state.update { it.copy(pastWeek = null) }
    }

    /** Shows [weekStart]: the saved copy at once, then a fresh download when signed in. */
    fun showPastWeek(weekStart: LocalDate) {
        pastWeekLoad?.cancel()
        _state.update { it.copy(pastWeek = PastWeek(weekStart, loading = true)) }
        pastWeekLoad = viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { repo.savedWeek(weekStart) }
            _state.update { it.copy(pastWeek = PastWeek(weekStart, saved?.let(::named), loading = true)) }
            val signedIn = BuildConfig.DEMO || !_state.value.signedOut
            if (!signedIn) {
                _state.update { it.copy(pastWeek = PastWeek(weekStart, saved?.let(::named), problem = SIGN_IN_FOR_WEEK)) }
                return@launch
            }
            val result = runCatching { withContext(Dispatchers.IO) { repo.fetchWeek(weekStart) } }
            val problem = result.exceptionOrNull()?.let { e ->
                when (e) {
                    is kotlinx.coroutines.CancellationException -> throw e
                    is SessionExpiredException -> { _state.update { s -> s.copy(signedOut = true) }; SIGN_IN_FOR_WEEK }
                    else -> "Couldn't load this week: " + (e.message?.trimEnd('.', ' ')?.ifEmpty { null } ?: e.javaClass.simpleName)
                }
            }
            val shown = result.getOrNull() ?: saved
            _state.update { it.copy(pastWeek = PastWeek(weekStart, shown?.let(::named), problem = problem)) }
        }
    }

    /** A week with the user's friendly job names, like the main list. */
    private fun named(week: Schedule) = JobNames.apply(week, settings.jobNames)

    fun openSettings() = _state.update { it.copy(showSettings = true) }
    fun closeSettings() = _state.update { it.copy(showSettings = false) }

    private var reminderSync: Job? = null

    fun setReminder(r: ReminderSettings) {
        settings.reminder = r
        _state.update { it.copy(reminder = r) }
        // Existing exported events get the new reminder too: once the user stops tapping + or -,
        // not a full pass over every calendar per tap.
        reminderSync?.cancel()
        reminderSync = viewModelScope.launch {
            delay(800)
            if (settings.calendarIds.isNotEmpty() && hasCalendarPermission()) syncCalendars(quiet = false)
        }
    }

    fun openNames() = _state.update { it.copy(showNames = true) }
    fun closeNames() = _state.update { it.copy(showNames = false) }

    /**
     * Saves the event title and job names. Everything showing jobs is redrawn, and calendar events
     * are rewritten right away (sync compares titles, so only changed ones are touched).
     */
    fun saveNames(title: EventTitle, names: Map<String, String>) {
        val cleaned = JobNames.clean(names)
        val changed = title != settings.eventTitle || cleaned != settings.jobNames
        _state.update { it.copy(showNames = false) }
        if (!changed) return
        settings.eventTitle = title
        settings.jobNames = cleaned
        _state.update { it.copy(eventTitle = title) }
        showSchedule(rawSchedule)
        viewModelScope.launch(Dispatchers.IO) { NextShiftWidget.updateAll(getApplication()) }
        if (settings.calendarIds.isNotEmpty() && hasCalendarPermission()) syncCalendars(quiet = false)
    }

    /** "Export to calendar" button, after permission has been granted. */
    fun exportToCalendar() {
        if (settings.calendarIds.isNotEmpty()) syncCalendars(quiet = false) else chooseCalendar()
    }

    fun chooseCalendar() {
        viewModelScope.launch {
            val calendars = withContext(Dispatchers.IO) { exporter.writableCalendars() }
            if (calendars.isEmpty()) {
                // No calendar account on the phone: make a calendar that lives only on this phone.
                val local = withContext(Dispatchers.IO) { runCatching { exporter.createLocalCalendar() }.getOrNull() }
                if (local == null) {
                    _state.update { it.copy(message = "No calendar on this phone accepts new events") }
                } else {
                    // Any calendars already chosen are hidden (none were listed): keep them.
                    onCalendarsChosen(listOf(local), note = "Created a \"$LOCAL_CALENDAR_NAME\" calendar on this phone", keep = settings.calendarIds)
                }
            } else {
                _state.update { it.copy(calendarChoices = calendars) }
            }
        }
    }

    fun dismissCalendarPicker() = _state.update { it.copy(calendarChoices = null) }

    /**
     * From the picker. It lists only visible calendars, so a chosen calendar the user has since hidden
     * wasn't offered: keep exporting to it instead of treating it as unchecked.
     */
    fun onCalendarsChosen(chosen: List<DeviceCalendar>) {
        val offered = _state.value.calendarChoices.orEmpty().map { it.id }.toSet()
        val hidden = settings.calendarIds - offered
        onCalendarsChosen(chosen, note = null, keep = hidden)
    }

    /**
     * Exports to exactly [chosen]: calendars that were unchecked lose the events this app added
     * (and our own on-device calendar is deleted), and new ones are filled in.
     */
    private fun onCalendarsChosen(chosen: List<DeviceCalendar>, note: String?, keep: Set<Long> = emptySet()) {
        val ids = chosen.map { it.id }.toSet() + keep
        val dropped = settings.calendarIds - ids
        _state.update { it.copy(calendarChoices = null) }
        viewModelScope.launch {
            val removed = withContext(Dispatchers.IO) {
                dropped.sumOf { id -> exporter.removeFrom(id).also { exporter.deleteLocalCalendarIfOurs(id) } }
            }
            settings.calendarIds = ids
            _state.update { it.copy(calendarIds = ids, calendarNames = chosen.map { c -> c.name }) }
            if (keep.isNotEmpty()) loadCalendarNames()
            if (ids.isEmpty()) {
                _state.update { it.copy(message = "Stopped exporting; removed $removed shift events") }
            } else {
                syncCalendars(quiet = false, note = note, alreadyRemoved = removed)
            }
        }
    }

    fun stopCalendarExport() {
        val ids = settings.calendarIds
        viewModelScope.launch {
            val (n, deletedOwn) = withContext(Dispatchers.IO) {
                if (!hasCalendarPermission()) 0 to false
                else exporter.removeAll() to ids.map { exporter.deleteLocalCalendarIfOurs(it) }.any { it }
            }
            settings.calendarIds = emptySet()
            val msg = if (deletedOwn) "Removed $n shift events and the \"$LOCAL_CALENDAR_NAME\" calendar"
            else "Removed $n shift events from your calendars"
            _state.update { it.copy(calendarIds = emptySet(), calendarNames = emptyList(), message = msg) }
        }
    }

    fun onCalendarPermissionDenied() =
        _state.update { it.copy(message = "Calendar permission is needed to export shifts") }

    fun messageShown() = _state.update { it.copy(message = null) }

    /**
     * Brings every chosen calendar in step with the schedule. A calendar that's gone from the phone
     * (account removed) is dropped from the list rather than failing every sync.
     */
    private fun syncCalendars(quiet: Boolean, note: String? = null, alreadyRemoved: Int = 0) {
        val schedule = _state.value.schedule ?: run {
            _state.update { it.copy(message = "Nothing to export yet; refresh first") }
            return
        }
        viewModelScope.launch {
            try {
                val (result, missing) = withContext(Dispatchers.IO) {
                    val wanted = settings.calendarIds
                    val present = exporter.existingCalendarIds(wanted)
                    val missing = wanted - present
                    if (missing.isNotEmpty()) {
                        missing.forEach { settings.setExportedEvents(it, emptyMap()) }
                        settings.calendarIds = wanted - missing
                    }
                    (wanted - missing).fold(ExportResult(0, 0, alreadyRemoved)) { sum, id -> sum + exporter.sync(id, schedule) } to missing
                }
                if (missing.isNotEmpty()) {
                    _state.update { it.copy(calendarIds = settings.calendarIds) }
                    loadCalendarNames()
                }
                if (!quiet || result.added + result.updated + result.removed > 0 || missing.isNotEmpty()) {
                    var text = if (note != null) "$note: $result" else result.toString()
                    if (missing.isNotEmpty()) text += ". A calendar was removed from the phone and is no longer synced"
                    _state.update { it.copy(message = text) }
                }
            } catch (e: Exception) {
                _state.update { it.copy(message = "Calendar export failed: ${e.message ?: e.javaClass.simpleName}") }
            }
        }
    }

    private suspend fun loadCalendarNames() {
        val ids = settings.calendarIds
        if (ids.isEmpty() || !hasCalendarPermission()) return
        val names = withContext(Dispatchers.IO) {
            runCatching { exporter.writableCalendars().filter { it.id in ids }.map { it.name } }.getOrNull()
        } ?: return
        _state.update { it.copy(calendarNames = names) }
    }

    private fun hasCalendarPermission(): Boolean {
        val ctx = getApplication<Application>()
        return listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR).all {
            ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
        }
    }
}
