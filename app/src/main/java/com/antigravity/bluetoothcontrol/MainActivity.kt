package com.antigravity.bluetoothcontrol

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.antigravity.bluetoothcontrol.databinding.ActivityMainBinding
import com.antigravity.bluetoothcontrol.ui.AudioFragment
import com.antigravity.bluetoothcontrol.ui.DevicesFragment
import com.antigravity.bluetoothcontrol.ui.ScanFragment
import com.antigravity.bluetoothcontrol.util.BluetoothHelper

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var btAdapter: BluetoothAdapter? = null

    private val devicesFragment = DevicesFragment()
    private val audioFragment = AudioFragment()
    private val scanFragment = ScanFragment()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        updatePermissionBanner()
        devicesFragment.refreshDevices()
    }

    private val btStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                updateBluetoothStatus()
                devicesFragment.refreshDevices()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val btManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        btAdapter = btManager?.adapter

        if (btAdapter == null) {
            Toast.makeText(this, getString(R.string.bt_not_supported), Toast.LENGTH_LONG).show()
        }

        binding.btnBtToggle.setOnClickListener {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }

        binding.btnGrantPermissions.setOnClickListener {
            permissionLauncher.launch(BluetoothHelper.requiredPermissions())
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_devices -> switchFragment(devicesFragment)
                R.id.nav_audio -> switchFragment(audioFragment)
                R.id.nav_scan -> switchFragment(scanFragment)
            }
            true
        }

        if (savedInstanceState == null) {
            switchFragment(devicesFragment)
        }

        if (!BluetoothHelper.hasAllPermissions(this)) {
            permissionLauncher.launch(BluetoothHelper.requiredPermissions())
        }
    }

    override fun onResume() {
        super.onResume()
        registerReceiver(btStateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        updateBluetoothStatus()
        updatePermissionBanner()
    }

    override fun onPause() {
        super.onPause()
        try {
            unregisterReceiver(btStateReceiver)
        } catch (_: Exception) {
        }
    }

    private fun switchFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }

    private fun updateBluetoothStatus() {
        val enabled = btAdapter?.isEnabled == true
        if (enabled) {
            binding.tvBtStatus.text = getString(R.string.bt_status_on)
            binding.tvBtStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_green))
        } else {
            binding.tvBtStatus.text = getString(R.string.bt_status_off)
            binding.tvBtStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_red))
        }
    }

    private fun updatePermissionBanner() {
        binding.permissionBanner.visibility =
            if (BluetoothHelper.hasAllPermissions(this)) View.GONE else View.VISIBLE
    }
}
