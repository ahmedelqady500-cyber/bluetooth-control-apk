package com.antigravity.bluetoothcontrol.model

import android.bluetooth.BluetoothDevice

data class BtDeviceItem(
    val device: BluetoothDevice,
    val name: String,
    val address: String,
    val isConnected: Boolean = false,
    val isPaired: Boolean = false,
    val batteryLevel: Int = -1,
    val rssi: Int? = null,
    val deviceCategory: String = "جهاز بلوتوث",
    val codecSummary: String? = null
)
