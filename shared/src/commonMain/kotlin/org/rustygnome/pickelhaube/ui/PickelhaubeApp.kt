@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package org.rustygnome.pickelhaube.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.backhandler.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.jetbrains.compose.resources.stringResource
import org.rustygnome.pickelhaube.data.SpeedDial
import org.rustygnome.pickelhaube.data.SpeedDials
import org.rustygnome.pickelhaube.platform.AppPlatform
import org.rustygnome.pickelhaube.platform.LocalAppPlatform
import org.rustygnome.pickelhaube.resources.Res
import org.rustygnome.pickelhaube.resources.*
import org.rustygnome.pickelhaube.ui.theme.PickelhaubeTheme

/**
 * "Back" on the pages that close to the one underneath – swiped, that one shows coming (see
 * AnimatedPages): where it leads, and doing it. Null on the others, which handle "back" themselves.
 */
private fun backStep(viewModel: DialerViewModel, state: UiState): BackStep? = when (state.page) {
    Page.DEFLECTIONS -> BackStep(state.closing(Page.DEFLECTIONS), viewModel.deflections::close)
    Page.LANGUAGE -> BackStep(state.closing(Page.LANGUAGE), viewModel::closeLanguage)
    // While setting up a speed dial, "back" only cancels that: the picker stays.
    Page.PICKER -> if (state.assigningSpeedDial == null) BackStep(state.closing(Page.PICKER), viewModel.picker::close) else null
    // Not before a first box is saved: the settings cannot be left yet.
    Page.CONNECTION -> if (state.settingsSaved) BackStep(state.closing(Page.CONNECTION), viewModel.connections::close) else null
    Page.SETTINGS -> BackStep(state.closing(Page.SETTINGS, Page.CONNECTION, Page.LANGUAGE), viewModel::closeSettings)
    else -> null
}

/**
 * The app: its pages (one shown, those opened before it underneath), and above them its dialogs –
 * the same on every platform; [platform] is the system it runs on.
 */
@Composable
fun PickelhaubeApp(viewModel: DialerViewModel, platform: AppPlatform) {
    /** Imports the opened settings file; then switches to the file's language, if it is not the one in use. */
    val importSettings: (CharArray?) -> Unit = { passphrase ->
        viewModel.transfer.import(passphrase) { language ->
            if (platform.languageChoice && language != platform.currentLanguage()) platform.setLanguage(language)
        }
    }
    CompositionLocalProvider(LocalAppPlatform provides platform) {
        PickelhaubeTheme {
            val state by viewModel.state.collectAsStateWithLifecycle()
            // The picker's scroll positions and search, kept while it is away – for "back" from the dialer.
            val pickerStates = rememberSaveableStateHolder()
            // Numbers grouped as they are written in the country of the box in use, on every screen.
            val dialingCodes = state.activeProfile?.dialingCodes
            val numberDisplay = remember(dialingCodes) {
                NumberDisplay(phoneNumberFormat(platform.deviceCountryIso(), dialingCodes))::show
            }
            // Names with the same initials in different colours, the same in all lists (see nameHues).
            val nameHues = remember(state.phonebooks, state.deviceContacts, state.boxCalls, state.phoneCalls) {
                nameHues(
                    (state.phonebooks + listOfNotNull(state.deviceContacts)).flatMap { book -> book.contacts.map { it.name } } +
                        (state.boxCalls + state.phoneCalls.orEmpty()).mapNotNull { it.name },
                )
            }
            CompositionLocalProvider(LocalNumberDisplay provides numberDisplay, LocalNameHues provides nameHues) {
                // Which page shows is decided in one place (UiState.page); the others stay open underneath.
                // Each page drawn with its own state; "back" on the pages opened over others follows the gesture.
                AnimatedPages(state, back = { backStep(viewModel, it) }) { shown ->
                    when (shown.page) {
                        Page.WELCOME -> {
                            val firstStart = shown.profiles.isEmpty()
                            WelcomeScreen(
                                firstStart = firstStart,
                                box = shown.welcomeBox,
                                boxUsers = shown.boxUsers,
                                busy = shown.busy,
                                connected = shown.welcomeConnected,
                                changePasswordRequest = shown.welcomeChangePassword,
                                onChangePasswordShown = viewModel.welcome::passwordChangeShown,
                                loginRejected = shown.loginRejected,
                                ringPhone = shown.selectedPhone,
                                ringPhoneOnBox = shown.dialPhoneOnBox,
                                saveCheck = shown.saveCheck,
                                onSaveUnchecked = viewModel.connections::saveUnchecked,
                                onSaveAnyway = viewModel.connections::saveAnyway,
                                onDismissSaveCheck = viewModel.connections::dismissSaveCheck,
                                onFindBox = viewModel.welcome::find,
                                onConnect = viewModel.welcome::connect,
                                onDemo = viewModel.welcome::connectDemo,
                                onLeave = viewModel.welcome::leave,
                                onFinish = viewModel.welcome::finish,
                                restoreOffer = {
                                    SettingsImportOffer(
                                        busy = shown.transferBusy,
                                        pendingImport = shown.pendingImport,
                                        importError = shown.importError,
                                        onOpenImport = viewModel.transfer::openFile,
                                        onImport = importSettings,
                                        onCancelImport = viewModel.transfer::cancelImport,
                                    )
                                },
                            )
                        }
                        Page.DEFLECTIONS -> {
                            DeflectionsScreen(
                                boxName = shown.activeProfile?.name,
                                deflections = shown.deflections,
                                busy = shown.busy,
                                tileDeflection = shown.tileDeflection,
                                onChooseTile = { viewModel.deflections.chooseTile(it.id) },
                                onToggle = { deflection, enabled -> viewModel.deflections.setEnabled(deflection.id, enabled) },
                                onReload = viewModel.deflections::load,
                                onBack = viewModel.deflections::close,
                            )
                        }
                        Page.LANGUAGE -> {
                            LanguageScreen(onBack = viewModel::closeLanguage)
                        }
                        Page.PICKER -> {
                            val routerBooksEnabled = shown.activeProfile?.phonebooksEnabled ?: true
                            // The box' phone books a contact can be handed over to: only while it is there.
                            val boxBooks = if (shown.phonebooksLoaded && !shown.noBoxReachable) shown.phonebooks else emptyList()
                            val boxSpeedDialsEnabled = shown.activeProfile?.speedDialsEnabled ?: true
                            val boxSpeedDials = remember(shown.phonebooks) { SpeedDials.fromPhonebooks(shown.phonebooks) }
                            // The box' speed dials as far as they can be set up now.
                            val editableBoxSpeedDials = boxSpeedDials.takeIf { boxSpeedDialsEnabled && boxBooks.any { !it.online } }
                            // Entries the box' own phone books have as copies of online contacts: they may be deleted.
                                val dialingCodes = shown.activeProfile?.dialingCodes
                            val onlineCopies = remember(boxBooks, dialingCodes) {
                                val countryIso = platform.deviceCountryIso()
                                onlineCopies(boxBooks) { numberKey(it, countryIso, dialingCodes) }
                            }
                            // A number's call button – not while picking one for a widget or a speed dial.
                            val callFromPicker: ((String) -> Unit)? =
                                if (shown.addingToWidget || shown.assigningSpeedDial != null) null else viewModel::callFromPicker
                            // While setting up a speed dial, "back" only cancels that (else see backStep).
                            BackHandler(enabled = shown.assigningSpeedDial != null) { viewModel.speedDials.cancelAssigning() }
                            val session = shown.pickerSession
                            // Opened anew: what was kept of the last time is let go.
                            LaunchedEffect(session) { if (session > 1) pickerStates.removeState("picker-${session - 1}") }
                            pickerStates.SaveableStateProvider("picker-$session") {
                            NumberPickerScreen(
                                tab = shown.pickerTab,
                                undoOffer = shown.undoOffer,
                                onUndo = viewModel.speedDials::undo,
                                onUndoGone = { viewModel.speedDials.dropUndo(it) },
                            quietError = shown.quietError,
                            onRetry = viewModel.boxActions::retry,
                            onQuietErrorGone = viewModel.boxActions::dismissError,
                                onTabChange = viewModel.picker::selectTab,
                                busy = shown.busy,
                                onReload = viewModel.picker::reload,
                                onBack = viewModel.picker::close,
                                recents = {
                                    RecentsTab(
                                        boxCalls = shown.boxCalls,
                                        boxCallsLoaded = shown.boxCallsLoaded,
                                        newSince = shown.newCallsSince,
                                        missedOnly = shown.recentsMissedOnly,
                                        onMissedOnlyChange = viewModel.picker::setRecentsMissedOnly,
                                        boxName = shown.activeProfile?.name,
                                        dialingCodes = shown.activeProfile?.dialingCodes,
                                        ownNumbers = shown.ownNumbers,
                                        contacts = remember(shown.phonebooks, routerBooksEnabled, shown.deviceContacts, shown.deviceContactsEnabled) {
                                            val books = (if (routerBooksEnabled) shown.phonebooks else emptyList()) +
                                                listOfNotNull(shown.deviceContacts?.takeIf { shown.deviceContactsEnabled })
                                            books.flatMap { it.contacts }
                                        },
                                        boxCallsEnabled = shown.activeProfile?.callListEnabled ?: true,
                                        phoneCalls = shown.phoneCalls,
                                        callLogEnabled = shown.callLogEnabled,
                                        callLogProblem = shown.callLogProblem,
                                        busy = shown.busy,
                                        onPick = viewModel.picker::pickNumber,
                                        onCall = callFromPicker,
                                        callEnabled = !shown.noBoxReachable,
                                        boxBooks = boxBooks,
                                        onHandOver = viewModel.picker::handOverToBox,
                                        phoneSpeedDials = shown.phoneSpeedDials.takeIf { shown.phoneSpeedDialsEnabled },
                                        onSetSpeedDial = viewModel.speedDials::setPhone,
                                        boxSpeedDials = editableBoxSpeedDials,
                                        onSetBoxSpeedDial = viewModel.speedDials::setBox,
                                        onReloadCallLog = viewModel.calls::loadPhoneCalls,
                                        onDisableCallLog = viewModel.calls::disablePhoneCalls,
                                    )
                                },
                                phonebooks = {
                                    PhonebookTab(
                                        // Possibly read only for the box' speed dials: then not shown here.
                                        routerBooks = if (routerBooksEnabled) shown.phonebooks else emptyList(),
                                        routerBooksEnabled = routerBooksEnabled,
                                        deviceContacts = shown.deviceContacts,
                                        deviceContactsEnabled = shown.deviceContactsEnabled,
                                        dialingCodes = shown.activeProfile?.dialingCodes,
                                        loaded = shown.phonebooksLoaded,
                                        busy = shown.busy,
                                        onPick = viewModel.picker::pickContactNumber,
                                        onCall = callFromPicker?.let { call -> { _: String, number: String -> call(number) } },
                                        callEnabled = !shown.noBoxReachable,
                                        phoneSpeedDials = shown.phoneSpeedDials.takeIf { shown.phoneSpeedDialsEnabled },
                                        onSetSpeedDial = viewModel.speedDials::setPhone,
                                        assigningSpeedDial = shown.assigningSpeedDial,
                                        boxSpeedDials = editableBoxSpeedDials,
                                        onSetBoxSpeedDial = viewModel.speedDials::setBox,
                                        onlineCopies = onlineCopies,
                                        onDeleteCopy = viewModel.speedDials::deleteOnlineCopy,
                                        onCancelAssigning = viewModel.speedDials::cancelAssigning,
                                        boxBooks = boxBooks,
                                        boxName = shown.activeProfile?.name,
                                        onHandOver = viewModel.picker::handOverToBox,
                                        onDeviceContactsAllowed = viewModel.picker::loadDeviceContacts,
                                        onDisableDeviceContacts = { viewModel.picker.setDeviceContactsEnabled(false) },
                                        askForDeviceContacts = shown.askForDeviceContacts,
                                        onDeviceContactsAnswer = viewModel.picker::answerDeviceContactsQuestion,
                                    )
                                },
                                speedDials = {
                                    SpeedDialTab(
                                        phoneSpeedDials = shown.phoneSpeedDials.takeIf { shown.phoneSpeedDialsEnabled },
                                        boxSpeedDials = boxSpeedDials.takeIf { boxSpeedDialsEnabled },
                                        boxName = shown.activeProfile?.name,
                                        boxLoaded = shown.phonebooksLoaded,
                                        busy = shown.busy,
                                        onPick = { if (shown.addingToWidget) viewModel.widget.add(it.name, it.number) else viewModel.numberInput.useSpeedDial(it) },
                                        onCall = callFromPicker?.let { { speedDial: SpeedDial -> viewModel.callSpeedDialFromPicker(speedDial) } },
                                        callEnabled = !shown.noBoxReachable,
                                        onAssign = viewModel.speedDials::startAssigning,
                                        onRemove = viewModel.speedDials::removePhone,
                                        boxEditable = editableBoxSpeedDials != null,
                                        onAssignBox = viewModel.speedDials::startAssigningBox,
                                        onRemoveBox = viewModel.speedDials::removeBox,
                                        onlineCopies = onlineCopies,
                                        onDeleteCopy = viewModel.speedDials::deleteOnlineCopy,
                                    )
                                },
                                internal = {
                                    InternalPhonesTab(
                                        phones = shown.internalPhones,
                                        busy = shown.busy,
                                        onPick = viewModel.numberInput::pickInternalPhone,
                                        onCall = callFromPicker?.let { { number: String, name: String -> viewModel.callInternalFromPicker(number, name) } },
                                        callEnabled = !shown.noBoxReachable,
                                        ringPhone = shown.selectedPhone,
                                    )
                                },
                                showInternal = shown.activeProfile?.internalCallsEnabled == true,
                            )
                            }
                        }
                        Page.WIDGET_SETUP -> {
                            // Shown only while there is one (see UiState.page).
                            val setup = shown.widgetSetup!!
                            // Done or not: back to where the widget was placed or tapped.
                            val leave = platform.integrations::leaveWidgetSetup
                            BackHandler { viewModel.widget.cancel(); leave() }
                            WidgetSetupScreen(
                                list = setup.list,
                                onTitleChange = viewModel.widget::setTitle,
                                onTransparentChange = viewModel.widget::setTransparent,
                                onAdd = viewModel.widget::startAdding,
                                onRemove = viewModel.widget::remove,
                                onMove = viewModel.widget::move,
                                onSave = { viewModel.widget.save(); leave() },
                                onCancel = { viewModel.widget.cancel(); leave() },
                            )
                        }
                        Page.CONNECTION -> {
                            // A fresh form for every box being edited (or added).
                            key(shown.editingProfileId ?: "new") {
                                val edited = shown.profiles.firstOrNull { it.id == shown.editingProfileId }
                                ConnectionSettingsScreen(
                                    initial = shown.config,
                                    canGoBack = shown.settingsSaved,
                                    hasTrustedCert = shown.config.trustedCertDer != null,
                                    busy = shown.busy,
                                    status = shown.status,
                                    initialName = shown.editingName,
                                    isNew = shown.editingProfileId == null,
                                    initialPhonebooksEnabled = edited?.phonebooksEnabled ?: true,
                                    initialCallListEnabled = edited?.callListEnabled ?: true,
                                    initialSpeedDialsEnabled = edited?.speedDialsEnabled ?: true,
                                    initialInternalCallsEnabled = edited?.internalCallsEnabled ?: false,
                                    boxInfo = edited?.info,
                                    dialingCodes = edited?.dialingCodes,
                                    userRights = edited?.userRights,
                                    boxUsers = shown.boxUsers,
                                    securityPort = shown.securityPort,
                                    onLookUpSecurityPort = viewModel.connections::lookUpSecurityPort,
                                    onLookUpUsers = viewModel.connections::lookUpUsers,
                                    hostNote = shown.hostNote,
                                    saveCheck = shown.saveCheck,
                                    onSaveUnchecked = viewModel.connections::saveUnchecked,
                                    onSaveAnyway = viewModel.connections::saveAnyway,
                                    onDismissSaveCheck = viewModel.connections::dismissSaveCheck,
                                    onSave = viewModel.connections::save,
                                    onBack = viewModel.connections::close,
                                    onDelete = shown.editingProfileId?.let { id -> { viewModel.connections.delete(id) } },
                                    onShowCertificate = viewModel.certificates::show,
                                    onForgetCertificate = viewModel.certificates::forget,
                                    // Nothing set up yet (e.g. just installed): the settings may come from a file instead.
                                    importOffer = if (shown.profiles.isEmpty()) {
                                        {
                                            SettingsImportOffer(
                                                busy = shown.transferBusy,
                                                pendingImport = shown.pendingImport,
                                                importError = shown.importError,
                                                onOpenImport = viewModel.transfer::openFile,
                                                onImport = importSettings,
                                                onCancelImport = viewModel.transfer::cancelImport,
                                            )
                                        }
                                    } else null,
                                )
                            }
                        }
                        Page.SETTINGS -> {
                            SettingsScreen(
                                profiles = shown.profiles,
                                activeProfileId = shown.activeProfileId,
                                activeIssue = shown.activeBoxIssue,
                                boxesSeen = shown.boxesSeen,
                                callMonitorsCheckable = shown.boxesToAsk.isNotEmpty(),
                                noBoxReachable = shown.noBoxReachable,
                                busy = shown.busy,
                                networkNotice = shown.networkNotice,
                                onEditProfile = viewModel.connections::edit,
                                onActivateProfile = viewModel::activateProfile,
                                onAddProfile = viewModel.connections::add,
                                onStartWelcomeTour = viewModel.welcome::start,
                                onShowWhatsNew = viewModel.whatsNew::show,
                                onBack = viewModel::closeSettings,
                                onOpenLanguage = viewModel::openLanguage,
                                deviceContactsEnabled = shown.deviceContactsEnabled,
                                onDeviceContactsChange = viewModel.picker::setDeviceContactsEnabled,
                                callLogEnabled = shown.callLogEnabled,
                                callLogProblem = shown.callLogProblem,
                                onEnableCallLog = viewModel.calls::enablePhoneCalls,
                                onDisableCallLog = viewModel.calls::disablePhoneCalls,
                                phoneSpeedDialsEnabled = shown.phoneSpeedDialsEnabled,
                                onPhoneSpeedDialsChange = viewModel.speedDials::setPhoneEnabled,
                                keyTonesEnabled = shown.keyTonesEnabled,
                                onKeyTonesChange = viewModel::setKeyTonesEnabled,
                                callStatusEnabled = shown.callStatusEnabled,
                                onCallStatusChange = viewModel.callStatus::setEnabled,
                                checkingCallMonitors = shown.checkingCallMonitors,
                                onCheckCallMonitors = viewModel.callStatus::checkMonitors,
                                transferBusy = shown.transferBusy,
                                pendingImport = shown.pendingImport,
                                importError = shown.importError,
                                onExportSettings = viewModel.transfer::export,
                                onOpenSettingsFile = viewModel.transfer::openFile,
                                onImportSettings = importSettings,
                                onCancelImport = viewModel.transfer::cancelImport,
                            )
                        }
                        Page.DIALER -> {
                            // A number just picked: "back" leads to the picker again, as it was left.
                            BackHandler(enabled = shown.backToPicker) { viewModel.picker.reopen() }
                            DialerScreen(
                                state = shown,
                                onNumberChange = viewModel.numberInput::onNumberChange,
                                onFieldChange = viewModel.numberInput::editField,
                                onRetry = viewModel.boxActions::retry,
                                onDigit = viewModel.numberInput::appendDigit,
                                onLongDigit = viewModel.numberInput::longPressDigit,
                                onBackspace = viewModel.numberInput::backspace,
                                onDial = { viewModel.dial() },
                                onDialHidden = { viewModel.dial(withhold = true) },
                                onHangup = viewModel::hangup,
                                onSelectPhone = viewModel::selectPhone,
                                onRefresh = viewModel::refreshPhones,
                                onOpenSettings = viewModel::openSettings,
                                onOpenPicker = { viewModel.picker.open() },
                                onShowMissedCalls = { viewModel.picker.open(missedOnly = true) },
                                onPaste = { viewModel.numberInput.takeNumbersFrom(it, fromClipboard = true) },
                                onChooseNumber = viewModel.numberInput::chooseNumber,
                                onDismissNumberChoice = viewModel.numberInput::dismissNumberChoice,
                                onOpenDeflections = viewModel.deflections::open,
                                onCheckLines = viewModel.calls::checkLines,
                                onDialFrom = { viewModel.dial(from = it) },
                                onSuggestion = viewModel.numberInput::takeSuggestion,
                                onPullRefresh = viewModel::refresh,
                            )
                        }
                    }
                }
            }

            // Errors block all use of the app: shown modally above whichever screen is open.
            state.error?.let { error ->
                ErrorDialog(
                    error = error,
                    canRetry = state.canRetry,
                    // Within the settings (e.g. a box chosen by hand there) the user is where they would lead.
                    offerSettings = !state.isOpen(Page.SETTINGS),
                    onRetry = viewModel.boxActions::retry,
                    onOpenSettings = viewModel::openSettingsFromError,
                    // In the welcome tour, a rejected login leads back to the password instead of just closing.
                    onDismiss = if (state.page == Page.WELCOME && state.loginRejected) viewModel.welcome::changePassword else viewModel.boxActions::dismissError,
                    dismissLabel = stringResource(
                        if (state.page == Page.WELCOME && state.loginRejected) Res.string.welcome_change_password else Res.string.close,
                    ),
                )
            }
            state.secondFactor?.let { challenge ->
                SecondFactorDialog(challenge = challenge, onCancel = viewModel.boxActions::cancelSecondFactor)
            }
            state.certificatePrompt?.let { prompt ->
                TrustCertificateDialog(
                    prompt = prompt,
                    onTrust = viewModel.boxActions::trustCertificate,
                    onReject = viewModel.boxActions::rejectCertificate,
                )
            }
            // After an update, once: over the dialer when nothing else is open; asked for in the settings, there.
            state.whatsNew?.let { versions ->
                val onDialer = state.page == Page.DIALER
                val nothingElse = state.error == null && state.secondFactor == null && state.certificatePrompt == null
                if (nothingElse && (onDialer || state.whatsNewRequested)) {
                    WhatsNewDialog(versions, onDismiss = viewModel.whatsNew::dismiss)
                }
            }
            state.viewedCertificate?.let { info ->
                ViewCertificateDialog(
                    info = info,
                    onClose = viewModel.certificates::close,
                    onForget = viewModel.certificates::forget,
                )
            }
            // A short note over whatever is shown, in the app's language.
            state.toast?.let { note ->
                val text = note.asString()
                LaunchedEffect(note) {
                    platform.showToast(text, long = true)
                    viewModel.toastShown()
                }
            }
        }
    }
}
