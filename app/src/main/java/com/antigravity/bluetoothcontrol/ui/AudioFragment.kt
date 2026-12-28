package com.antigravity.bluetoothcontrol.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.antigravity.bluetoothcontrol.R
import com.antigravity.bluetoothcontrol.databinding.FragmentAudioBinding
import kotlin.concurrent.thread
import kotlin.math.sin

class AudioFragment : Fragment() {

    private var _binding: FragmentAudioBinding? = null
    private val binding get() = _binding!!

    private lateinit var audioManager: AudioManager
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private val bandSeekBars = mutableListOf<SeekBar>()
    private var minEqLevel: Short = -1500
    private var maxEqLevel: Short = 1500

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAudioBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        audioManager = requireContext().getSystemService(Context.AUDIO_SERVICE) as AudioManager

        setupVolumeControls()
        setupAudioEffects()
        setupRoutingControls()
        setupSoundTests()
    }

    private fun setupVolumeControls() {
        val maxMedia = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val curMedia = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        binding.seekMediaVolume.max = maxMedia
        binding.seekMediaVolume.progress = curMedia
        binding.tvMediaVolLabel.text = "${getString(R.string.media_volume)} ($curMedia/$maxMedia)"

        binding.seekMediaVolume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0)
                    binding.tvMediaVolLabel.text = "${getString(R.string.media_volume)} ($progress/$maxMedia)"
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        val maxCall = audioManager.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)
        val curCall = audioManager.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
        binding.seekCallVolume.max = maxCall
        binding.seekCallVolume.progress = curCall
        binding.tvCallVolLabel.text = "${getString(R.string.call_volume)} ($curCall/$maxCall)"

        binding.seekCallVolume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    audioManager.setStreamVolume(AudioManager.STREAM_VOICE_CALL, progress, 0)
                    binding.tvCallVolLabel.text = "${getString(R.string.call_volume)} ($progress/$maxCall)"
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun setupAudioEffects() {
        try {
            equalizer = Equalizer(0, 0).apply { enabled = false }
            val eq = equalizer!!
            val range = eq.bandLevelRange
            minEqLevel = range[0]
            maxEqLevel = range[1]

            // Presets
            val presets = (0 until eq.numberOfPresets).map { eq.getPresetName(it.toShort()) }
            val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, presets)
            binding.spinnerPresets.adapter = adapter
            binding.spinnerPresets.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    try {
                        eq.usePreset(pos.toShort())
                        updateBandSeekBars()
                    } catch (_: Exception) {}
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }

            // Dynamic EQ Bands
            binding.eqBandsContainer.removeAllViews()
            bandSeekBars.clear()
            val numBands = eq.numberOfBands
            for (i in 0 until numBands) {
                val band = i.toShort()
                val freqHz = eq.getCenterFreq(band) / 1000
                val freqLabel = if (freqHz >= 1000) "${freqHz / 1000} kHz" else "$freqHz Hz"

                val row = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setPadding(0, 6, 0, 6)
                }

                val tvFreq = TextView(requireContext()).apply {
                    text = freqLabel
                    setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
                    textSize = 12f
                    layoutParams = LinearLayout.LayoutParams(150, LinearLayout.LayoutParams.WRAP_CONTENT)
                }

                val seek = SeekBar(requireContext()).apply {
                    max = maxEqLevel - minEqLevel
                    progress = eq.getBandLevel(band) - minEqLevel
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                            if (fromUser) {
                                try {
                                    eq.setBandLevel(band, (p + minEqLevel).toShort())
                                } catch (_: Exception) {}
                            }
                        }
                        override fun onStartTrackingTouch(sb: SeekBar?) {}
                        override fun onStopTrackingTouch(sb: SeekBar?) {}
                    })
                }

                bandSeekBars.add(seek)
                row.addView(tvFreq)
                row.addView(seek)
                binding.eqBandsContainer.addView(row)
            }

            binding.switchEq.setOnCheckedChangeListener { _, isChecked ->
                try {
                    eq.enabled = isChecked
                    bassBoost?.enabled = isChecked
                    virtualizer?.enabled = isChecked
                    loudnessEnhancer?.enabled = isChecked
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {
            binding.switchEq.isEnabled = false
            val tvErr = TextView(requireContext()).apply {
                text = "المعادل العام غير مدعوم على هذا النظام"
                setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_amber))
                textSize = 12f
            }
            binding.eqBandsContainer.addView(tvErr)
        }

        // Bass Boost
        try {
            bassBoost = BassBoost(0, 0).apply { enabled = false }
            binding.seekBassBoost.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) {
                        try {
                            bassBoost?.setStrength(p.toShort())
                        } catch (_: Exception) {}
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        } catch (_: Exception) {
            binding.seekBassBoost.isEnabled = false
        }

        // Virtualizer
        try {
            virtualizer = Virtualizer(0, 0).apply { enabled = false }
            binding.seekVirtualizer.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) {
                        try {
                            virtualizer?.setStrength(p.toShort())
                        } catch (_: Exception) {}
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        } catch (_: Exception) {
            binding.seekVirtualizer.isEnabled = false
        }

        // Loudness Enhancer
        try {
            loudnessEnhancer = LoudnessEnhancer(0).apply { enabled = false }
            binding.seekLoudness.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) {
                        try {
                            loudnessEnhancer?.setTargetGain(p)
                        } catch (_: Exception) {}
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        } catch (_: Exception) {
            binding.seekLoudness.isEnabled = false
        }
    }

    private fun updateBandSeekBars() {
        val eq = equalizer ?: return
        for (i in bandSeekBars.indices) {
            try {
                bandSeekBars[i].progress = eq.getBandLevel(i.toShort()) - minEqLevel
            } catch (_: Exception) {}
        }
    }

    private fun setupRoutingControls() {
        binding.switchSpeakerphone.isChecked = audioManager.isSpeakerphoneOn
        binding.switchSpeakerphone.setOnCheckedChangeListener { _, isChecked ->
            audioManager.isSpeakerphoneOn = isChecked
        }

        binding.switchBtSco.isChecked = audioManager.isBluetoothScoOn
        binding.switchBtSco.setOnCheckedChangeListener { _, isChecked ->
            try {
                if (isChecked) {
                    audioManager.startBluetoothSco()
                    audioManager.isBluetoothScoOn = true
                } else {
                    audioManager.stopBluetoothSco()
                    audioManager.isBluetoothScoOn = false
                }
            } catch (_: Exception) {
                Toast.makeText(requireContext(), "تعذر تبديل ميكروفون البلوتوث", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupSoundTests() {
        binding.btnTestLeft.setOnClickListener { playTestTone(left = true, right = false) }
        binding.btnTestRight.setOnClickListener { playTestTone(left = false, right = true) }
        binding.btnTestBoth.setOnClickListener { playTestTone(left = true, right = true) }
    }

    private fun playTestTone(left: Boolean, right: Boolean) {
        thread {
            try {
                val sampleRate = 44100
                val durationMs = 700
                val numSamples = (sampleRate * durationMs) / 1000
                val buffer = ShortArray(numSamples * 2) // Stereo
                val freq = if (left && !right) 440.0 else if (right && !left) 587.33 else 523.25

                for (i in 0 until numSamples) {
                    val envelope = if (i < 1000) i / 1000.0 else if (i > numSamples - 1000) (numSamples - i) / 1000.0 else 1.0
                    val sample = (sin(2.0 * Math.PI * i * freq / sampleRate) * Short.MAX_VALUE * 0.45 * envelope).toInt().toShort()
                    buffer[i * 2] = if (left) sample else 0
                    buffer[i * 2 + 1] = if (right) sample else 0
                }

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(buffer.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(buffer, 0, buffer.size)
                track.play()
                Thread.sleep(durationMs.toLong() + 100)
                track.release()
            } catch (_: Exception) {
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        equalizer?.release()
        bassBoost?.release()
        virtualizer?.release()
        loudnessEnhancer?.release()
        _binding = null
    }
}
