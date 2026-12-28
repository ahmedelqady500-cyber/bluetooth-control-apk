package com.antigravity.bluetoothcontrol.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.antigravity.bluetoothcontrol.R
import com.antigravity.bluetoothcontrol.databinding.ItemBluetoothDeviceBinding
import com.antigravity.bluetoothcontrol.model.BtDeviceItem
import com.antigravity.bluetoothcontrol.util.BluetoothHelper

class BluetoothDeviceAdapter(
    private val isScanMode: Boolean = false,
    private val onPrimaryClick: (BtDeviceItem) -> Unit,
    private val onSecondaryClick: (BtDeviceItem) -> Unit
) : RecyclerView.Adapter<BluetoothDeviceAdapter.DeviceViewHolder>() {

    private val items = mutableListOf<BtDeviceItem>()

    fun submitList(newItems: List<BtDeviceItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DeviceViewHolder {
        val binding = ItemBluetoothDeviceBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return DeviceViewHolder(binding)
    }

    override fun onBindViewHolder(holder: DeviceViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class DeviceViewHolder(
        private val binding: ItemBluetoothDeviceBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: BtDeviceItem) {
            val ctx = binding.root.context
            binding.tvDeviceName.text = item.name
            binding.tvDeviceInfo.text = "${item.deviceCategory} • ${item.address}"

            val (_, iconRes) = BluetoothHelper.getDeviceCategoryAndIcon(item.device)
            binding.ivDeviceIcon.setImageResource(iconRes)

            if (item.isConnected) {
                binding.tvStatusBadge.text = ctx.getString(R.string.status_connected)
                binding.tvStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.accent_green))
                binding.btnPrimaryAction.text = ctx.getString(R.string.btn_disconnect)
            } else if (item.isPaired) {
                binding.tvStatusBadge.text = ctx.getString(R.string.status_paired)
                binding.tvStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.primary_cyan))
                binding.btnPrimaryAction.text = ctx.getString(R.string.btn_connect)
            } else {
                binding.tvStatusBadge.text = ctx.getString(R.string.status_available)
                binding.tvStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.accent_amber))
                binding.btnPrimaryAction.text = ctx.getString(R.string.btn_pair)
            }

            if (item.batteryLevel in 0..100) {
                binding.tvBattery.text = ctx.getString(R.string.battery_level, item.batteryLevel)
                binding.tvBattery.setTextColor(
                    ContextCompat.getColor(
                        ctx,
                        if (item.batteryLevel <= 20) R.color.accent_red else R.color.primary_cyan
                    )
                )
            } else if (item.codecSummary != null) {
                binding.tvBattery.text = "الترميز: ${item.codecSummary}"
                binding.tvBattery.setTextColor(ContextCompat.getColor(ctx, R.color.primary_cyan))
            } else {
                binding.tvBattery.text = if (isScanMode) "جهاز قريب مكتشف" else ctx.getString(R.string.battery_unknown)
                binding.tvBattery.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
            }

            if (item.rssi != null) {
                binding.tvRssi.visibility = View.VISIBLE
                binding.tvRssi.text = "${item.rssi} dBm"
            } else {
                binding.tvRssi.visibility = View.GONE
            }

            binding.btnSecondaryAction.text = if (isScanMode) {
                ctx.getString(R.string.btn_read_gatt)
            } else {
                ctx.getString(R.string.btn_details)
            }

            binding.btnPrimaryAction.setOnClickListener { onPrimaryClick(item) }
            binding.btnSecondaryAction.setOnClickListener { onSecondaryClick(item) }
        }
    }
}
