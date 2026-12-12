package com.thekaveman.myshifts

import android.Manifest
import android.content.Intent
import android.net.Uri
import com.thekaveman.myshifts.data.UpdateChecker
import com.thekaveman.myshifts.ui.UpdateDialog
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thekaveman.myshifts.ui.CalendarPickerDialog
import com.thekaveman.myshifts.ui.IntroAnimation
import com.thekaveman.myshifts.ui.LoginScreen
import com.thekaveman.myshifts.ui.PalletShiftsTheme
import com.thekaveman.myshifts.ui.ScheduleScreen
import com.thekaveman.myshifts.ui.ScheduleViewModel
import com.thekaveman.myshifts.ui.SettingsDialog

private val CALENDAR_PERMISSIONS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

class MainActivity : ComponentActivity() {
    private val vm: ScheduleViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            PalletShiftsTheme {
                val state by vm.state.collectAsStateWithLifecycle()
                // Only on a cold start: not after rotation or when the activity is recreated.
                var showIntro by rememberSaveable { mutableStateOf(savedInstanceState == null) }

                // Permission first, then whichever calendar action was asked for.
                // Remembered, so the pending action survives recompositions while the permission dialog is up.
                val afterPermission = remember { mutableStateOf<() -> Unit>({}) }
                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { results ->
                    if (results.values.all { it }) afterPermission.value() else vm.onCalendarPermissionDenied()
                }
                fun withCalendarPermission(action: () -> Unit) {
                    val granted = CALENDAR_PERMISSIONS.all {
                        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                    }
                    if (granted) action() else {
                        afterPermission.value = action
                        permissionLauncher.launch(CALENDAR_PERMISSIONS)
                    }
                }

                if (state.showLogin) {
                    LoginScreen(onLoggedIn = vm::onLoggedIn, onClose = vm::closeLogin)
                } else {
                    ScheduleScreen(
                        state = state,
                        onRefresh = vm::refresh,
                        onSignIn = vm::openLogin,
                        onSettings = vm::openSettings,
                        onExport = { withCalendarPermission(vm::exportToCalendar) },
                        onMessageShown = vm::messageShown,
                    )
                }

                if (state.showSettings) {
                    SettingsDialog(
                        state = state,
                        onReminderChange = vm::setReminder,
                        onChangeCalendar = { withCalendarPermission(vm::chooseCalendar) },
                        onStopExport = vm::stopCalendarExport,
                        onSignOut = vm::signOut,
                        onCheckForUpdatesChange = vm::setCheckForUpdates,
                        onDismiss = vm::closeSettings,
                    )
                }
                // After the intro: a dialog is its own window and would otherwise sit on top of it.
                val update = state.updateVersion
                if (update != null && !showIntro) {
                    UpdateDialog(
                        version = update,
                        onDownload = {
                            vm.dismissUpdate()
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UpdateChecker.RELEASES_PAGE)))
                        },
                        onLater = vm::dismissUpdate,
                    )
                }
                state.calendarChoices?.let { calendars ->
                    CalendarPickerDialog(
                        calendars = calendars,
                        selectedId = state.calendarId,
                        onPick = vm::onCalendarChosen,
                        onDismiss = vm::dismissCalendarPicker,
                    )
                }

                // Drawn last so it covers the app while the schedule loads underneath.
                if (showIntro) IntroAnimation(onFinished = { showIntro = false })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Coming back to the app is when you want fresh shifts.
        vm.refreshIfStale()
    }
}
