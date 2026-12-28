package com.antigravity.bluetoothcontrol.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.antigravity.bluetoothcontrol.adapter.BluetoothDeviceAdapter
import com.antigravity.bluetoothcontrol.databinding.FragmentDevicesBinding
import com.antigravity.bluetoothcontrol.model.BtDeviceItem
import com.antigravity.bluetoothcontrol.util.BluetoothHelper
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class DevicesFragment : Fragment() {

    private var _binding: FragmentDevicesBinding? = null
    private val binding get() = _binding!!

    private var btAdapter: BluetoothAdapter? = null
    private var a2dpProxy: BluetoothA2dp? = null

    private lateinit var connectedAdapter: BluetoothDeviceAdapter
    private lateinit var pairedAdapter: BluetoothDeviceAdapter

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshDevices()
        }
    }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            if (profile == BluetoothProfile.A2DP && proxy is BluetoothA2dp) {
                a2dpProxy = proxy
                refreshDevices()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.A2DP) {
                a2dpProxy = null
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDevicesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val btManager = requireContext().getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        btAdapter = btManager?.adapter

        connectedAdapter = BluetoothDeviceAdapter(
            isScanMode = false,
            onPrimaryClick = { item -> handleDeviceAction(item) },
            onSecondaryClick = { item -> showDeviceDetails(item) }
        )

        pairedAdapter = BluetoothDeviceAdapter(
            isScanMode = false,
            onPrimaryClick = { item -> handleDeviceAction(item) },
            onSecondaryClick = { item -> showDeviceDetails(item) }
        )

        binding.rvConnectedDevices.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = connectedAdapter
        }

        binding.rvPairedDevices.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = pairedAdapter
        }

        binding.btnRefreshDevices.setOnClickListener {
            refreshDevices()
            Toast.makeText(requireContext(), "تم تحديث قائمة الأجهزة", Toast.LENGTH_SHORT).show()
        }

        btAdapter?.getProfileProxy(requireContext(), profileListener, BluetoothProfile.A2DP)
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        requireContext().registerReceiver(btReceiver, filter)
        refreshDevices()
    }

    override fun onPause() {
        super.onPause()
        try {
            requireContext().unregisterReceiver(btReceiver)
        } catch (_: Exception) {
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        a2dpProxy?.let {
            btAdapter?.closeProfileProxy(BluetoothProfile.A2DP, it)
        }
        _binding = null
    }

    @SuppressLint("MissingPermission")
    fun refreshDevices() {
        val b = _binding ?: return
        val adapter = btAdapter ?: return
        val ctx = requireContext()

        if (!BluetoothHelper.hasAllPermissions(ctx) || !adapter.isEnabled) {
            connectedAdapter.submitList(emptyList())
            pairedAdapter.submitList(emptyList())
            b.tvEmptyConnected.visibility = View.VISIBLE
            b.tvEmptyPaired.visibility = View.VISIBLE
            b.tvActiveAudioInfo.text = "يرجى تفعيل البلوتوث ومنح الأذونات لعرض الأجهزة"
            return
        }

        val bonded = adapter.bondedDevices ?: emptySet()
        val a2dpConnected = try {
            a2dpProxy?.connectedDevices ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        val connectedList = mutableListOf<BtDeviceItem>()
        val pairedList = mutableListOf<BtDeviceItem>()

        for (device in bonded) {
            val isConnected = a2dpConnected.any { it.address == device.address } ||
                BluetoothHelper.isDeviceConnectedReflect(device)
            val name = BluetoothHelper.getDeviceNameSafe(ctx, device)
            val (category, _) = BluetoothHelper.getDeviceCategoryAndIcon(device)
            val battery = BluetoothHelper.getBatteryLevel(device)
            val codec = if (isConnected) BluetoothHelper.getA2dpCodecSummary(a2dpProxy, device) else null

            val item = BtDeviceItem(
                device = device,
                name = name,
                address = device.address,
                isConnected = isConnected,
                isPaired = true,
                batteryLevel = battery,
                deviceCategory = category,
                codecSummary = codec
            )

            if (isConnected) {
                connectedList.add(item)
            } else {
                pairedList.add(item)
            }
        }

        connectedAdapter.submitList(connectedList)
        pairedAdapter.submitList(pairedList)

        b.tvEmptyConnected.visibility = if (connectedList.isEmpty()) View.VISIBLE else View.GONE
        b.tvEmptyPaired.visibility = if (pairedList.isEmpty()) View.VISIBLE else View.GONE

        val activeA2dp = connectedList.firstOrNull()
        if (activeA2dp != null) {
            val codecText = activeA2dp.codecSummary ?: "A2DP قياسي"
            val batText = if (activeA2dp.batteryLevel in 0..100) " • البطارية: ${activeA2dp.batteryLevel}%" else ""
            b.tvActiveAudioInfo.text = "${activeA2dp.name}\nالترميز: $codecText$batText"
        } else {
            b.tvActiveAudioInfo.text = "لا توجد سماعة متصلة بالصوت حالياً"
        }
    }

    private fun handleDeviceAction(item: BtDeviceItem) {
        if (item.isConnected) {
            val disconnected = BluetoothHelper.disconnectA2dp(a2dpProxy, item.device)
            if (disconnected) {
                Toast.makeText(requireContext(), "جاري فصل ${item.name}...", Toast.LENGTH_SHORT).show()
            } else {
                startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
        } else {
            val connected = BluetoothHelper.connectA2dp(a2dpProxy, item.device)
            if (connected) {
                Toast.makeText(requireContext(), "جاري الاتصال بـ ${item.name}...", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    requireContext(),
                    "جاري فتح إعدادات البلوتوث لإتمام الاتصال",
                    Toast.LENGTH_SHORT
                ).show()
                startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun showDeviceDetails(item: BtDeviceItem) {
        val device = item.device
        val bondText = when (device.bondState) {
            BluetoothDevice.BOND_BONDED -> "مقترن"
            BluetoothDevice.BOND_BONDING -> "جاري الاقتران"
            else -> "غير مقترن"
        }
        val typeText = when (device.type) {
            BluetoothDevice.DEVICE_TYPE_CLASSIC -> "Classic (BR/EDR)"
            BluetoothDevice.DEVICE_TYPE_LE -> "Bluetooth Low Energy (BLE)"
            BluetoothDevice.DEVICE_TYPE_DUAL -> "مزدوج (Classic + BLE)"
            else -> "غير محدد"
        }
        val batteryText = if (item.batteryLevel in 0..100) "${item.batteryLevel}%" else "غير متاح"
        val codecText = item.codecSummary ?: "غير متصل بـ A2DP"

        val msg = buildString {
            append("الاسم: ${item.name}\n")
            append("العنوان (MAC): ${item.address}\n")
            append("التصنيف: ${item.deviceCategory}\n")
            append("نوع البلوتوث: $typeText\n")
            append("حالة الاقتران: $bondText\n")
            append("مستوى البطارية: $batteryText\n")
            append("ترميز الصوت: $codecText")
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("تفاصيل الجهاز")
            .setMessage(msg)
            .setPositiveButton("إغلاق", null)
            .setNeutralButton("إعدادات البلوتوث") { _, _ ->
                startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
            .show()
    }
}
