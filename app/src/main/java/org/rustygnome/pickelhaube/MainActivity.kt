package org.rustygnome.pickelhaube

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.rustygnome.pickelhaube.contacts.ContactActions
import org.rustygnome.pickelhaube.data.AppLanguage
import org.rustygnome.pickelhaube.data.SettingsRepository
import org.rustygnome.pickelhaube.shortcut.LauncherShortcuts
import org.rustygnome.pickelhaube.ui.DialerViewModel
import org.rustygnome.pickelhaube.ui.PickelhaubeApp
import java.lang.ref.WeakReference

/** The app's one activity: the shared UI (PickelhaubeApp), and what Android hands it (links, shortcuts, widgets). */
class MainActivity : ComponentActivity() {

    private val platform by lazy { AndroidPlatform.of(this) }

    private val viewModel: DialerViewModel by viewModels {
        viewModelFactory { initializer { DialerViewModel(AndroidPlatform.of(application), SettingsRepository(application)) } }
    }

    /** Before Android 13: apply the language chosen in the settings (from then on Android does it). */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        platform.activity = WeakReference(this)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        // "Call via FRITZ!Box" in the contacts: keep its rows following the contacts.
        lifecycleScope.launch(Dispatchers.IO) { ContactActions.ensureScheduled(applicationContext) }

        setContent { PickelhaubeApp(viewModel, platform) }
    }

    override fun onResume() {
        super.onResume()
        platform.activity = WeakReference(this)
    }

    override fun onDestroy() {
        if (platform.activity?.get() === this) platform.activity = null
        super.onDestroy()
    }

    /** Back in the foreground: the network may have changed meanwhile. */
    override fun onStart() {
        super.onStart()
        viewModel.onForeground()
    }

    override fun onStop() {
        super.onStop()
        // Left, not just turned: "back" no longer leads to the picker left before.
        if (!isChangingConfigurations) viewModel.onLeftApp()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun Intent.widgetId(): Int? =
        getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            .takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }

    /**
     * Pre-fills the number when opened from a tel: link (e.g. tapping a number in Contacts) or with a
     * shared text; carries out
     * the entries of the launcher icon's menu – those only when they come through their alias, which
     * no other app can start, and not again when the app is reopened from the recent apps.
     */
    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        // Opened for something particular (shortcut, widget, link, shared text): "What's new" waits.
        if (intent.action != Intent.ACTION_MAIN) viewModel.holdBackWhatsNew()
        if (intent.component?.className == LauncherShortcuts.ALIAS) {
            if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
            when (intent.action) {
                LauncherShortcuts.ACTION_DIAL_NOW ->
                    intent.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart?.let(viewModel::dialFromShortcut)
                LauncherShortcuts.ACTION_PICKER -> viewModel.openPickerFromShortcut()
                LauncherShortcuts.ACTION_WIDGET_SETUP -> intent.widgetId()?.let(viewModel::openWidgetSetup)
                LauncherShortcuts.ACTION_WIDGET_DIAL -> intent.widgetId()?.let { id ->
                    viewModel.showWidgetEntry(id, intent.getIntExtra(LauncherShortcuts.EXTRA_WIDGET_ENTRY, -1))
                }
            }
            return
        }
        // Text shared from another app (e.g. an email signature): the phone number in it.
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let { viewModel.takeSharedText(it) }
            return
        }
        val data: Uri = intent.data ?: return
        if (data.scheme == "tel") {
            data.schemeSpecificPart?.let(viewModel::prefill)
        }
        // A "Call via FRITZ!Box" row tapped in the contacts app: its number, read from the row (if it is one).
        if (data.scheme == "content") {
            lifecycleScope.launch {
                withContext(Dispatchers.IO) { ContactActions.numberOf(applicationContext, data) }?.let(viewModel::prefill)
            }
        }
    }
}
