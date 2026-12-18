package com.navwatch.bridge.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.widget.Toast
import java.security.MessageDigest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.navwatch.bridge.R
import com.navwatch.bridge.data.BridgePreferences
import com.navwatch.bridge.data.NavigationStateBus
import com.navwatch.bridge.databinding.ActivityMainBinding
import com.navwatch.bridge.model.ManeuverDirection
import com.navwatch.bridge.model.NavigationInstruction
import com.navwatch.bridge.model.RelayMode
import com.navwatch.bridge.parser.MapsNavigationParser
import com.navwatch.bridge.relay.WatchNotificationDispatcher
import com.navwatch.bridge.relay.WearEngineRelayManager
import com.navwatch.bridge.service.MapsNotificationListenerService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: BridgePreferences
    private lateinit var dispatcher: WatchNotificationDispatcher
    private lateinit var wearEngine: WearEngineRelayManager
    private var simulationJob: Job? = null
    private var appSha256: String = ""

    private val postNotificationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshPermissionStatus()
        if (granted) {
            Toast.makeText(this, "Đã cấp quyền gửi thông báo", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Cần quyền thông báo để đẩy sang Watch Fit 4 Pro", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = BridgePreferences(this)
        dispatcher = WatchNotificationDispatcher(this)
        wearEngine = WearEngineRelayManager(this)

        setupControls()
        observeState()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
        if (isNotificationListenerEnabled()) {
            runCatching {
                NotificationListenerService.requestRebind(
                    ComponentName(this, MapsNotificationListenerService::class.java)
                )
            }
        }
    }

    private fun setupControls() {
        binding.switchBridgeEnabled.isChecked = prefs.isBridgeEnabled
        binding.switchBridgeEnabled.setOnCheckedChangeListener { _, isChecked ->
            prefs.isBridgeEnabled = isChecked
        }

        when (prefs.relayMode) {
            RelayMode.SMART_MILESTONES -> binding.rbSmartMilestones.isChecked = true
            RelayMode.INTERVAL -> binding.rbInterval.isChecked = true
        }
        binding.rgRelayMode.setOnCheckedChangeListener { _, checkedId ->
            prefs.relayMode = if (checkedId == R.id.rbInterval) {
                RelayMode.INTERVAL
            } else {
                RelayMode.SMART_MILESTONES
            }
        }

        binding.sliderInterval.value = prefs.intervalSeconds.toFloat()
        updateIntervalLabel(prefs.intervalSeconds)
        binding.sliderInterval.addOnChangeListener { _, value, fromUser ->
            val sec = value.toInt()
            updateIntervalLabel(sec)
            if (fromUser) {
                prefs.intervalSeconds = sec
            }
        }

        binding.switchWakeWatch.isChecked = prefs.wakeWatchPerAlert
        binding.switchWakeWatch.setOnCheckedChangeListener { _, isChecked ->
            prefs.wakeWatchPerAlert = isChecked
        }

        binding.switchIncludeEta.isChecked = prefs.includeEta
        binding.switchIncludeEta.setOnCheckedChangeListener { _, isChecked ->
            prefs.includeEta = isChecked
        }

        binding.switchAutoClear.isChecked = prefs.autoClearOnStop
        binding.switchAutoClear.setOnCheckedChangeListener { _, isChecked ->
            prefs.autoClearOnStop = isChecked
        }

        binding.btnGrantListener.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        binding.btnGrantPostNotif.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                postNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openAppNotificationSettings()
            }
        }

        binding.btnBatterySettings.setOnClickListener {
            openBatteryOptimizationSettings()
        }

        binding.btnScanMaps.setOnClickListener {
            scanActiveGoogleMaps()
        }

        binding.btnAppDetails.setOnClickListener {
            openAppDetailsSettings()
        }

        binding.btnTestSingle.setOnClickListener {
            sendSingleTestAlert()
        }

        binding.btnTestRoute.setOnClickListener {
            toggleRouteSimulation()
        }

        binding.btnOpenMaps.setOnClickListener {
            openGoogleMaps()
        }

        binding.btnClearLogs.setOnClickListener {
            NavigationStateBus.clearLogs()
        }

        binding.switchUseWearEngine.isChecked = prefs.useWearEngineP2p
        binding.switchUseWearEngine.setOnCheckedChangeListener { _, isChecked ->
            prefs.useWearEngineP2p = isChecked
        }

        binding.switchNotifFallback.isChecked = prefs.alsoSendNotificationFallback
        binding.switchNotifFallback.setOnCheckedChangeListener { _, isChecked ->
            prefs.alsoSendNotificationFallback = isChecked
        }

        binding.etWatchPkg.setText(prefs.watchPackageName)
        binding.etWatchFingerprint.setText(prefs.watchFingerprint)

        binding.btnCheckWearEngine.setOnClickListener {
            prefs.watchPackageName = binding.etWatchPkg.text?.toString().orEmpty()
            prefs.watchFingerprint = binding.etWatchFingerprint.text?.toString().orEmpty()
            wearEngine.requestPermissionAndCheckWatch()
        }

        appSha256 = computeAppSha256()
        binding.tvAppSha256.text = "SHA-256 APK (cho AppGallery / watch-app): $appSha256"
        binding.btnCopySha256.setOnClickListener {
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("App SHA-256", appSha256))
            Toast.makeText(this, "Đã copy SHA-256", Toast.LENGTH_SHORT).show()
        }
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    NavigationStateBus.isServiceConnected.collect { connected ->
                        binding.tvServiceBindStatus.text = if (connected) {
                            "Trạng thái dịch vụ: Đang lắng nghe trực tiếp"
                        } else {
                            "Trạng thái dịch vụ: Chưa kết nối (hãy bật quyền Đọc thông báo)"
                        }
                        binding.tvServiceBindStatus.setTextColor(
                            ContextCompat.getColor(
                                this@MainActivity,
                                if (connected) R.color.status_ok_fg else R.color.status_warn_fg
                            )
                        )
                    }
                }
                launch {
                    NavigationStateBus.diagnosticText.collect { diag ->
                        binding.tvDiagnostics.text = diag
                    }
                }
                launch {
                    NavigationStateBus.wearEngineStatus.collect { status ->
                        binding.tvWearEngineStatus.text = status
                    }
                }
                launch {
                    NavigationStateBus.isNavigating.collect { active ->
                        binding.tvNavLiveBadge.text = if (active) {
                            "Đang đồng bộ trực tiếp"
                        } else {
                            "Đang chờ Google Maps"
                        }
                    }
                }
                launch {
                    NavigationStateBus.currentInstruction.collect { instruction ->
                        if (instruction != null) {
                            binding.tvWatchArrow.text = instruction.direction.arrow
                            binding.tvWatchDistance.text = instruction.distanceText.ifBlank {
                                instruction.direction.labelVi
                            }
                            binding.tvWatchStreet.text = instruction.primaryText
                            binding.tvWatchEta.text = if (instruction.etaText.isNotBlank()) {
                                "⏱ ${instruction.etaText}"
                            } else {
                                "⏱ ${instruction.direction.labelVi}"
                            }
                        }
                    }
                }
                launch {
                    NavigationStateBus.logs.collect { entries ->
                        binding.tvLogs.text = if (entries.isEmpty()) {
                            "Chưa có thông báo nào được gửi."
                        } else {
                            entries.joinToString("\n\n") { entry ->
                                val tag = if (entry.isSimulated) "[THỬ]" else "[MAPS]"
                                "${entry.timeFormatted} $tag ${entry.title}\n${entry.body} (${entry.reason})"
                            }
                        }
                    }
                }
            }
        }
    }

    private fun refreshPermissionStatus() {
        val listenerEnabled = isNotificationListenerEnabled()
        binding.tvListenerStatus.text = if (listenerEnabled) {
            "Đã bật — sẵn sàng đọc Google Maps"
        } else {
            "Chưa bật — bấm Cấp quyền để kích hoạt"
        }
        binding.tvListenerStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (listenerEnabled) R.color.status_ok_fg else R.color.status_warn_fg
            )
        )
        binding.btnGrantListener.text = if (listenerEnabled) "Đã bật" else "Cấp quyền"

        val postGranted = dispatcher.hasPostPermission()
        binding.tvPostNotifStatus.text = if (postGranted) {
            "Đã bật — sẵn sàng đẩy sang đồng hồ"
        } else {
            "Chưa cấp quyền thông báo"
        }
        binding.tvPostNotifStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (postGranted) R.color.status_ok_fg else R.color.status_warn_fg
            )
        )
        binding.btnGrantPostNotif.text = if (postGranted) "Đã bật" else "Cho phép"

        val ignoringBattery = isIgnoringBatteryOptimizations()
        binding.tvBatteryStatus.text = if (ignoringBattery) {
            "Đã cho phép chạy nền không giới hạn"
        } else {
            "Khuyên dùng: tắt giới hạn pin để không mất dẫn đường"
        }
        binding.tvBatteryStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (ignoringBattery) R.color.status_ok_fg else R.color.text_secondary
            )
        )
    }

    private fun sendSingleTestAlert() {
        if (!dispatcher.hasPostPermission()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                postNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            return
        }

        val sample = NavigationInstruction(
            direction = ManeuverDirection.TURN_RIGHT,
            distanceText = "150 m",
            distanceMeters = 150,
            primaryText = "Rẽ phải vào Đ. Nguyễn Huệ",
            etaText = "8 phút (2,4 km) • 14:25",
            rawSummary = "150 m | Rẽ phải vào Đ. Nguyễn Huệ | 8 phút (2,4 km)",
            timestampMs = System.currentTimeMillis()
        )
        dispatchSimulated(sample, "Kiểm tra thủ công")
        Toast.makeText(this, "Đã gửi thông báo thử lên Watch Fit 4 Pro", Toast.LENGTH_SHORT).show()
    }

    private fun toggleRouteSimulation() {
        if (simulationJob?.isActive == true) {
            simulationJob?.cancel()
            simulationJob = null
            binding.btnTestRoute.text = "Mô phỏng lộ trình"
            return
        }

        if (!dispatcher.hasPostPermission()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                postNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            return
        }

        val steps = listOf(
            NavigationInstruction(
                direction = ManeuverDirection.STRAIGHT,
                distanceText = "500 m",
                distanceMeters = 500,
                primaryText = "Đi thẳng theo Đ. Lê Lợi",
                etaText = "10 phút (3,1 km)",
                rawSummary = "500 m | Đi thẳng Đ. Lê Lợi",
                timestampMs = System.currentTimeMillis()
            ),
            NavigationInstruction(
                direction = ManeuverDirection.TURN_RIGHT,
                distanceText = "150 m",
                distanceMeters = 150,
                primaryText = "Rẽ phải vào Đ. Pasteur",
                etaText = "8 phút (2,6 km)",
                rawSummary = "150 m | Rẽ phải Đ. Pasteur",
                timestampMs = System.currentTimeMillis()
            ),
            NavigationInstruction(
                direction = ManeuverDirection.ROUNDABOUT,
                distanceText = "200 m",
                distanceMeters = 200,
                primaryText = "Vào vòng xuyến, đi lối ra thứ 2",
                etaText = "5 phút (1,4 km)",
                rawSummary = "200 m | Vòng xuyến lối ra thứ 2",
                timestampMs = System.currentTimeMillis()
            ),
            NavigationInstruction(
                direction = ManeuverDirection.ARRIVE,
                distanceText = "40 m",
                distanceMeters = 40,
                primaryText = "Điểm đến ở bên phải của bạn",
                etaText = "1 phút (40 m)",
                rawSummary = "40 m | Điểm đến ở bên phải",
                timestampMs = System.currentTimeMillis()
            )
        )

        binding.btnTestRoute.text = "Dừng mô phỏng"
        simulationJob = lifecycleScope.launch {
            try {
                for ((index, step) in steps.withIndex()) {
                    dispatchSimulated(
                        step.copy(timestampMs = System.currentTimeMillis()),
                        "Mô phỏng bước ${index + 1}/${steps.size}"
                    )
                    if (index < steps.lastIndex) {
                        delay(3500L)
                    }
                }
            } finally {
                binding.btnTestRoute.text = "Mô phỏng lộ trình"
                NavigationStateBus.onNavigationStopped()
            }
        }
    }

    private fun dispatchSimulated(instruction: NavigationInstruction, reason: String) {
        NavigationStateBus.onNavigationUpdate(instruction)
        if (prefs.useWearEngineP2p) {
            wearEngine.sendInstruction(
                instruction = instruction,
                includeEta = prefs.includeEta,
                vibrate = prefs.wakeWatchPerAlert
            ) { p2pSuccess, statusMsg ->
                if (p2pSuccess) {
                    NavigationStateBus.appendLog(
                        title = instruction.formatWatchTitle(),
                        body = instruction.formatWatchBody(prefs.includeEta),
                        reason = "$reason • $statusMsg",
                        isSimulated = true
                    )
                } else if (prefs.alsoSendNotificationFallback) {
                    dispatchSimulatedNotification(instruction, reason)
                }
            }
        } else {
            dispatchSimulatedNotification(instruction, reason)
        }
    }

    private fun dispatchSimulatedNotification(instruction: NavigationInstruction, reason: String) {
        val dispatched = dispatcher.dispatch(
            instruction = instruction,
            includeEta = prefs.includeEta,
            wakeWatchPerAlert = prefs.wakeWatchPerAlert
        )
        if (dispatched != null) {
            NavigationStateBus.appendLog(
                title = dispatched.first,
                body = dispatched.second,
                reason = reason,
                isSimulated = true
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun computeAppSha256(): String {
        return runCatching {
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                info.signingInfo?.apkContentsSigners
            } else {
                val info = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                info.signatures
            }
            val cert = signatures?.firstOrNull()?.toByteArray() ?: return "N/A"
            val digest = MessageDigest.getInstance("SHA-256").digest(cert)
            digest.joinToString("") { "%02X".format(it) }
        }.getOrDefault("N/A")
    }

    private fun updateIntervalLabel(seconds: Int) {
        binding.tvIntervalLabel.text = "Chu kỳ tối thiểu giữa 2 lần báo: $seconds giây"
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val component = ComponentName(this, MapsNotificationListenerService::class.java)
        val enabledListeners = Settings.Secure.getString(
            contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        return enabledListeners.contains(component.flattenToString()) ||
            enabledListeners.contains(component.flattenToShortString())
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    private fun openBatteryOptimizationSettings() {
        val intent = if (!isIgnoringBatteryOptimizations()) {
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
        } else {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
        runCatching { startActivity(intent) }.onFailure {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun openAppNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        startActivity(intent)
    }

    private fun scanActiveGoogleMaps() {
        if (!isNotificationListenerEnabled()) {
            Toast.makeText(this, "Bạn cần bật quyền 'Đọc thông báo Google Maps' trước", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            return
        }
        runCatching {
            NotificationListenerService.requestRebind(
                ComponentName(this, MapsNotificationListenerService::class.java)
            )
        }
        val intent = Intent(MapsNotificationListenerService.ACTION_SCAN_ACTIVE_MAPS).apply {
            setPackage(packageName)
        }
        sendBroadcast(intent)
        Toast.makeText(this, "Đang quét thông báo Google Maps...", Toast.LENGTH_SHORT).show()
    }

    private fun openAppDetailsSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
        }
        startActivity(intent)
    }

    private fun openGoogleMaps() {
        val launchIntent = packageManager.getLaunchIntentForPackage(MapsNavigationParser.GOOGLE_MAPS_PACKAGE)
        if (launchIntent != null) {
            startActivity(launchIntent)
        } else {
            Toast.makeText(this, "Chưa tìm thấy Google Maps trên máy", Toast.LENGTH_SHORT).show()
        }
    }
}
