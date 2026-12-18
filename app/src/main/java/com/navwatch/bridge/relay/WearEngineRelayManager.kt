package com.navwatch.bridge.relay

import android.content.Context
import com.huawei.wearengine.HiWear
import com.huawei.wearengine.auth.AuthCallback
import com.huawei.wearengine.auth.Permission
import com.huawei.wearengine.common.WearEngineErrorCode
import com.huawei.wearengine.device.Device
import com.huawei.wearengine.p2p.Message
import com.huawei.wearengine.p2p.P2pClient
import com.huawei.wearengine.p2p.PingCallback
import com.huawei.wearengine.p2p.SendCallback
import com.navwatch.bridge.data.BridgePreferences
import com.navwatch.bridge.data.NavigationStateBus
import com.navwatch.bridge.model.NavigationInstruction
import org.json.JSONObject
import java.nio.charset.StandardCharsets

/**
 * Direct Phone -> Huawei Watch Fit 4 Pro P2P relay using Huawei Wear Engine SDK.
 * Requires the companion HarmonyOS watch app (watch-app/) signed and installed
 * on Watch Fit 4 Pro, plus Wear Engine approval in AppGallery Connect.
 */
class WearEngineRelayManager(private val context: Context) {

    private val prefs = BridgePreferences(context)

    @Volatile
    private var cachedDevice: Device? = null

    fun requestPermissionAndCheckWatch() {
        runCatching {
            val authClient = HiWear.getAuthClient(context)
            authClient.checkPermission(Permission.DEVICE_MANAGER)
                .addOnSuccessListener { granted ->
                    if (granted) {
                        findConnectedDeviceAndPing()
                    } else {
                        authClient.requestPermission(object : AuthCallback {
                            override fun onOk(permissions: Array<out Permission>?) {
                                NavigationStateBus.onWearEngineStatus("Đã cấp quyền Wear Engine, đang tìm đồng hồ...")
                                findConnectedDeviceAndPing()
                            }

                            override fun onCancel() {
                                NavigationStateBus.onWearEngineStatus("Người dùng từ chối quyền Wear Engine.")
                            }
                        }, Permission.DEVICE_MANAGER)
                    }
                }
                .addOnFailureListener { err ->
                    NavigationStateBus.onWearEngineStatus("Lỗi kiểm tra Wear Engine: ${err.localizedMessage ?: err.javaClass.simpleName}")
                }
        }.onFailure { err ->
            NavigationStateBus.onWearEngineStatus("Không khởi tạo được Wear Engine (kiểm tra Huawei Health): ${err.localizedMessage}")
        }
    }

    fun findConnectedDeviceAndPing() {
        runCatching {
            val deviceClient = HiWear.getDeviceClient(context)
            deviceClient.bondedDevices
                .addOnSuccessListener { devices ->
                    val target = devices.firstOrNull { it.isConnected } ?: devices.firstOrNull()
                    if (target == null) {
                        cachedDevice = null
                        NavigationStateBus.onWearEngineStatus("Không tìm thấy đồng hồ Huawei đã ghép nối trong Huawei Health.")
                        return@addOnSuccessListener
                    }
                    cachedDevice = target
                    if (!target.isConnected) {
                        NavigationStateBus.onWearEngineStatus("Tìm thấy ${target.name} nhưng chưa kết nối Bluetooth.")
                        return@addOnSuccessListener
                    }
                    pingTargetDevice(target)
                }
                .addOnFailureListener { err ->
                    NavigationStateBus.onWearEngineStatus("Lỗi lấy danh sách đồng hồ: ${err.localizedMessage ?: err.javaClass.simpleName}")
                }
        }.onFailure { err ->
            NavigationStateBus.onWearEngineStatus("Lỗi DeviceClient: ${err.localizedMessage}")
        }
    }

    private fun pingTargetDevice(device: Device) {
        val p2pClient = configuredP2pClient()
        p2pClient.ping(device, object : PingCallback {
            override fun onPingResult(errCode: Int) {
                val msg = when (errCode) {
                    205 -> "Sẵn sàng! Đã kết nối Watch App trên ${device.name} (code 205)"
                    204 -> "Đã thấy ${device.name}, nhưng chưa cài Watch App (${prefs.watchPackageName}) hoặc sai chữ ký (code 204)"
                    else -> "Ping ${device.name}: code $errCode (${WearEngineErrorCode.getErrorMsgFromCode(errCode)})"
                }
                NavigationStateBus.onWearEngineStatus(msg)
            }
        }).addOnFailureListener { err ->
            NavigationStateBus.onWearEngineStatus("Ping thất bại: ${err.localizedMessage}")
        }
    }

    fun sendInstruction(
        instruction: NavigationInstruction,
        includeEta: Boolean,
        vibrate: Boolean,
        onCompleted: ((Boolean, String) -> Unit)? = null
    ) {
        if (!prefs.useWearEngineP2p) {
            onCompleted?.invoke(false, "Wear Engine P2P đang tắt")
            return
        }

        val device = cachedDevice
        if (device != null && device.isConnected) {
            dispatchToDevice(device, instruction, includeEta, vibrate, onCompleted)
            return
        }

        // Lazy-resolve bonded connected device if service started before UI check
        runCatching {
            HiWear.getDeviceClient(context).bondedDevices
                .addOnSuccessListener { devices ->
                    val target = devices.firstOrNull { it.isConnected }
                    if (target == null) {
                        onCompleted?.invoke(false, "Chưa thấy đồng hồ kết nối qua Wear Engine")
                        return@addOnSuccessListener
                    }
                    cachedDevice = target
                    dispatchToDevice(target, instruction, includeEta, vibrate, onCompleted)
                }
                .addOnFailureListener { err ->
                    onCompleted?.invoke(false, err.localizedMessage ?: "Wear Engine error")
                }
        }.onFailure { err ->
            onCompleted?.invoke(false, err.localizedMessage ?: "Wear Engine init error")
        }
    }

    fun sendStopSignal() {
        val device = cachedDevice ?: return
        if (!device.isConnected || !prefs.useWearEngineP2p) return

        val json = JSONObject().apply {
            put("active", false)
        }.toString()

        val message = Message.Builder()
            .setPayload(json.toByteArray(StandardCharsets.UTF_8))
            .build()

        runCatching {
            configuredP2pClient().send(device, message, object : SendCallback {
                override fun onSendResult(resultCode: Int) = Unit
                override fun onSendProgress(progress: Long) = Unit
            })
        }
    }

    private fun dispatchToDevice(
        device: Device,
        instruction: NavigationInstruction,
        includeEta: Boolean,
        vibrate: Boolean,
        onCompleted: ((Boolean, String) -> Unit)?
    ) {
        val payloadJson = JSONObject().apply {
            put("active", true)
            put("dir", instruction.direction.name)
            put("arrow", instruction.direction.arrow)
            put("label", instruction.direction.labelVi)
            put("dist", instruction.distanceText)
            put("street", instruction.primaryText)
            put("eta", if (includeEta) instruction.etaText else "")
            put("vib", vibrate)
        }.toString()

        val message = Message.Builder()
            .setPayload(payloadJson.toByteArray(StandardCharsets.UTF_8))
            .build()

        runCatching {
            configuredP2pClient().send(device, message, object : SendCallback {
                override fun onSendResult(resultCode: Int) {
                    if (resultCode == 207) {
                        NavigationStateBus.onWearEngineStatus("Đã truyền P2P tới ${device.name}: ${instruction.formatWatchTitle()}")
                        onCompleted?.invoke(true, "P2P OK (207)")
                    } else {
                        val errMsg = WearEngineErrorCode.getErrorMsgFromCode(resultCode)
                        NavigationStateBus.onWearEngineStatus("Gửi P2P lỗi $resultCode: $errMsg")
                        onCompleted?.invoke(false, "P2P $resultCode: $errMsg")
                    }
                }

                override fun onSendProgress(progress: Long) = Unit
            }).addOnFailureListener { err ->
                val msg = err.localizedMessage ?: "Send failed"
                NavigationStateBus.onWearEngineStatus("Lỗi gửi P2P: $msg")
                onCompleted?.invoke(false, msg)
            }
        }.onFailure { err ->
            onCompleted?.invoke(false, err.localizedMessage ?: "Send exception")
        }
    }

    private fun configuredP2pClient(): P2pClient {
        val client = HiWear.getP2pClient(context)
        client.setPeerPkgName(prefs.watchPackageName)
        if (prefs.watchFingerprint.isNotBlank()) {
            client.setPeerFingerPrint(prefs.watchFingerprint)
        }
        return client
    }
}
