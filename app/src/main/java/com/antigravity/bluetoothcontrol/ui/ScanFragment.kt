package com.antigravity.bluetoothcontrol.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.antigravity.bluetoothcontrol.R
import com.antigravity.bluetoothcontrol.adapter.BluetoothDeviceAdapter
import com.antigravity.bluetoothcontrol.databinding.FragmentScanBinding
import com.antigravity.bluetoothcontrol.model.BtDeviceItem
import com.antigravity.bluetoothcontrol.util.BluetoothHelper
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.UUID

class ScanFragment : Fragment() {

    private var _binding: FragmentScanBinding? = null
    private val binding get() = _binding!!

    private var btAdapter: BluetoothAdapter? = null
    private var bleScanner: BluetoothLeScanner? = null
    private var isScanning = false
    private var activeGatt: BluetoothGatt? = null

    private val discoveredMap = LinkedHashMap<String, BtDeviceItem>()
    private lateinit var scanAdapter: BluetoothDeviceAdapter

    private val BATTERY_SERVICE_UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
    private val BATTERY_LEVEL_CHAR_UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

    private val classicReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                    if (device != null) {
                        addOrUpdateDevice(device, if (rssi != Short.MIN_VALUE.toInt()) rssi else null)
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    if (isScanning) {
                        stopScan()
                    }
                }
            }
        }
    }

    private val bleCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            result ?: return
            addOrUpdateDevice(result.device, result.rssi)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentScanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val btManager = requireContext().getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        btAdapter = btManager?.adapter
        bleScanner = btAdapter?.bluetoothLeScanner

        scanAdapter = BluetoothDeviceAdapter(
            isScanMode = true,
            onPrimaryClick = { item -> pairOrConnectDevice(item) },
            onSecondaryClick = { item -> inspectBleGatt(item) }
        )

        binding.rvNearbyDevices.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = scanAdapter
        }

        binding.btnScanToggle.setOnClickListener {
            if (isScanning) stopScan() else startScan()
        }
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        requireContext().registerReceiver(classicReceiver, filter)
    }

    override fun onPause() {
        super.onPause()
        stopScan()
        try {
            requireContext().unregisterReceiver(classicReceiver)
        } catch (_: Exception) {
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        activeGatt?.close()
        activeGatt = null
        _binding = null
    }

    @SuppressLint("MissingPermission")
    private fun startScan() {
        val ctx = requireContext()
        val adapter = btAdapter
        if (adapter == null || !adapter.isEnabled) {
            Toast.makeText(ctx, "يرجى تفعيل البلوتوث أولاً", Toast.LENGTH_SHORT).show()
            return
        }
        if (!BluetoothHelper.hasAllPermissions(ctx)) {
            Toast.makeText(ctx, "يرجى منح أذونات البلوتوث والموقع أولاً", Toast.LENGTH_SHORT).show()
            return
        }

        discoveredMap.clear()
        scanAdapter.submitList(emptyList())

        isScanning = true
        binding.btnScanToggle.text = getString(R.string.btn_stop_scan)
        binding.progressScan.visibility = View.VISIBLE
        binding.tvScanStatus.text = getString(R.string.scanning_status)

        if (adapter.isDiscovering) adapter.cancelDiscovery()
        adapter.startDiscovery()

        try {
            bleScanner = adapter.bluetoothLeScanner
            bleScanner?.startScan(bleCallback)
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopScan() {
        if (!isScanning) return
        isScanning = false
        _binding?.let { b ->
            b.btnScanToggle.text = getString(R.string.btn_start_scan)
            b.progressScan.visibility = View.GONE
            b.tvScanStatus.text = if (discoveredMap.isEmpty()) {
                getString(R.string.no_nearby_devices)
            } else {
                "تم العثور على ${discoveredMap.size} جهاز"
            }
        }
        try {
            if (BluetoothHelper.hasAllPermissions(requireContext())) {
                btAdapter?.cancelDiscovery()
                bleScanner?.stopScan(bleCallback)
            }
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun addOrUpdateDevice(device: BluetoothDevice, rssi: Int?) {
        val ctx = context ?: return
        val name = BluetoothHelper.getDeviceNameSafe(ctx, device)
        val (category, _) = BluetoothHelper.getDeviceCategoryAndIcon(device)
        val isPaired = device.bondState == BluetoothDevice.BOND_BONDED
        val battery = BluetoothHelper.getBatteryLevel(device)

        val item = BtDeviceItem(
            device = device,
            name = name,
            address = device.address,
            isConnected = false,
            isPaired = isPaired,
            batteryLevel = battery,
            rssi = rssi,
            deviceCategory = category
        )
        discoveredMap[device.address] = item
        activity?.runOnUiThread {
            if (_binding != null) {
                scanAdapter.submitList(discoveredMap.values.toList())
                binding.tvScanStatus.text = "الأجهزة المكتشفة: ${discoveredMap.size}"
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun pairOrConnectDevice(item: BtDeviceItem) {
        stopScan()
        if (item.device.bondState == BluetoothDevice.BOND_NONE) {
            val started = item.device.createBond()
            Toast.makeText(
                requireContext(),
                if (started) "جاري طلب الاقتران مع ${item.name}..." else "تعذر بدء الاقتران",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            Toast.makeText(requireContext(), "${item.name} مقترن بالفعل", Toast.LENGTH_SHORT).show()
        }
    }

    @SuppressLint("MissingPermission")
    private fun inspectBleGatt(item: BtDeviceItem) {
        stopScan()
        activeGatt?.close()
        Toast.makeText(requireContext(), "جاري فحص خدمات BLE لـ ${item.name}...", Toast.LENGTH_SHORT).show()

        activeGatt = item.device.connectGatt(requireContext(), false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    gatt.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    gatt.close()
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                val batteryChar = gatt.getService(BATTERY_SERVICE_UUID)
                    ?.getCharacteristic(BATTERY_LEVEL_CHAR_UUID)
                if (batteryChar != null) {
                    gatt.readCharacteristic(batteryChar)
                } else {
                    showGattDialog(item.name, gatt, null)
                }
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                val batteryVal = if (characteristic.uuid == BATTERY_LEVEL_CHAR_UUID && status == BluetoothGatt.GATT_SUCCESS) {
                    characteristic.value?.firstOrNull()?.toInt()?.and(0xFF)
                } else null
                showGattDialog(item.name, gatt, batteryVal)
            }
        })
    }

    @SuppressLint("MissingPermission")
    private fun showGattDialog(deviceName: String, gatt: BluetoothGatt, batteryPercent: Int?) {
        val servicesSummary = gatt.services.joinToString("\n") { service ->
            "• ${service.uuid.toString().substring(0, 8)}... (${service.characteristics.size} خصائص)"
        }
        activity?.runOnUiThread {
            if (!isAdded) return@runOnUiThread
            val msg = buildString {
                if (batteryPercent != null) {
                    append("نسبة البطارية (GATT): $batteryPercent%\n\n")
                }
                append("الخدمات المكتشفة (${gatt.services.size}):\n")
                append(servicesSummary.ifEmpty { "لا توجد خدمات ظاهرة" })
            }
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("فحص BLE: $deviceName")
                .setMessage(msg)
                .setPositiveButton("حسناً") { _, _ -> gatt.disconnect() }
                .show()
        }
    }
}
