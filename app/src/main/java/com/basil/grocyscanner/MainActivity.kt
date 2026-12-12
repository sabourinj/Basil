package com.basil.grocyscanner

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.WindowManager
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.WorkManager
import com.basil.grocyscanner.notifications.LowStockNotifier
import com.basil.grocyscanner.ui.BasilShell
import com.basil.grocyscanner.ui.components.ScannerKeyHost
import com.basil.grocyscanner.ui.onboarding.GrocyConnectSheet
import com.basil.grocyscanner.ui.onboarding.SetupExtrasSheet
import com.basil.grocyscanner.ui.onboarding.WelcomeScreen
import com.basil.grocyscanner.ui.screens.DeviceSettings
import com.basil.grocyscanner.ui.BasilTab
import com.basil.grocyscanner.ui.BasilViewModel
import com.basil.grocyscanner.ui.theme.BasilTheme
import com.basil.grocyscanner.ui.theme.BasilTypography
import com.basil.grocyscanner.data.GrocyApi
import com.basil.grocyscanner.data.UserfieldCreateRequest
import com.basil.grocyscanner.ui.CameraScanning
import com.basil.grocyscanner.ui.inventory.ProductStockSheet
import com.basil.grocyscanner.ui.scan.ScanScreen
import com.basil.grocyscanner.ui.theme.DeepPurple
import com.basil.grocyscanner.notifications.MealIdeasNotifier
import com.basil.grocyscanner.viewmodel.AppMode
import com.basil.grocyscanner.viewmodel.ScannerViewModel
import com.basil.grocyscanner.work.EnrichmentScheduler
import com.basil.grocyscanner.data.GeminiConfig
import com.basil.grocyscanner.data.GeminiModels
import com.basil.grocyscanner.data.SecurePrefs
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.logging.HttpLoggingInterceptor
import okio.BufferedSink
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity(), ScannerKeyHost {

    private var viewModel by mutableStateOf<ScannerViewModel?>(null)

    // Who Grocy says Basil's API key belongs to, for Settings; null until asked or if it can't say
    private var grocyKeyUser by mutableStateOf<String?>(null)

    // Set when a low-stock or expiring notification is tapped: open the Shop tab
    private var openRestockRequest by mutableStateOf(false)
    // A meal ideas notification was tapped: back to Plan, where the ideas sheet is
    private var openMealIdeasRequest by mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(LowStockNotifier.EXTRA_OPEN_RESTOCK, false)) openRestockRequest = true
        if (intent.getBooleanExtra(MealIdeasNotifier.EXTRA_OPEN_MEAL_IDEAS, false)) openMealIdeasRequest = true
    }

    // While scanning with the camera, either volume button starts it: on Scan it turns the
    // camera on or off, on Stock it opens the search camera, and elsewhere it goes to Scan
    // with the camera on. Set from Compose: in camera mode with the setting on.
    @Volatile private var volumeKeysScan = false
    private val cameraTriggers = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private fun isVolumeKey(keyCode: Int) =
        keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (volumeKeysScan && isVolumeKey(keyCode)) {
            // One press, one toggle, even if the button is held
            if (event.repeatCount == 0) cameraTriggers.tryEmit(Unit)
            return true // consumed, so the volume doesn't change
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (volumeKeysScan && isVolumeKey(keyCode)) return true
        return super.onKeyUp(keyCode, event)
    }

    // USB and Bluetooth scanners that type like a keyboard. Set from Compose: listening
    // whenever Basil isn't using the camera, with scans going where broadcast scans go.
    @Volatile private var onWedgeScan: ((String) -> Unit)? = null
    private val keyboardWedge = KeyboardWedge(onScan = { code -> onWedgeScan?.invoke(code) })

    // The Screen timeout setting: Basil holds the screen on for this long after the last
    // touch, key or scan, then hands back to the device's own timeout
    private var screenTimeout = ScreenTimeout.DEVICE
    private val screenHandler = Handler(Looper.getMainLooper())
    private val releaseScreen = Runnable { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }

    private fun noteScreenActivity() {
        screenHandler.removeCallbacks(releaseScreen)
        val hold = screenTimeout.holdMillis
        if (hold == null) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (hold != Long.MAX_VALUE) screenHandler.postDelayed(releaseScreen, hold)
    }

    private fun applyScreenTimeout(timeout: ScreenTimeout) {
        screenTimeout = timeout
        noteScreenActivity()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        noteScreenActivity()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // A keyboard-style scanner's keys never reach onUserInteraction
        noteScreenActivity()
        if (onWedgeScan != null && wedgeKey(event)) return true
        return super.dispatchKeyEvent(event)
    }

    /**
     * Keys from an open sheet or dialog, which has its own window and so never passes
     * keys through [dispatchKeyEvent]. Without this, a USB scanner can't scan while one
     * is up, setup's Grocy and Gemini sheets included.
     */
    override fun onWindowKey(event: KeyEvent, inTextField: Boolean): Boolean {
        noteScreenActivity()
        // The volume buttons scan from behind a sheet too
        if (volumeKeysScan && isVolumeKey(event.keyCode)) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) cameraTriggers.tryEmit(Unit)
            return true
        }
        return onWedgeScan != null && wedgeKey(event, inTextField)
    }

    /** True when the keyboard wedge used this key, so nothing else should see it. */
    private fun wedgeKey(event: KeyEvent, inTextField: Boolean = textFieldFocused()): Boolean {
        val isDown = when (event.action) {
            KeyEvent.ACTION_DOWN -> true
            KeyEvent.ACTION_UP -> false
            else -> return false
        }
        val key = when (event.keyCode) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> KeyboardWedge.Key.End
            KeyEvent.KEYCODE_TAB -> KeyboardWedge.Key.Tab
            else -> {
                // Already shifted, so Grocycodes and QR payloads keep their case and symbols
                val unicode = event.unicodeChar
                if (unicode != 0 && unicode and KeyCharacterMap.COMBINING_ACCENT == 0 &&
                    !Character.isISOControl(unicode) && Character.isBmpCodePoint(unicode)
                ) KeyboardWedge.Key.Char(unicode.toChar()) else KeyboardWedge.Key.Other
            }
        }
        // A held key repeats; scanners never do that, so leave repeats alone
        // (except Tab and characters, which never get through outside a text field)
        if (isDown && event.repeatCount > 0) {
            return (key is KeyboardWedge.Key.Char || key == KeyboardWedge.Key.Tab) && !inTextField
        }
        return keyboardWedge.onKey(key, isDown, event.eventTime, inTextField)
    }

    /** Whether the focused view takes typing: a Compose text field or a classic EditText. */
    private fun textFieldFocused(): Boolean = currentFocus?.onCheckIsTextEditor() == true

    // Whether Basil is the Home app (kiosk use). Rechecked on every resume, since it's
    // changed in Android's settings.
    private var isDefaultHome by mutableStateOf(false)

    // As the Home app, Back on the main screen has nowhere to go: swallow it there instead
    // of dropping to an empty home. Compose's BackHandlers, added later, still win on
    // inner screens (settings, shopping, transfer).
    private val homeBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() { /* Already home */ }
    }

    private fun checkDefaultHome(): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = packageManager.resolveActivity(home, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        return resolved?.activityInfo?.packageName == packageName
    }

    override fun onResume() {
        super.onResume()
        isDefaultHome = checkDefaultHome()
        homeBackCallback.isEnabled = isDefaultHome
        noteScreenActivity()
    }

    /** Opens a system settings screen; false if this device doesn't have it. */
    private fun openSystemSettings(action: String): Boolean = try {
        startActivity(Intent(action))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(
                "#422939".toColorInt()
            )
        )
        val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)
        windowInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        windowInsetsController.hide(WindowInsetsCompat.Type.navigationBars())
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, homeBackCallback)
        openRestockRequest = intent?.getBooleanExtra(LowStockNotifier.EXTRA_OPEN_RESTOCK, false) == true
        openMealIdeasRequest = intent?.getBooleanExtra(MealIdeasNotifier.EXTRA_OPEN_MEAL_IDEAS, false) == true

        val sharedPrefs = com.basil.grocyscanner.data.SecurePrefs.get(this)
        val savedUrl = sharedPrefs.getString("API_URL", null)
        val savedToken = sharedPrefs.getString("API_TOKEN", null)
        val geminiKey = sharedPrefs.getString("GEMINI_KEY", null)

        // Turning the device doesn't restart Basil (see configChanges in the manifest),
        // so scans, results and open prompts survive it
        val initialOrientation = ScreenOrientation.load(sharedPrefs, this)
        requestedOrientation = initialOrientation.activityValue
        val initialScreenTimeout = ScreenTimeout.load(sharedPrefs)
        screenTimeout = initialScreenTimeout

        if (!savedUrl.isNullOrBlank() && !savedToken.isNullOrBlank()) {
            val aiKeyToUse = if (sharedPrefs.getBoolean("AI_ENABLED", false)) geminiKey else null
            initializeApi(savedUrl, savedToken, aiKeyToUse)
        }

        setContent {
            // The scanner's screens keep their colors and take the tab screens' fonts
            MaterialTheme(typography = BasilTypography) {
                val currentVm = viewModel
                // The open tab; Scan is home
                var shellTab by rememberSaveable { mutableStateOf(BasilTab.SCAN) }
                // The tab Settings returns to: the last one from the tab bar
                var lastBarTab by rememberSaveable { mutableStateOf(BasilTab.SCAN) }
                // Scan only, for a dedicated scanner: no tab bar, so nothing but Scan and Settings
                var scanOnly by remember { mutableStateOf(sharedPrefs.getBoolean(SCAN_ONLY, false)) }
                if (openRestockRequest) {
                    // A notification opens Shop, except where there are no tabs to leave it by
                    if (!scanOnly) shellTab = BasilTab.RESTOCK
                    openRestockRequest = false
                }
                // Set by a meal ideas notification; the view model reopens them once it's up
                var reopenMealIdeas by remember { mutableStateOf(false) }
                if (openMealIdeasRequest) {
                    if (!scanOnly) {
                        shellTab = BasilTab.PLAN
                        reopenMealIdeas = true
                    }
                    openMealIdeasRequest = false
                }
                var aiEnabledState by remember { mutableStateOf(sharedPrefs.getBoolean("AI_ENABLED", false)) }
                var hasGeminiKey by remember { mutableStateOf(!sharedPrefs.getString("GEMINI_KEY", null).isNullOrBlank()) }
                var resetDurationSeconds by remember { mutableStateOf(sharedPrefs.getInt("RESET_DURATION", 8)) }
                // Scan sounds and vibration, both on unless turned off in Settings
                var soundEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("SOUND_ENABLED", true)) }
                var vibrationEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("VIBRATION_ENABLED", true)) }
                var volumeScanEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("VOLUME_KEY_SCAN", true)) }
                var geminiModelState by remember { mutableStateOf(GeminiConfig.model(sharedPrefs)) }
                var screenOrientation by remember { mutableStateOf(initialOrientation) }
                var screenTimeoutState by remember { mutableStateOf(initialScreenTimeout) }
                // Device location (null: item defaults), saved per device
                var deviceLocationId by remember { mutableStateOf(savedDeviceLocationId(sharedPrefs)) }
                var deviceLocationName by remember { mutableStateOf(sharedPrefs.getString(PURCHASE_LOCATION_NAME, null)) }

                val hasCamera = remember { CameraScanning.hasCamera(this) }
                // Asked on first run and again after logout. Installs from before camera
                // scanning have no answer saved and stay on the hardware scanner.
                var cameraScanEnabled by remember { mutableStateOf(hasCamera && sharedPrefs.getBoolean(CameraScanning.PREF_KEY, false)) }

                var currentScreen by remember {
                    mutableStateOf(
                        // First run: welcome, then the Grocy sheet, then the extras sheet
                        if (savedUrl.isNullOrBlank()) "welcome"
                        else if (!sharedPrefs.contains("AI_ENABLED")) "extras"
                        else "scanner"
                    )
                }
                var showGrocySheet by remember { mutableStateOf(false) }
                // The scanner question is only for devices with a camera, and only until answered
                var extrasAskScanner by remember { mutableStateOf(hasCamera && !sharedPrefs.contains(CameraScanning.PREF_KEY)) }
                // A hardware scan during setup suggests that's how this device scans
                var sawHardwareScan by remember { mutableStateOf(false) }
                // Settings' Gemini switch with no key yet asks for one
                var showGeminiSheet by remember { mutableStateOf(false) }
                // Scans during setup go to whichever sheet is up. The Grocy one keeps the
                // last scan, since a hardware scan can arrive before the sheet opens.
                val grocySetupScans = remember { MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 4) }
                val extrasScans = remember { MutableSharedFlow<String>(extraBufferCapacity = 4) }
                val inventoryScans = remember { MutableSharedFlow<String>(extraBufferCapacity = 4) }
                val stockScans = remember { MutableSharedFlow<String>(extraBufferCapacity = 4) }

                fun saveGemini(key: String?) {
                    sharedPrefs.edit {
                        if (key != null) putString("GEMINI_KEY", key)
                        putBoolean("AI_ENABLED", key != null)
                    }
                    aiEnabledState = key != null
                    if (key != null) hasGeminiKey = true
                    initializeApi(
                        sharedPrefs.getString("API_URL", "")!!,
                        sharedPrefs.getString("API_TOKEN", "")!!,
                        key
                    )
                }

                fun finishSetup(useCamera: Boolean?, geminiKey: String?, scanOnlyChoice: Boolean?) {
                    if (useCamera != null) {
                        sharedPrefs.edit { putBoolean(CameraScanning.PREF_KEY, useCamera) }
                        cameraScanEnabled = useCamera
                    }
                    if (scanOnlyChoice != null) {
                        sharedPrefs.edit { putBoolean(SCAN_ONLY, scanOnlyChoice) }
                        scanOnly = scanOnlyChoice
                        if (scanOnlyChoice) lastBarTab = BasilTab.SCAN
                    }
                    saveGemini(geminiKey)
                    currentScreen = "scanner"
                }

                // Every scan lands here, from the hardware scanner's broadcast, a USB or
                // Bluetooth scanner typing like a keyboard, or the camera
                fun handleScan(scannedText: String, fromHardware: Boolean) {
                    when (currentScreen) {
                        "welcome" -> {
                            if (fromHardware) sawHardwareScan = true
                            showGrocySheet = true
                            grocySetupScans.tryEmit(scannedText)
                        }
                        "extras" -> {
                            if (fromHardware) sawHardwareScan = true
                            extrasScans.tryEmit(scannedText)
                        }
                        "scanner" -> if (showGeminiSheet) {
                            extrasScans.tryEmit(scannedText)
                        } else if (shellTab == BasilTab.INVENTORY) {
                            // On Inventory a scan looks the product up instead
                            inventoryScans.tryEmit(scannedText)
                        } else if (shellTab == BasilTab.AUDIT) {
                            // Mid-audit a stray scan mustn't jump away and buy or consume
                        } else if (scanOnly && viewModel?.currentMode?.value == AppMode.INVENTORY) {
                            // Scan only's Stock mode: the product's stock sheet, with its quick buttons
                            shellTab = BasilTab.SCAN
                            stockScans.tryEmit(scannedText)
                        } else {
                            // A scan shows its result, so bring the scanner forward
                            shellTab = BasilTab.SCAN
                            viewModel?.onBarcodeScanned(scannedText)
                        }
                    }
                }

                Surface(modifier = Modifier.fillMaxSize(), color = DeepPurple, contentColor = Color.White) {

                    val context = LocalContext.current
                    val lifecycleOwner = LocalLifecycleOwner.current

                    // Camera scans feed the same path as the hardware scanner
                    val onCameraScan: ((String) -> Unit)? =
                        if (cameraScanEnabled) { code -> handleScan(code, fromHardware = false) } else null
                    // On every screen of the app, not just Scan
                    val volumeKeysActive = cameraScanEnabled && volumeScanEnabled && currentScreen == "scanner"
                    SideEffect { volumeKeysScan = volumeKeysActive }
                    // Where a volume press goes: Scan's camera, Stock's search camera, or (from a
                    // screen with no scanner) over to Scan with its camera starting
                    val scanCameraToggles = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
                    val searchCameraOpens = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
                    var startScanCamera by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        cameraTriggers.collect {
                            when (shellTab) {
                                BasilTab.SCAN -> scanCameraToggles.tryEmit(Unit)
                                BasilTab.INVENTORY -> searchCameraOpens.tryEmit(Unit)
                                else -> {
                                    if (shellTab.inBar) lastBarTab = shellTab
                                    shellTab = BasilTab.SCAN
                                    startScanCamera = true
                                }
                            }
                        }
                    }

                    // Without the camera, USB/Bluetooth keyboard-style scanners count as the
                    // hardware scanner too, so they also answer "How will you scan?"
                    val wedgeActive = !cameraScanEnabled
                    SideEffect {
                        onWedgeScan = if (wedgeActive) { code -> handleScan(code, fromHardware = true) } else null
                    }

                    DisposableEffect(lifecycleOwner, currentScreen) {
                        val receiver = object : BroadcastReceiver() {
                            override fun onReceive(context: Context?, intent: Intent?) {
                                val scannedText = intent?.getStringExtra("barcode_data")?.trim()
                                if (scannedText.isNullOrBlank()) return
                                // A scan from the built-in scanner counts as using Basil
                                noteScreenActivity()
                                handleScan(scannedText, fromHardware = true)
                            }
                        }

                        val observer = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_RESUME) {
                                context.registerReceiver(receiver, IntentFilter("com.basil.grocyscanner.SCAN"), RECEIVER_EXPORTED)
                            } else if (event == Lifecycle.Event.ON_PAUSE) {
                                context.unregisterReceiver(receiver)
                            }
                        }

                        lifecycleOwner.lifecycle.addObserver(observer)

                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                            try { context.unregisterReceiver(receiver) } catch (e: IllegalArgumentException) { /* Ignored */ }
                        }
                    }

                    when (currentScreen) {
                        "welcome", "extras" -> BasilTheme {
                            androidx.compose.material3.Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.background,
                                contentColor = MaterialTheme.colorScheme.onBackground,
                            ) {
                                WelcomeScreen(onGetStarted = { showGrocySheet = true })
                            }
                            if (currentScreen == "welcome" && showGrocySheet) {
                                GrocyConnectSheet(
                                    hasCamera = hasCamera,
                                    incomingScans = grocySetupScans,
                                    onTest = { url, key ->
                                        (application as BasilApplication).inventoryRepository.testGrocyConnection(url, key)
                                    },
                                    onConnected = { url, key ->
                                        sharedPrefs.edit {
                                            putString("API_URL", url)
                                            putString("API_TOKEN", key)
                                        }
                                        showGrocySheet = false
                                        grocySetupScans.resetReplayCache()
                                        extrasAskScanner = hasCamera
                                        currentScreen = "extras"
                                    },
                                    onDismiss = {
                                        showGrocySheet = false
                                        grocySetupScans.resetReplayCache()
                                    },
                                )
                            }
                            if (currentScreen == "extras") {
                                SetupExtrasSheet(
                                    askScanner = extrasAskScanner,
                                    hasCamera = hasCamera,
                                    defaultUseCamera = hasCamera && !sawHardwareScan,
                                    incomingScans = extrasScans,
                                    onDone = { useCamera, key, scanOnlyChoice -> finishSetup(useCamera, key, scanOnlyChoice) },
                                    inSetup = true,
                                    // A scan from a built-in scanner during setup suggests a dedicated one
                                    defaultScanOnly = scanOnly || sawHardwareScan,
                                )
                            }
                        }
                        "scanner" -> currentVm?.let {
                            // Keyed by server, so connecting another Grocy starts fresh
                            val grocyUrl = sharedPrefs.getString("API_URL", "").orEmpty()
                            val basilVm: BasilViewModel = viewModel(
                                key = "basil_$grocyUrl",
                                factory = BasilViewModel.factory(
                                    repository = (application as BasilApplication).inventoryRepository,
                                    currentUserId = "grocy",
                                    appContext = applicationContext,
                                ),
                            )
                            LaunchedEffect(reopenMealIdeas) {
                                if (reopenMealIdeas) {
                                    basilVm.reopenMealIdeas()
                                    reopenMealIdeas = false
                                }
                            }
                            val vmLocations by it.locations.collectAsState()
                            val deviceSettings = DeviceSettings(
                                isAiEnabled = aiEnabledState,
                                onToggleAi = { enabled ->
                                    aiEnabledState = enabled
                                    sharedPrefs.edit { putBoolean("AI_ENABLED", enabled) }

                                    if (enabled && sharedPrefs.getString("GEMINI_KEY", null).isNullOrBlank()) {
                                        showGeminiSheet = true
                                    } else {
                                        initializeApi(
                                            sharedPrefs.getString("API_URL", "")!!,
                                            sharedPrefs.getString("API_TOKEN", "")!!,
                                            if (enabled) sharedPrefs.getString("GEMINI_KEY", null) else null
                                        )
                                    }
                                },
                                geminiModel = geminiModelState,
                                hasGeminiKey = hasGeminiKey,
                                onForgetGeminiKey = {
                                    sharedPrefs.edit {
                                        remove("GEMINI_KEY")
                                        putBoolean("AI_ENABLED", false)
                                    }
                                    hasGeminiKey = false
                                    aiEnabledState = false
                                    initializeApi(
                                        sharedPrefs.getString("API_URL", "")!!,
                                        sharedPrefs.getString("API_TOKEN", "")!!,
                                        null
                                    )
                                },
                                onGeminiModelChange = { model ->
                                    geminiModelState = model
                                    sharedPrefs.edit { putString(GeminiConfig.PREF_KEY, model) }
                                    // Rebuild so the scanner's own Gemini calls switch too
                                    initializeApi(
                                        sharedPrefs.getString("API_URL", "")!!,
                                        sharedPrefs.getString("API_TOKEN", "")!!,
                                        if (aiEnabledState) sharedPrefs.getString("GEMINI_KEY", null) else null
                                    )
                                },
                                loadGeminiModels = {
                                    val key = sharedPrefs.getString("GEMINI_KEY", null)
                                    if (key.isNullOrBlank()) emptyList() else GeminiModels.fetchFlashModels(key)
                                },
                                resetDurationSeconds = resetDurationSeconds,
                                onResetDurationChange = { duration ->
                                    resetDurationSeconds = duration
                                    sharedPrefs.edit { putInt("RESET_DURATION", duration) }
                                },
                                isSoundEnabled = soundEnabled,
                                onToggleSound = { enabled ->
                                    soundEnabled = enabled
                                    sharedPrefs.edit { putBoolean("SOUND_ENABLED", enabled) }
                                },
                                isVibrationEnabled = vibrationEnabled,
                                onToggleVibration = { enabled ->
                                    vibrationEnabled = enabled
                                    sharedPrefs.edit { putBoolean("VIBRATION_ENABLED", enabled) }
                                },
                                // Only offered when scanning with the camera
                                isVolumeScanEnabled = if (cameraScanEnabled) volumeScanEnabled else null,
                                onToggleVolumeScan = { enabled ->
                                    volumeScanEnabled = enabled
                                    sharedPrefs.edit { putBoolean("VOLUME_KEY_SCAN", enabled) }
                                },
                                useCamera = if (hasCamera) cameraScanEnabled else null,
                                onUseCameraChange = { useCamera ->
                                    cameraScanEnabled = useCamera
                                    sharedPrefs.edit { putBoolean(CameraScanning.PREF_KEY, useCamera) }
                                },
                                screenOrientation = screenOrientation,
                                onScreenOrientationChange = { orientation ->
                                    screenOrientation = orientation
                                    sharedPrefs.edit { putString(ScreenOrientation.PREF_KEY, orientation.prefValue) }
                                    requestedOrientation = orientation.activityValue
                                },
                                apiKeyEnding = sharedPrefs.getString("API_TOKEN", null)?.trim()?.takeLast(4)?.takeIf { it.length == 4 },
                                apiKeyUser = grocyKeyUser,
                                screenTimeout = screenTimeoutState,
                                onScreenTimeoutChange = { timeout ->
                                    screenTimeoutState = timeout
                                    sharedPrefs.edit { putString(ScreenTimeout.PREF_KEY, timeout.prefValue) }
                                    applyScreenTimeout(timeout)
                                },
                                isScanOnly = scanOnly,
                                onToggleScanOnly = { enabled ->
                                    scanOnly = enabled
                                    sharedPrefs.edit { putBoolean(SCAN_ONLY, enabled) }
                                    // Closing Settings then lands on Scan, the one screen left
                                    if (enabled) lastBarTab = BasilTab.SCAN
                                    // Stock mode is Scan only's; without it, back to Purchase
                                    if (!enabled && it.currentMode.value == AppMode.INVENTORY) it.setMode(AppMode.PURCHASE)
                                },
                                locations = vmLocations,
                                onStartBatchMove = { locId, locName ->
                                    it.startBatchMove(locId, locName)
                                    shellTab = BasilTab.SCAN
                                },
                                deviceLocationId = deviceLocationId,
                                deviceLocationName = deviceLocationName,
                                onDeviceLocationChange = { location ->
                                    deviceLocationId = location?.id
                                    deviceLocationName = location?.name
                                    sharedPrefs.edit {
                                        if (location == null) {
                                            remove(PURCHASE_LOCATION_ID)
                                            remove(PURCHASE_LOCATION_NAME)
                                        } else {
                                            putInt(PURCHASE_LOCATION_ID, location.id)
                                            putString(PURCHASE_LOCATION_NAME, location.name)
                                        }
                                    }
                                    it.setDeviceLocationId(location?.id)
                                },
                                isDefaultHome = isDefaultHome,
                                onOpenAndroidSettings = { openSystemSettings(Settings.ACTION_SETTINGS) },
                                onChangeHomeApp = {
                                    if (!openSystemSettings(Settings.ACTION_HOME_SETTINGS)) openSystemSettings(Settings.ACTION_SETTINGS)
                                },
                                onLogout = {
                                    // Clears everything, the scanner choice included, and
                                    // starts over from the first-run question
                                    sharedPrefs.edit {
                                        clear()
                                        // How the screen is mounted, and whether it's a dedicated
                                        // scanner, aren't about the account; keep them
                                        putString(ScreenOrientation.PREF_KEY, screenOrientation.prefValue)
                                        putString(ScreenTimeout.PREF_KEY, screenTimeoutState.prefValue)
                                        putBoolean(SCAN_ONLY, scanOnly)
                                    }
                                    // Queued lookups read the server at run time, so one left
                                    // waiting could write into the next Grocy connected
                                    WorkManager.getInstance(applicationContext).cancelAllWork()
                                    lifecycleScope.launch { (application as BasilApplication).clearGrocyConnection() }
                                    shellTab = BasilTab.SCAN
                                    viewModel = null
                                    grocyKeyUser = null
                                    aiEnabledState = false
                                    hasGeminiKey = false
                                    resetDurationSeconds = 8
                                    soundEnabled = true
                                    vibrationEnabled = true
                                    volumeScanEnabled = true
                                    geminiModelState = GeminiConfig.DEFAULT_MODEL
                                    deviceLocationId = null
                                    deviceLocationName = null
                                    cameraScanEnabled = false
                                    sawHardwareScan = false
                                    extrasAskScanner = hasCamera
                                    currentScreen = "welcome"
                                },
                            )
                            // Tab bar back steps to the scanner first, then the usual home handling
                            BackHandler(enabled = shellTab != BasilTab.SCAN && shellTab != BasilTab.AUDIT) {
                                // Back from Settings returns to where it was opened from
                                shellTab = if (!shellTab.inBar) lastBarTab else BasilTab.SCAN
                            }
                            BasilTheme {
                                BasilShell(
                                    viewModel = basilVm,
                                    selectedTab = shellTab,
                                    onSelectTab = { tab ->
                                        if (shellTab.inBar) lastBarTab = shellTab
                                        shellTab = tab
                                    },
                                    onCloseSettings = { shellTab = lastBarTab },
                                    deviceSettings = deviceSettings,
                                    productSheet = { target, stock, onEdit, onDismiss ->
                                        ProductStockSheet(
                                            // Scan-only devices look things up; editing products is for the full app
                                            scanner = it, target = target, stock = stock, onEdit = onEdit.takeUnless { scanOnly }, onDismiss = onDismiss,
                                            onStockChanged = { basilVm.refreshBackend(silent = true) },
                                        )
                                    },
                                    inventoryScans = inventoryScans,
                                    stockScans = stockScans,
                                    cameraSearch = cameraScanEnabled,
                                    searchCameraOpens = if (volumeKeysActive) searchCameraOpens else null,
                                    scanContent = {
                                        ScanScreen(
                                            viewModel = it,
                                            resetDurationSeconds = resetDurationSeconds,
                                            onCameraScan = onCameraScan,
                                            onManualScan = { code -> handleScan(code, fromHardware = false) },
                                            soundEnabled = soundEnabled,
                                            vibrationEnabled = vibrationEnabled,
                                            cameraTriggers = if (volumeKeysActive) scanCameraToggles else null,
                                            startCamera = startScanCamera,
                                            onCameraStarted = { startScanCamera = false },
                                            scanOnly = scanOnly,
                                        )
                                    },
                                )
                                if (showGeminiSheet) {
                                    SetupExtrasSheet(
                                        askScanner = false,
                                        hasCamera = hasCamera,
                                        defaultUseCamera = cameraScanEnabled,
                                        incomingScans = extrasScans,
                                        onDone = { _, key, _ ->
                                            showGeminiSheet = false
                                            saveGemini(key)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun savedDeviceLocationId(prefs: android.content.SharedPreferences): Int? =
        prefs.getInt(PURCHASE_LOCATION_ID, -1).takeIf { it >= 0 }

    private companion object {
        const val PURCHASE_LOCATION_ID = "PURCHASE_LOCATION_ID"
        const val PURCHASE_LOCATION_NAME = "PURCHASE_LOCATION_NAME"
        const val SCAN_ONLY = "SCAN_ONLY"
    }

    private fun initializeApi(url: String, token: String, geminiKey: String?) {
        var safeUrl = if (url.endsWith("/")) url else "$url/"
        if (!safeUrl.endsWith("api/")) safeUrl += "api/"

        // One line per request: whole bodies (the full stock list, every product) cost a
        // slow device real time, and the key never belongs in the device log
        val logging = HttpLoggingInterceptor { Log.d("GrocyNetwork", it) }
        logging.level = HttpLoggingInterceptor.Level.BASIC
        logging.redactHeader("GROCY-API-KEY")

        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .addInterceptor { chain ->
                val original = chain.request()
                val requestBuilder = original.newBuilder()
                    .header("GROCY-API-KEY", token)
                    .header("Accept", "application/json")

                if (original.body != null) {
                    val oldBody = original.body
                    val newBody = object : RequestBody() {
                        override fun contentType() = "application/json".toMediaTypeOrNull()
                        override fun contentLength() = oldBody?.contentLength() ?: -1L
                        override fun writeTo(sink: BufferedSink) { oldBody?.writeTo(sink) }
                    }
                    requestBuilder.method(original.method, newBody)
                }
                chain.proceed(requestBuilder.build())
            }.addInterceptor(logging).build()

        val retrofit = Retrofit.Builder().baseUrl(safeUrl).client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create()).build()

        val grocyApi = retrofit.create(GrocyApi::class.java)

        lifecycleScope.launch {
            // The tab screens read Grocy on their own; point them at the same server
            (application as BasilApplication).syncGrocyConnection(url, token)
            try {
                runInitialSetup(grocyApi)
            } catch (e: Exception) {
                Log.e("BasilDebug", "Schema setup failed, but continuing: ${e.message}")
            }
            grocyKeyUser = try {
                val reply = grocyApi.getCurrentUser()
                val user = if (reply.isJsonArray) reply.asJsonArray.firstOrNull()?.asJsonObject else reply.asJsonObject
                fun field(name: String) = user?.get(name)?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
                field("display_name") ?: field("username")
            } catch (e: Exception) {
                Log.w("BasilDebug", "Couldn't ask Grocy who the API key belongs to: ${e.message}")
                null
            }

            viewModel = ScannerViewModel(
                grocyApi,
                geminiKey,
                EnrichmentScheduler(applicationContext),
                GeminiConfig.model(SecurePrefs.get(this@MainActivity)),
                (application as BasilApplication).inventoryRepository,
            ).apply { setDeviceLocationId(savedDeviceLocationId(SecurePrefs.get(this@MainActivity))) }
        }
    }

    private suspend fun runInitialSetup(api: GrocyApi) {
        val existingFields = api.getUserfields()

        // 1. Expiration Strategy for Product Groups
        val expStrategyExists = existingFields.any {
            it.name == "expiration_strategy" && it.entity == "product_groups"
        }
        if (!expStrategyExists) {
            Log.d("BasilDebug", "Injecting expiration_strategy field...")
            api.createUserfield(UserfieldCreateRequest())
        }

        // 2. Auto Print Label for Barcodes
        val autoPrintExists = existingFields.any {
            it.name == "auto_print_label" && it.entity == "product_barcodes"
        }
        if (!autoPrintExists) {
            Log.d("BasilDebug", "Injecting auto_print_label field...")
            api.createUserfield(UserfieldCreateRequest(
                name = "auto_print_label",
                caption = "Auto Print Label",
                type = "checkbox",
                entity = "product_barcodes",
                config = null
            ))
        }

        // 3. Do Not Buy for Products
        val doNotBuyExists = existingFields.any {
            it.name == "do_not_buy" && it.entity == "products"
        }
        if (!doNotBuyExists) {
            Log.d("BasilDebug", "Injecting do_not_buy field...")
            api.createUserfield(UserfieldCreateRequest(
                name = "do_not_buy",
                caption = "Do Not Buy",
                type = "checkbox",
                entity = "products",
                config = null
            ))
        }

        // 4. Parent Product flag, set on parents Basil (or the nightly parent script) creates
        val parentProductExists = existingFields.any {
            it.name == "parent_product" && it.entity == "products"
        }
        if (!parentProductExists) {
            Log.d("BasilDebug", "Injecting parent_product field...")
            api.createUserfield(UserfieldCreateRequest(
                name = "parent_product",
                caption = "Parent Product",
                type = "checkbox",
                entity = "products",
                config = null
            ))
        }

        // Leftover flag: Basil deletes these products once they're eaten
        if (existingFields.none { it.name == "leftover" && it.entity == "products" }) {
            Log.d("BasilDebug", "Injecting leftover field...")
            api.createUserfield(UserfieldCreateRequest(
                name = "leftover",
                caption = "Leftover",
                type = "checkbox",
                entity = "products",
                config = null
            ))
        }

        // 5. Meal plan entries: instructions and a picture, for the meal ideas Basil plans.
        // Grocy shows both on the entry, and Basil's Plan tab reads them back.
        if (existingFields.none { it.name == "instructions" && it.entity == "meal_plan" }) {
            Log.d("BasilDebug", "Injecting meal_plan instructions field...")
            api.createUserfield(UserfieldCreateRequest(
                name = "instructions",
                caption = "Instructions",
                type = "text-multi-line",
                entity = "meal_plan",
                config = null
            ))
        }
        // And whether Basil's meal ideas (Gemini) came up with the entry
        if (existingFields.none { it.name == "ai_generated" && it.entity == "meal_plan" }) {
            Log.d("BasilDebug", "Injecting meal_plan ai_generated field...")
            api.createUserfield(UserfieldCreateRequest(
                name = "ai_generated",
                caption = "AI Generated",
                type = "checkbox",
                entity = "meal_plan",
                config = null
            ))
        }
        if (existingFields.none { it.name == "picture" && it.entity == "meal_plan" }) {
            Log.d("BasilDebug", "Injecting meal_plan picture field...")
            api.createUserfield(UserfieldCreateRequest(
                name = "picture",
                caption = "Picture",
                type = "image",
                entity = "meal_plan",
                config = null
            ))
        }

        Log.d("BasilDebug", "Grocy database schema check complete.")
    }
}