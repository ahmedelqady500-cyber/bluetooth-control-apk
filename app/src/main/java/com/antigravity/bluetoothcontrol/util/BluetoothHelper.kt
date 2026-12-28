package com.antigravity.bluetoothcontrol.util

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothCodecConfig
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.antigravity.bluetoothcontrol.R

object BluetoothHelper {

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }
    }

    fun hasAllPermissions(context: Context): Boolean {
        return requiredPermissions().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun getDeviceNameSafe(context: Context, device: BluetoothDevice): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            return device.address
        }
        return device.name?.takeIf { it.isNotBlank() } ?: "جهاز غير معروف"
    }

    @SuppressLint("MissingPermission")
    fun getDeviceCategoryAndIcon(device: BluetoothDevice): Pair<String, Int> {
        val btClass = device.bluetoothClass ?: return "جهاز بلوتوث" to R.drawable.ic_device
        return when (btClass.majorDeviceClass) {
            BluetoothClass.Device.Major.AUDIO_VIDEO -> {
                when (btClass.deviceClass) {
                    BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES,
                    BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET,
                    BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE -> "سماعة بلوتوث" to R.drawable.ic_headphones
                    BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER,
                    BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO,
                    BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> "مكبر صوت" to R.drawable.ic_speaker
                    BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO -> "نظام سيارة" to R.drawable.ic_speaker
                    else -> "جهاز صوتي" to R.drawable.ic_headphones
                }
            }
            BluetoothClass.Device.Major.WEARABLE -> "ساعة / جهاز قابل للارتداء" to R.drawable.ic_watch
            BluetoothClass.Device.Major.PERIPHERAL -> "ملحق (كيبورد / ماوس)" to R.drawable.ic_device
            BluetoothClass.Device.Major.COMPUTER -> "كمبيوتر" to R.drawable.ic_device
            BluetoothClass.Device.Major.PHONE -> "هاتف" to R.drawable.ic_device
            else -> "جهاز بلوتوث" to R.drawable.ic_device
        }
    }

    fun getBatteryLevel(device: BluetoothDevice): Int {
        return try {
            val method = device.javaClass.getMethod("getBatteryLevel")
            (method.invoke(device) as? Int) ?: -1
        } catch (_: Exception) {
            -1
        }
    }

    fun isDeviceConnectedReflect(device: BluetoothDevice): Boolean {
        return try {
            val method = device.javaClass.getMethod("isConnected")
            (method.invoke(device) as? Boolean) ?: false
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun getA2dpCodecSummary(a2dp: BluetoothA2dp?, device: BluetoothDevice?): String? {
        if (a2dp == null || device == null) return null
        return try {
            val getCodecStatus = a2dp.javaClass.getMethod("getCodecStatus", BluetoothDevice::class.java)
            val codecStatus = getCodecStatus.invoke(a2dp, device) ?: return null
            val getCodecConfig = codecStatus.javaClass.getMethod("getCodecConfig")
            val config = getCodecConfig.invoke(codecStatus) as? BluetoothCodecConfig ?: return null

            val codecName = when (config.codecType) {
                BluetoothCodecConfig.SOURCE_CODEC_TYPE_SBC -> "SBC"
                BluetoothCodecConfig.SOURCE_CODEC_TYPE_AAC -> "AAC"
                BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX -> "aptX"
                BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX_HD -> "aptX HD"
                BluetoothCodecConfig.SOURCE_CODEC_TYPE_LDAC -> "LDAC"
                else -> "قياسي"
            }
            val sampleRate = when (config.sampleRate) {
                BluetoothCodecConfig.SAMPLE_RATE_44100 -> "44.1 kHz"
                BluetoothCodecConfig.SAMPLE_RATE_48000 -> "48 kHz"
                BluetoothCodecConfig.SAMPLE_RATE_88200 -> "88.2 kHz"
                BluetoothCodecConfig.SAMPLE_RATE_96000 -> "96 kHz"
                else -> ""
            }
            if (sampleRate.isNotEmpty()) "$codecName • $sampleRate" else codecName
        } catch (_: Exception) {
            null
        }
    }

    fun connectA2dp(a2dp: BluetoothA2dp?, device: BluetoothDevice): Boolean {
        if (a2dp == null) return false
        return try {
            val method = a2dp.javaClass.getMethod("connect", BluetoothDevice::class.java)
            (method.invoke(a2dp, device) as? Boolean) ?: false
        } catch (_: Exception) {
            false
        }
    }

    fun disconnectA2dp(a2dp: BluetoothA2dp?, device: BluetoothDevice): Boolean {
        if (a2dp == null) return false
        return try {
            val method = a2dp.javaClass.getMethod("disconnect", BluetoothDevice::class.java)
            (method.invoke(a2dp, device) as? Boolean) ?: false
        } catch (_: Exception) {
            false
        }
    }
}
