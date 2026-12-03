package com.example.queueless.ui.mahasiswa

import android.content.ContentValues
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.queueless.R
import com.example.queueless.databinding.FragmentMyQueueBinding
import com.example.queueless.utils.QrCodeHelper
import com.example.queueless.viewmodel.MahasiswaViewModel
import com.google.android.material.snackbar.Snackbar

class MyQueueFragment : Fragment() {

    private var _binding: FragmentMyQueueBinding? = null
    private val binding get() = _binding!!
    private val viewModel: MahasiswaViewModel by activityViewModels()
    private var currentQrBitmap: Bitmap? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMyQueueBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnDownloadMyQr.setOnClickListener { saveQrTicketToGallery() }
        binding.btnCancelMyQueue.setOnClickListener { confirmCancelQueue() }
        observeViewModel()
    }

    private fun observeViewModel() {
        viewModel.activeQueue.observe(viewLifecycleOwner) { queue ->
            if (queue == null) {
                currentQrBitmap = null
                binding.layoutEmptyMyQueue.visibility = View.VISIBLE
                binding.layoutActiveQueueCard.visibility = View.GONE
            } else {
                binding.layoutEmptyMyQueue.visibility = View.GONE
                binding.layoutActiveQueueCard.visibility = View.VISIBLE

                binding.tvMyQueueServiceName.text = queue.namaLayanan
                binding.tvMyQueueNumber.text = queue.nomorAntrean
                binding.tvMyQueueStatus.text =
                    getString(R.string.label_status_antrean_saya, queue.status)

                val qrPayload =
                    "QUEUELESS|${queue.id}|${queue.nomorAntrean}|${queue.nimMahasiswa}|${queue.tanggal}"
                val qrBitmap = QrCodeHelper.generateQrCode(qrPayload, 512)
                currentQrBitmap = qrBitmap
                binding.ivMyQueueQrCode.setImageBitmap(qrBitmap)

                val ctx = requireContext()
                when (queue.status) {
                    "Dipanggil" -> {
                        binding.cardYourTurnBanner.visibility = View.VISIBLE
                        binding.cardYourTurnBanner.setCardBackgroundColor(
                            ContextCompat.getColor(ctx, R.color.status_called)
                        )
                        binding.tvYourTurnBannerText.text = getString(R.string.label_your_turn)
                        binding.btnCancelMyQueue.visibility = View.GONE
                        binding.tvMyQueueStatus.setTextColor(
                            ContextCompat.getColor(ctx, R.color.status_called)
                        )
                        binding.tvMyQueueStatus.backgroundTintList =
                            ColorStateList.valueOf(
                                ContextCompat.getColor(ctx, R.color.status_called_bg)
                            )
                    }

                    "Dilayani" -> {
                        binding.cardYourTurnBanner.visibility = View.VISIBLE
                        binding.cardYourTurnBanner.setCardBackgroundColor(
                            ContextCompat.getColor(ctx, R.color.secondary_teal)
                        )
                        binding.tvYourTurnBannerText.text =
                            getString(R.string.label_being_served_banner)
                        binding.btnCancelMyQueue.visibility = View.GONE
                        binding.tvMyQueueStatus.setTextColor(
                            ContextCompat.getColor(ctx, R.color.primary_blue)
                        )
                        binding.tvMyQueueStatus.backgroundTintList =
                            ColorStateList.valueOf(
                                ContextCompat.getColor(ctx, R.color.icon_bg_settings)
                            )
                    }

                    else -> {
                        binding.cardYourTurnBanner.visibility = View.GONE
                        binding.btnCancelMyQueue.visibility = View.VISIBLE
                        binding.tvMyQueueStatus.setTextColor(
                            ContextCompat.getColor(ctx, R.color.status_waiting)
                        )
                        binding.tvMyQueueStatus.backgroundTintList =
                            ColorStateList.valueOf(
                                ContextCompat.getColor(ctx, R.color.status_waiting_bg)
                            )
                    }
                }
            }
        }

        viewModel.currentlyServingNumber.observe(viewLifecycleOwner) { serving ->
            val cleanServing = serving?.trim().orEmpty()
            if (cleanServing.isEmpty() || cleanServing == "-") {
                binding.tvNowServingValue.text = getString(R.string.label_now_serving_none)
                binding.tvNowServingValue.textSize = 14f
            } else {
                binding.tvNowServingValue.text = cleanServing
                binding.tvNowServingValue.textSize = 18f
            }
        }

        viewModel.queuesAheadCount.observe(viewLifecycleOwner) { ahead ->
            binding.tvQueuesAhead.text = getString(R.string.label_queues_ahead, ahead)
        }

        viewModel.estimatedWaitMinutes.observe(viewLifecycleOwner) { minutes ->
            binding.tvEstWaitMinutes.text = getString(R.string.label_est_wait, minutes)
        }
    }

    private fun saveQrTicketToGallery() {
        val rawBitmap = currentQrBitmap ?: return
        val queueNumber = viewModel.activeQueue.value?.nomorAntrean ?: "Tiket"
        val exportBitmap = addWhiteQuietZone(rawBitmap, 40)

        try {
            val resolver = requireContext().contentResolver
            val fileName = "QueueLess_${queueNumber}_${System.currentTimeMillis()}.png"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/QueueLess"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }

                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Gagal membuat entri MediaStore")

                resolver.openOutputStream(uri)?.use { stream ->
                    exportBitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                } ?: throw IllegalStateException("Gagal membuka OutputStream")

                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } else {
                @Suppress("DEPRECATION")
                val savedUrl = MediaStore.Images.Media.insertImage(
                    resolver,
                    exportBitmap,
                    fileName,
                    "Tiket QR Code Antrean QueueLess ($queueNumber)"
                )
                if (savedUrl.isNullOrBlank()) {
                    throw IllegalStateException("Gagal menyimpan gambar ke MediaStore")
                }
            }

            Snackbar.make(
                binding.root,
                getString(R.string.msg_qr_saved_gallery),
                Snackbar.LENGTH_LONG
            ).show()
        } catch (_: Exception) {
            Snackbar.make(
                binding.root,
                getString(R.string.msg_qr_save_failed),
                Snackbar.LENGTH_SHORT
            ).show()
        }
    }

    private fun addWhiteQuietZone(source: Bitmap, paddingPx: Int): Bitmap {
        val width = source.width + paddingPx * 2
        val height = source.height + paddingPx * 2
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source, paddingPx.toFloat(), paddingPx.toFloat(), null)
        return result
    }

    private fun confirmCancelQueue() {
        val nomor = viewModel.activeQueue.value?.nomorAntrean ?: return
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.dialog_cancel_queue_title))
            .setMessage(getString(R.string.dialog_cancel_queue_msg, nomor))
            .setPositiveButton(getString(R.string.btn_yes_cancel)) { _, _ ->
                viewModel.cancelActiveQueue()
            }
            .setNegativeButton(getString(R.string.btn_cancel), null)
            .show()
    }

    override fun onDestroyView() {
        currentQrBitmap = null
        super.onDestroyView()
        _binding = null
    }
}