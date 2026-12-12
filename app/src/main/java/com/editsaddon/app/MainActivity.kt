package com.editsaddon.app

import android.content.ClipData
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.editsaddon.app.databinding.ActivityMainBinding
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var selectedUri: Uri? = null
    private var exportedVideoUri: Uri? = null
    private var exportedPngUri: Uri? = null
    private var exportedSfxUri: Uri? = null
    private var mediaPlayer: MediaPlayer? = null
    private val editsPackageName = "com.instagram.edits"

    private val hookPresets = listOf(
        "Breaking News Red Banner (Top)",
        "Yellow Highlight Card (Center-Top)",
        "Dark Cinema Box + White Bold",
        "Sports Match Flash Badge",
        "Lightning Strike Hook (هوك البرق)",
        "Camera Flash Strobe Hook (هوك الفلاش)"
    )

    private val hookSfxPresets = listOf(
        "No Sound Effect",
        "Train Horn Blast (صوت القطر)",
        "Lightning Thunder Crack (صوت البرق والرعد)",
        "Camera Flash Pop + Whoosh (صوت الفلاش)",
        "Viral Bass Drop Boom"
    )

    private val pickMediaLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedUri = uri
            exportedVideoUri = null
            binding.tvStatus.text = "Selected video ready: $uri"
        } else {
            binding.tvStatus.text = "No video selected."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupHookControls()
        handleIncomingShare(intent)

        binding.btnPickMedia.setOnClickListener {
            pickMediaLauncher.launch("video/*")
        }

        binding.btnPreviewSfx.setOnClickListener {
            val sfxIndex = binding.spinnerHookSfx.selectedItemPosition
            if (sfxIndex == 0) {
                Toast.makeText(this, "Choose a sound effect first.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            previewHookSfx(sfxIndex)
        }

        binding.btnRenderHook.setOnClickListener {
            val uri = selectedUri
            if (uri == null) {
                Toast.makeText(this, "Please select a video first.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val hookText = binding.etHookText.text?.toString()?.trim().orEmpty()
            if (hookText.isEmpty()) {
                Toast.makeText(this, "Enter hook text first.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val durationSec = binding.sliderHookDuration.value
            val styleIndex = binding.spinnerHookStyle.selectedItemPosition
            val sfxIndex = binding.spinnerHookSfx.selectedItemPosition
            prepareVideoWithHook(uri, hookText, durationSec, styleIndex, sfxIndex)
        }

        binding.btnOpenEdits.setOnClickListener {
            val uriToSend = exportedVideoUri ?: selectedUri
            if (uriToSend != null) {
                shareSingleUriToEdits(uriToSend, "video/mp4", "Send Video to Edits")
            } else {
                openEditsApp()
            }
        }

        binding.btnShareSfxAudio.setOnClickListener {
            val assets = ArrayList<Uri>()
            exportedPngUri?.let { assets.add(it) }
            exportedSfxUri?.let { assets.add(it) }

            if (assets.isEmpty()) {
                Toast.makeText(this, "Generate hook first to export PNG & SFX files.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (assets.size == 1) {
                val mime = if (exportedSfxUri != null) "audio/wav" else "image/png"
                shareSingleUriToEdits(assets[0], mime, "Send Hook Asset to Edits")
            } else {
                shareMultipleAssetsToEdits(assets)
            }
        }
    }

    private fun setupHookControls() {
        val styleAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, hookPresets)
        binding.spinnerHookStyle.adapter = styleAdapter
        binding.spinnerHookStyle.setSelection(4)

        val sfxAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, hookSfxPresets)
        binding.spinnerHookSfx.adapter = sfxAdapter
        binding.spinnerHookSfx.setSelection(1)

        binding.sliderHookDuration.addOnChangeListener { _, value, _ ->
            binding.tvDurationLabel.text = String.format(Locale.US, "Hook Duration: %.1f seconds", value)
        }
    }

    private fun previewHookSfx(sfxIndex: Int) {
        try {
            mediaPlayer?.release()
            val previewDir = File(cacheDir, "hook_exports").apply { mkdirs() }
            val previewFile = File(previewDir, "preview_sfx_$sfxIndex.wav")
            HookSoundGenerator.generateHookSfxWav(previewFile, sfxIndex)

            mediaPlayer = MediaPlayer().apply {
                setDataSource(previewFile.absolutePath)
                prepare()
                start()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Audio preview error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleIncomingShare(incomingIntent: Intent?) {
        if (incomingIntent?.action == Intent.ACTION_SEND) {
            val sharedUri: Uri? = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                incomingIntent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                incomingIntent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (sharedUri != null) {
                selectedUri = sharedUri
                binding.tvStatus.text = "Received shared video: $sharedUri"
            }
        }
    }

    private fun prepareVideoWithHook(
        sourceUri: Uri,
        hookText: String,
        durationSec: Float,
        styleIndex: Int,
        sfxIndex: Int
    ) {
        binding.tvStatus.text = "Generating Hook PNG + SFX Audio + Video..."
        binding.btnRenderHook.isEnabled = false

        Thread {
            try {
                val outDir = File(cacheDir, "hook_exports").apply { mkdirs() }
                val stamp = System.currentTimeMillis()
                val outVideoFile = File(outDir, "hooked_$stamp.mp4")
                val hookCardFile = File(outDir, "hook_banner_$stamp.png")
                val hookSfxFile = File(outDir, "hook_sfx_$stamp.wav")

                HookOverlayGenerator.saveHookBannerPng(
                    outputFile = hookCardFile,
                    text = hookText,
                    styleIndex = styleIndex
                )

                val hasSfx = HookSoundGenerator.generateHookSfxWav(hookSfxFile, sfxIndex)

                remuxVideoToCache(sourceUri, outVideoFile)

                val videoUri = FileProvider.getUriForFile(
                    this,
                    "${packageName}.fileprovider",
                    outVideoFile
                )
                val pngUri = FileProvider.getUriForFile(
                    this,
                    "${packageName}.fileprovider",
                    hookCardFile
                )
                val sfxUri = if (hasSfx) {
                    FileProvider.getUriForFile(
                        this,
                        "${packageName}.fileprovider",
                        hookSfxFile
                    )
                } else null

                runOnUiThread {
                    exportedVideoUri = videoUri
                    exportedPngUri = pngUri
                    exportedSfxUri = sfxUri
                    binding.btnRenderHook.isEnabled = true
                    val sfxNote = if (hasSfx) " + SFX (${hookSfxFile.name})" else ""
                    binding.tvStatus.text = String.format(
                        Locale.US,
                        "Ready (%.1fs): Video + PNG%s",
                        durationSec,
                        sfxNote
                    )
                    Toast.makeText(
                        this,
                        "Hook & SFX generated! Use buttons 3 & 4 to send to Edits.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    binding.btnRenderHook.isEnabled = true
                    binding.tvStatus.text = "Error: ${e.message}"
                }
            }
        }.start()
    }

    private fun remuxVideoToCache(sourceUri: Uri, destinationFile: File) {
        val extractor = MediaExtractor()
        val pfd = contentResolver.openFileDescriptor(sourceUri, "r")
            ?: throw IllegalStateException("Cannot open source video")

        pfd.use { descriptor ->
            extractor.setDataSource(descriptor.fileDescriptor)
            val muxer = MediaMuxer(destinationFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val trackIndexMap = HashMap<Int, Int>()
            var maxBufferSize = 1024 * 1024

            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    val dstTrack = muxer.addTrack(format)
                    trackIndexMap[i] = dstTrack
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        val size = format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                        if (size > maxBufferSize) maxBufferSize = size
                    }
                }
            }

            muxer.start()
            val buffer = ByteBuffer.allocate(maxBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                val srcTrack = extractor.sampleTrackIndex
                val dstTrack = trackIndexMap[srcTrack]
                if (dstTrack != null) {
                    bufferInfo.offset = 0
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = extractor.sampleTime
                    bufferInfo.flags = extractor.sampleFlags
                    muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                }
                extractor.advance()
            }

            muxer.stop()
            muxer.release()
            extractor.release()
        }
    }

    private fun shareSingleUriToEdits(uri: Uri, mimeType: String, chooserTitle: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("Edits Asset", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            setPackage(editsPackageName)
        }
        try {
            startActivity(shareIntent)
        } catch (_: Exception) {
            val fallbackIntent = Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newRawUri("Edits Asset", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
                chooserTitle
            )
            startActivity(fallbackIntent)
        }
    }

    private fun shareMultipleAssetsToEdits(uris: ArrayList<Uri>) {
        val clip = ClipData.newRawUri("Edits Assets", uris[0]).apply {
            for (i in 1 until uris.size) {
                addItem(ClipData.Item(uris[i]))
            }
        }
        val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            setPackage(editsPackageName)
        }
        try {
            startActivity(shareIntent)
        } catch (_: Exception) {
            val fallbackIntent = Intent.createChooser(
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "*/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    clipData = clip
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
                "Share Hook Overlay & SFX to Edits"
            )
            startActivity(fallbackIntent)
        }
    }

    private fun openEditsApp() {
        val launchIntent = packageManager.getLaunchIntentForPackage(editsPackageName)
        if (launchIntent != null) {
            startActivity(launchIntent)
        } else {
            Toast.makeText(this, "Edits app not found on device.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mediaPlayer?.release()
        mediaPlayer = null
    }
}
