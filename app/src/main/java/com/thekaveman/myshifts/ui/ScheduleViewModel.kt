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
import com.thekaveman.myshifts.calendar.LOCAL_CALENDAR_NAME
import com.thekaveman.myshifts.data.UpdateChecker
import com.thekaveman.myshifts.widget.NextShiftWidget
import com.thekaveman.myshifts.data.KronosClient
import com.thekaveman.myshifts.data.ReminderSettings
import com.thekaveman.myshifts.data.Schedule
import com.thekaveman.myshifts.data.ScheduleRepository
import com.thekaveman.myshifts.data.SessionExpiredException
import com.thekaveman.myshifts.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val calendarId: Long? = null,
    val calendarName: String? = null,
    /** One-off message for a snackbar. */
    val message: String? = null,
    val checkForUpdates: Boolean = true,
    /** A newer release on GitHub (e.g. "0.2") the user hasn't dismissed this session, or null. */
    val updateVersion: String? = null,
)

class ScheduleViewModel(app: Application) : AndroidViewModel(app) {
    private val settings = Settings(app)
    private val client = KronosClient { WebSettings.getDefaultUserAgent(app) }
    private val repo = ScheduleRepository(app, client)
    private val exporter = CalendarExporter(app, settings)

    private val _state = MutableStateFlow(
        UiState(
            reminder = settings.reminder,
            calendarId = settings.calendarId,
            checkForUpdates = settings.checkForUpdates,
        )
    )
    val state: StateFlow<UiState> = _state

    /** False until the startup check below has run, so onResume doesn't race it. */
    private var started = false

    init {
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) { repo.cached() }
            _state.update { it.copy(schedule = cached) }
            loadCalendarName()
            // CookieManager starts the WebView engine; keep that off the main thread.
            val signedIn = BuildConfig.DEMO || withContext(Dispatchers.IO) { KronosClient.hasSessionCookies() }
            if (signedIn) refresh()
            else _state.update { it.copy(signedOut = true, showLogin = cached == null) }
            started = true
            checkForUpdate()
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
                _state.update { it.copy(schedule = schedule, signedOut = false, loading = false) }
                // Once a calendar is chosen, keep it in step with every refresh.
                settings.calendarId?.let { if (hasCalendarPermission()) syncCalendar(it, quiet = true) }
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

    fun openSettings() = _state.update { it.copy(showSettings = true) }
    fun closeSettings() = _state.update { it.copy(showSettings = false) }

    fun setReminder(r: ReminderSettings) {
        settings.reminder = r
        _state.update { it.copy(reminder = r) }
        // Existing exported events get the new reminder too.
        settings.calendarId?.let { if (hasCalendarPermission()) syncCalendar(it, quiet = false) }
    }

    /** "Export to calendar" button, after permission has been granted. */
    fun exportToCalendar() {
        val id = settings.calendarId
        if (id != null) syncCalendar(id, quiet = false) else chooseCalendar()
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
                    onCalendarChosen(local, note = "Created a \"$LOCAL_CALENDAR_NAME\" calendar on this phone")
                }
            } else {
                _state.update { it.copy(calendarChoices = calendars) }
            }
        }
    }

    fun dismissCalendarPicker() = _state.update { it.copy(calendarChoices = null) }

    fun onCalendarChosen(cal: DeviceCalendar) = onCalendarChosen(cal, note = null)

    private fun onCalendarChosen(cal: DeviceCalendar, note: String?) {
        val previous = settings.calendarId
        _state.update { it.copy(calendarChoices = null) }
        viewModelScope.launch {
            if (previous != null && previous != cal.id) {
                // Moving to another calendar: don't leave copies (or our own empty calendar) behind.
                withContext(Dispatchers.IO) {
                    exporter.removeAll()
                    exporter.deleteLocalCalendarIfOurs(previous)
                }
            }
            settings.calendarId = cal.id
            _state.update { it.copy(calendarId = cal.id, calendarName = cal.name) }
            syncCalendar(cal.id, quiet = false, note = note)
        }
    }

    fun stopCalendarExport() {
        val id = settings.calendarId
        viewModelScope.launch {
            val (n, deletedOwn) = withContext(Dispatchers.IO) {
                if (!hasCalendarPermission()) 0 to false
                else exporter.removeAll() to (id != null && exporter.deleteLocalCalendarIfOurs(id))
            }
            settings.calendarId = null
            val msg = if (deletedOwn) "Removed $n shift events and the \"$LOCAL_CALENDAR_NAME\" calendar"
            else "Removed $n shift events from calendar"
            _state.update { it.copy(calendarId = null, calendarName = null, message = msg) }
        }
    }

    fun onCalendarPermissionDenied() =
        _state.update { it.copy(message = "Calendar permission is needed to export shifts") }

    fun messageShown() = _state.update { it.copy(message = null) }

    private fun syncCalendar(calendarId: Long, quiet: Boolean, note: String? = null) {
        val schedule = _state.value.schedule ?: run {
            _state.update { it.copy(message = "Nothing to export yet; refresh first") }
            return
        }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { exporter.sync(calendarId, schedule) }
                if (!quiet || result.added + result.updated + result.removed > 0) {
                    val text = if (note != null) "$note: $result" else result.toString()
                    _state.update { it.copy(message = text) }
                }
            } catch (e: Exception) {
                _state.update { it.copy(message = "Calendar export failed: ${e.message ?: e.javaClass.simpleName}") }
            }
        }
    }

    private suspend fun loadCalendarName() {
        val id = settings.calendarId ?: return
        if (!hasCalendarPermission()) return
        val name = withContext(Dispatchers.IO) {
            runCatching { exporter.writableCalendars().firstOrNull { it.id == id }?.name }.getOrNull()
        }
        _state.update { it.copy(calendarName = name) }
    }

    private fun hasCalendarPermission(): Boolean {
        val ctx = getApplication<Application>()
        return listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR).all {
            ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
        }
    }
}
