package com.basil.grocyscanner

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.KeyCharacterMap
import android.view.KeyEvent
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
import androidx.compose.runtime.SideEffect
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
import com.basil.grocyscanner.bazel.notifications.LowStockNotifier
import com.basil.grocyscanner.bazel.ui.BazelShell
import com.basil.grocyscanner.bazel.ui.BazelTab
import com.basil.grocyscanner.bazel.ui.BazelViewModel
import com.basil.grocyscanner.bazel.ui.theme.BazelTheme
import com.basil.grocyscanner.bazel.ui.theme.BazelTypography
import com.basil.grocyscanner.data.GrocyApi
import com.basil.grocyscanner.data.UserfieldCreateRequest
import com.basil.grocyscanner.ui.AiSetupScreen
import com.basil.grocyscanner.ui.CameraScanning
import com.basil.grocyscanner.ui.ScannerChoiceScreen
import com.basil.grocyscanner.ui.GrocyScannerApp
import com.basil.grocyscanner.ui.SettingsScreen
import com.basil.grocyscanner.ui.UnconfiguredScreen
import com.basil.grocyscanner.ui.theme.DeepPurple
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

class MainActivity : ComponentActivity() {

    private var viewModel by mutableStateOf<ScannerViewModel?>(null)

    // Set when a low-stock or expiring notification is tapped: open the Shop tab
    private var openRestockRequest by mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(LowStockNotifier.EXTRA_OPEN_RESTOCK, false)) openRestockRequest = true
    }

    // While scanning with the camera, either volume button turns the camera on or off.
    // Set from Compose: only on the scanner screen, in camera mode, with the setting on.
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

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (onWedgeScan != null && wedgeKey(event)) return true
        return super.dispatchKeyEvent(event)
    }

    /** True when the keyboard wedge used this key, so nothing else should see it. */
    private fun wedgeKey(event: KeyEvent): Boolean {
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
            return (key is KeyboardWedge.Key.Char || key == KeyboardWedge.Key.Tab) && !textFieldFocused()
        }
        return keyboardWedge.onKey(key, isDown, event.eventTime, textFieldFocused())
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

        val sharedPrefs = com.basil.grocyscanner.data.SecurePrefs.get(this)
        val savedUrl = sharedPrefs.getString("API_URL", null)
        val savedToken = sharedPrefs.getString("API_TOKEN", null)
        val geminiKey = sharedPrefs.getString("GEMINI_KEY", null)

        // Turning the device doesn't restart Basil (see configChanges in the manifest),
        // so scans, results and open prompts survive it
        val initialOrientation = ScreenOrientation.load(sharedPrefs, this)
        requestedOrientation = initialOrientation.activityValue

        if (!savedUrl.isNullOrBlank() && !savedToken.isNullOrBlank()) {
            val aiKeyToUse = if (sharedPrefs.getBoolean("AI_ENABLED", false)) geminiKey else null
            initializeApi(savedUrl, savedToken, aiKeyToUse)
        }

        setContent {
            // Basil's own screens keep their colors and take Bazel's fonts
            MaterialTheme(typography = BazelTypography) {
                val currentVm = viewModel
                // The open tab of the Bazel layout; Basil's scanner is home
                var shellTab by rememberSaveable { mutableStateOf(BazelTab.SCAN) }
                if (openRestockRequest) {
                    shellTab = BazelTab.RESTOCK
                    openRestockRequest = false
                }
                var aiEnabledState by remember { mutableStateOf(sharedPrefs.getBoolean("AI_ENABLED", false)) }
                var resetDurationSeconds by remember { mutableStateOf(sharedPrefs.getInt("RESET_DURATION", 8)) }
                // Scan sounds and vibration, both on unless turned off in Settings
                var soundEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("SOUND_ENABLED", true)) }
                var vibrationEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("VIBRATION_ENABLED", true)) }
                var volumeScanEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("VOLUME_KEY_SCAN", true)) }
                var geminiModelState by remember { mutableStateOf(GeminiConfig.model(sharedPrefs)) }
                var screenOrientation by remember { mutableStateOf(initialOrientation) }
                // Device location (null: item defaults), saved per device
                var deviceLocationId by remember { mutableStateOf(savedDeviceLocationId(sharedPrefs)) }
                var deviceLocationName by remember { mutableStateOf(sharedPrefs.getString(PURCHASE_LOCATION_NAME, null)) }

                val hasCamera = remember { CameraScanning.hasCamera(this) }
                // Asked on first run and again after logout. Installs from before camera
                // scanning have no answer saved and stay on the hardware scanner.
                var cameraScanEnabled by remember { mutableStateOf(hasCamera && sharedPrefs.getBoolean(CameraScanning.PREF_KEY, false)) }

                var currentScreen by remember {
                    mutableStateOf(
                        if (savedUrl.isNullOrBlank()) {
                            // First run: ask how this device scans, so the setup QR codes can be read
                            if (hasCamera && !sharedPrefs.contains(CameraScanning.PREF_KEY)) "scanner_choice" else "unconfigured"
                        }
                        else if (!sharedPrefs.contains("AI_ENABLED")) "ai_setup"
                        else "scanner"
                    )
                }

                fun chooseScanner(useCamera: Boolean) {
                    sharedPrefs.edit { putBoolean(CameraScanning.PREF_KEY, useCamera) }
                    cameraScanEnabled = useCamera
                    if (currentScreen == "scanner_choice") currentScreen = "unconfigured"
                }

                // Back to the scanner question, e.g. when the setup QR code won't scan this way
                fun backToScannerChoice() {
                    sharedPrefs.edit { remove(CameraScanning.PREF_KEY) }
                    cameraScanEnabled = false
                    currentScreen = "scanner_choice"
                }

                // Every scan lands here, from the hardware scanner's broadcast, a USB or
                // Bluetooth scanner typing like a keyboard, or the camera
                fun handleScan(scannedText: String, fromHardware: Boolean) {
                    when (currentScreen) {
                        "scanner_choice" -> {
                            // A hardware scan answers the question; if it was the Grocy QR code, use it too
                            if (fromHardware) {
                                chooseScanner(useCamera = false)
                                handleScan(scannedText, fromHardware)
                            }
                        }
                        "unconfigured" -> {
                            if (scannedText.contains("|")) {
                                val parts = scannedText.split("|")
                                if (parts.size >= 2) {
                                    sharedPrefs.edit {
                                        putString("API_URL", parts[0])
                                        putString("API_TOKEN", parts[1])
                                    }
                                    currentScreen = "ai_setup"
                                }
                            }
                        }
                        "ai_setup" -> {
                            sharedPrefs.edit {
                                putString("GEMINI_KEY", scannedText)
                                putBoolean("AI_ENABLED", true)
                            }
                            aiEnabledState = true
                            initializeApi(
                                sharedPrefs.getString("API_URL", "")!!,
                                sharedPrefs.getString("API_TOKEN", "")!!,
                                scannedText
                            )
                            currentScreen = "scanner"
                        }
                        "scanner" -> {
                            // A scan shows its result, so bring the scanner forward
                            shellTab = BazelTab.SCAN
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
                    val volumeKeysActive = cameraScanEnabled && volumeScanEnabled && currentScreen == "scanner" && shellTab == BazelTab.SCAN
                    SideEffect { volumeKeysScan = volumeKeysActive }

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
                        "scanner_choice" -> ScannerChoiceScreen(onChoose = { chooseScanner(it) })
                        "unconfigured" -> {
                            // Only devices with a camera were asked the question
                            val onBack: (() -> Unit)? = if (hasCamera) ({ backToScannerChoice() }) else null
                            BackHandler(enabled = onBack != null) { onBack?.invoke() }
                            UnconfiguredScreen(onCameraScan = onCameraScan, onBack = onBack)
                        }
                        "ai_setup" -> AiSetupScreen(
                            onEnableAi = {
                                sharedPrefs.edit { putBoolean("AI_ENABLED", true) }
                                aiEnabledState = true
                            },
                            onSkip = {
                                sharedPrefs.edit { putBoolean("AI_ENABLED", false) }
                                aiEnabledState = false
                                initializeApi(sharedPrefs.getString("API_URL", "")!!, sharedPrefs.getString("API_TOKEN", "")!!, null)
                                currentScreen = "scanner"
                            },
                            onCameraScan = onCameraScan
                        )
                        "scanner" -> currentVm?.let {
                            // Keyed by server, so connecting another Grocy starts fresh
                            val grocyUrl = sharedPrefs.getString("API_URL", "").orEmpty()
                            val bazelVm: BazelViewModel = viewModel(
                                key = "bazel_$grocyUrl",
                                factory = BazelViewModel.factory(
                                    repository = (application as BasilApplication).inventoryRepository,
                                    currentUserId = "grocy",
                                    appContext = applicationContext,
                                ),
                            )
                            // Tab bar back steps to the scanner first, then the usual home handling
                            BackHandler(enabled = shellTab != BazelTab.SCAN) { shellTab = BazelTab.SCAN }
                            BazelTheme {
                                BazelShell(
                                    viewModel = bazelVm,
                                    selectedTab = shellTab,
                                    onSelectTab = { tab -> shellTab = tab },
                                    onOpenScannerSettings = { currentScreen = "settings" },
                                    scanContent = {
                                        MaterialTheme(typography = BazelTypography) {
                                            GrocyScannerApp(
                                                it,
                                                resetDurationSeconds,
                                                onNavigateToSettings = { shellTab = BazelTab.SETTINGS },
                                                onCameraScan = onCameraScan,
                                                soundEnabled = soundEnabled,
                                                vibrationEnabled = vibrationEnabled,
                                                cameraTriggers = if (volumeKeysActive) cameraTriggers else null
                                            )
                                        }
                                    },
                                )
                            }
                        }
                        "settings" -> {
                            // Back gesture does what the back arrow does
                            BackHandler { currentScreen = "scanner" }
                            SettingsScreen(
                                isAiEnabled = aiEnabledState,
                                onToggleAi = { enabled ->
                                    aiEnabledState = enabled
                                    sharedPrefs.edit { putBoolean("AI_ENABLED", enabled) }
    
                                    if (enabled && sharedPrefs.getString("GEMINI_KEY", null).isNullOrBlank()) {
                                        currentScreen = "ai_setup"
                                    } else {
                                        initializeApi(
                                            sharedPrefs.getString("API_URL", "")!!,
                                            sharedPrefs.getString("API_TOKEN", "")!!,
                                            if (enabled) sharedPrefs.getString("GEMINI_KEY", null) else null
                                        )
                                    }
                                },
                                geminiModel = geminiModelState,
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
                                screenOrientation = screenOrientation,
                                onScreenOrientationChange = { orientation ->
                                    screenOrientation = orientation
                                    sharedPrefs.edit { putString(ScreenOrientation.PREF_KEY, orientation.prefValue) }
                                    requestedOrientation = orientation.activityValue
                                },
                                viewModel = currentVm!!,
                                onStartBatchMove = { locId, locName ->
                                    currentVm.startBatchMove(locId, locName)
                                    shellTab = BazelTab.SCAN
                                    currentScreen = "scanner"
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
                                    currentVm.setDeviceLocationId(location?.id)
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
                                        // How the screen is mounted isn't about the account; keep it
                                        putString(ScreenOrientation.PREF_KEY, screenOrientation.prefValue)
                                    }
                                    // Queued lookups read the server at run time, so one left
                                    // waiting could write into the next Grocy connected
                                    WorkManager.getInstance(applicationContext).cancelAllWork()
                                    lifecycleScope.launch { (application as BasilApplication).clearGrocyConnection() }
                                    shellTab = BazelTab.SCAN
                                    viewModel = null
                                    aiEnabledState = false
                                    resetDurationSeconds = 8
                                    soundEnabled = true
                                    vibrationEnabled = true
                                    volumeScanEnabled = true
                                    geminiModelState = GeminiConfig.DEFAULT_MODEL
                                    deviceLocationId = null
                                    deviceLocationName = null
                                    cameraScanEnabled = false
                                    currentScreen = if (hasCamera) "scanner_choice" else "unconfigured"
                                },
                                onNavigateBack = { currentScreen = "scanner" }
                            )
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
    }

    private fun initializeApi(url: String, token: String, geminiKey: String?) {
        var safeUrl = if (url.endsWith("/")) url else "$url/"
        if (!safeUrl.endsWith("api/")) safeUrl += "api/"

        val logging = HttpLoggingInterceptor { Log.d("GrocyNetwork", it) }
        logging.level = HttpLoggingInterceptor.Level.BODY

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
            // The Bazel screens read Grocy on their own; point them at the same server
            (application as BasilApplication).syncGrocyConnection(url, token)
            try {
                runInitialSetup(grocyApi)
            } catch (e: Exception) {
                Log.e("BasilDebug", "Schema setup failed, but continuing: ${e.message}")
            }

            viewModel = ScannerViewModel(
                grocyApi,
                geminiKey,
                EnrichmentScheduler(applicationContext),
                GeminiConfig.model(SecurePrefs.get(this@MainActivity))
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

        Log.d("BasilDebug", "Grocy database schema check complete.")
    }
}