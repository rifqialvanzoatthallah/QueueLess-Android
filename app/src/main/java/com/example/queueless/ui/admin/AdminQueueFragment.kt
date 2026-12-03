package com.example.queueless.ui.admin

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.queueless.R
import com.example.queueless.adapter.QueueAdapter
import com.example.queueless.databinding.DialogFinishQueueSheetBinding
import com.example.queueless.databinding.DialogScanQrSheetBinding
import com.example.queueless.databinding.FragmentAdminQueueBinding
import com.example.queueless.model.Queue
import com.example.queueless.utils.QrCodeHelper
import com.example.queueless.viewmodel.AdminViewModel
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.snackbar.Snackbar
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AdminQueueFragment : Fragment() {

    private var _binding: FragmentAdminQueueBinding? = null
    private val binding get() = _binding!!
    private val viewModel: AdminViewModel by activityViewModels()
    private lateinit var queueAdapter: QueueAdapter
    private var currentSheet: BottomSheetDialog? = null

    private val qrScanLauncher = registerForActivityResult(ScanContract()) { result ->
        val rawText = result.contents
        if (!rawText.isNullOrBlank()) {
            viewModel.verifyQueueFromQrPayload(rawText)
        }
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            launchCameraScanner()
        } else {
            Snackbar.make(
                binding.root,
                getString(R.string.msg_camera_permission_denied),
                Snackbar.LENGTH_LONG
            ).show()
        }
    }

    private val pickQrImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri ?: return@registerForActivityResult
        val decoded = QrCodeHelper.decodeQrFromUri(requireContext(), uri)
        if (!decoded.isNullOrBlank()) {
            viewModel.verifyQueueFromQrPayload(decoded)
        } else {
            Snackbar.make(
                binding.root,
                getString(R.string.msg_qr_not_detected),
                Snackbar.LENGTH_SHORT
            ).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAdminQueueBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val dateFormat = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.forLanguageTag("id-ID"))
        binding.tvAdminBannerDate.text = dateFormat.format(Date())

        queueAdapter = QueueAdapter()
        binding.rvWaitingQueues.layoutManager = LinearLayoutManager(requireContext())
        binding.rvWaitingQueues.adapter = queueAdapter

        binding.btnCallNext.setOnClickListener {
            val current = viewModel.currentlyServing.value
            if (current == null) {
                viewModel.callNextQueue()
            } else if (current.status == "Dipanggil") {
                showStartServingConfirmationDialog(current)
            }
        }

        binding.btnFinishQueue.setOnClickListener {
            val current = viewModel.currentlyServing.value
            when {
                current == null -> viewModel.finishCurrentQueue()
                current.status == "Dipanggil" -> showSkipQueueDialog(current)
                else -> showFinishConfirmationDialog(current)
            }
        }

        binding.btnRecallQueue.setOnClickListener { viewModel.recallCurrentQueue() }
        binding.btnScanQr.setOnClickListener { showScanOptionsDialog() }

        observeViewModel()
    }

    private fun applyTransparentSheetContainer(sheetDialog: BottomSheetDialog) {
        sheetDialog.setOnShowListener {
            sheetDialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundResource(android.R.color.transparent)
        }
    }

    private fun showStartServingConfirmationDialog(queue: Queue) {
        currentSheet?.dismiss()
        val sheetDialog = BottomSheetDialog(requireContext())
        currentSheet = sheetDialog
        val sheetBinding = DialogFinishQueueSheetBinding.inflate(layoutInflater)
        sheetDialog.setContentView(sheetBinding.root)
        applyTransparentSheetContainer(sheetDialog)

        sheetBinding.tvSheetFinishTitle.text = getString(R.string.dialog_start_serving_title)
        sheetBinding.tvSheetFinishSubtitle.text = getString(R.string.subtitle_start_serving_confirm)
        sheetBinding.tvSheetQueueNumber.text = queue.nomorAntrean
        sheetBinding.tvSheetStudentName.text = queue.namaMahasiswa
        sheetBinding.tvSheetStudentNim.text = getString(R.string.label_nim_format, queue.nimMahasiswa)
        sheetBinding.tvSheetServiceName.text = queue.namaLayanan

        sheetBinding.btnPrimarySheetAction.setIconResource(R.drawable.ic_qr_code_scan)
        sheetBinding.btnPrimarySheetAction.text = getString(R.string.btn_scan_qr_arrival_primary)
        sheetBinding.btnPrimarySheetAction.setOnClickListener {
            sheetDialog.dismiss()
            showScanOptionsDialog()
        }

        sheetBinding.btnSecondarySheetAction.visibility = View.VISIBLE
        sheetBinding.btnSecondarySheetAction.text = getString(R.string.btn_start_serving_manual)
        sheetBinding.btnSecondarySheetAction.setOnClickListener {
            sheetDialog.dismiss()
            viewModel.startServingCurrentQueue()
        }

        sheetBinding.btnCancelFinishSheet.setOnClickListener {
            sheetDialog.dismiss()
        }

        sheetDialog.show()
    }

    private fun showSkipQueueDialog(queue: Queue) {
        currentSheet?.dismiss()
        val sheetDialog = BottomSheetDialog(requireContext())
        currentSheet = sheetDialog
        val sheetBinding = DialogFinishQueueSheetBinding.inflate(layoutInflater)
        sheetDialog.setContentView(sheetBinding.root)
        applyTransparentSheetContainer(sheetDialog)

        sheetBinding.tvSheetFinishTitle.text = getString(R.string.dialog_skip_queue_title)
        sheetBinding.tvSheetFinishSubtitle.text = getString(R.string.dialog_skip_queue_subtitle)
        sheetBinding.tvSheetQueueNumber.text = queue.nomorAntrean
        sheetBinding.tvSheetStudentName.text = queue.namaMahasiswa
        sheetBinding.tvSheetStudentNim.text = getString(R.string.label_nim_format, queue.nimMahasiswa)
        sheetBinding.tvSheetServiceName.text = queue.namaLayanan

        sheetBinding.btnPrimarySheetAction.icon = null
        sheetBinding.btnPrimarySheetAction.text = getString(R.string.btn_skip_requeue)
        sheetBinding.btnPrimarySheetAction.setOnClickListener {
            sheetDialog.dismiss()
            viewModel.skipCurrentQueue(requeueToBack = true)
        }

        sheetBinding.btnSecondarySheetAction.visibility = View.VISIBLE
        sheetBinding.btnSecondarySheetAction.text = getString(R.string.btn_skip_cancel)
        sheetBinding.btnSecondarySheetAction.setOnClickListener {
            sheetDialog.dismiss()
            viewModel.skipCurrentQueue(requeueToBack = false)
        }

        sheetBinding.btnCancelFinishSheet.setOnClickListener {
            sheetDialog.dismiss()
        }

        sheetDialog.show()
    }

    private fun showFinishConfirmationDialog(queue: Queue) {
        currentSheet?.dismiss()
        val sheetDialog = BottomSheetDialog(requireContext())
        currentSheet = sheetDialog
        val sheetBinding = DialogFinishQueueSheetBinding.inflate(layoutInflater)
        sheetDialog.setContentView(sheetBinding.root)
        applyTransparentSheetContainer(sheetDialog)

        sheetBinding.tvSheetFinishTitle.text = getString(R.string.dialog_finish_confirm_title)
        sheetBinding.tvSheetFinishSubtitle.text = getString(R.string.subtitle_finish_direct)
        sheetBinding.tvSheetQueueNumber.text = queue.nomorAntrean
        sheetBinding.tvSheetStudentName.text = queue.namaMahasiswa
        sheetBinding.tvSheetStudentNim.text = getString(R.string.label_nim_format, queue.nimMahasiswa)
        sheetBinding.tvSheetServiceName.text = queue.namaLayanan

        sheetBinding.btnPrimarySheetAction.icon = null
        sheetBinding.btnPrimarySheetAction.text = getString(R.string.btn_yes_finish_queue)
        sheetBinding.btnPrimarySheetAction.setOnClickListener {
            sheetDialog.dismiss()
            viewModel.finishCurrentQueue()
        }

        sheetBinding.btnSecondarySheetAction.visibility = View.GONE

        sheetBinding.btnCancelFinishSheet.setOnClickListener {
            sheetDialog.dismiss()
        }

        sheetDialog.show()
    }

    private fun showScanOptionsDialog() {
        currentSheet?.dismiss()
        val sheetDialog = BottomSheetDialog(requireContext())
        currentSheet = sheetDialog
        val sheetBinding = DialogScanQrSheetBinding.inflate(layoutInflater)
        sheetDialog.setContentView(sheetBinding.root)
        applyTransparentSheetContainer(sheetDialog)

        sheetBinding.cardScanCamera.setOnClickListener {
            sheetDialog.dismiss()
            checkCameraPermissionAndScan()
        }

        sheetBinding.cardScanGallery.setOnClickListener {
            sheetDialog.dismiss()
            pickQrImageLauncher.launch("image/*")
        }

        sheetBinding.btnCancelScanSheet.setOnClickListener {
            sheetDialog.dismiss()
        }

        sheetDialog.show()
    }

    private fun checkCameraPermissionAndScan() {
        val granted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            launchCameraScanner()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun launchCameraScanner() {
        val options = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt(getString(R.string.prompt_scan_qr))
            setBeepEnabled(true)
            setOrientationLocked(false)
        }
        qrScanLauncher.launch(options)
    }

    private fun showQrConfirmationDialog(queue: Queue, isConfirmingArrival: Boolean) {
        currentSheet?.dismiss()
        val sheetDialog = BottomSheetDialog(requireContext())
        currentSheet = sheetDialog
        val sheetBinding = DialogFinishQueueSheetBinding.inflate(layoutInflater)
        sheetDialog.setContentView(sheetBinding.root)
        applyTransparentSheetContainer(sheetDialog)

        sheetBinding.tvSheetFinishTitle.text = if (isConfirmingArrival) {
            getString(R.string.dialog_qr_arrival_title)
        } else {
            getString(R.string.dialog_qr_verify_title)
        }
        sheetBinding.tvSheetFinishSubtitle.text = if (isConfirmingArrival) {
            getString(R.string.dialog_qr_arrival_msg, queue.nomorAntrean, queue.namaMahasiswa)
        } else {
            getString(R.string.subtitle_finish_direct)
        }

        sheetBinding.tvSheetQueueNumber.text = queue.nomorAntrean
        sheetBinding.tvSheetStudentName.text = queue.namaMahasiswa
        sheetBinding.tvSheetStudentNim.text = getString(R.string.label_nim_format, queue.nimMahasiswa)
        sheetBinding.tvSheetServiceName.text = queue.namaLayanan

        sheetBinding.btnPrimarySheetAction.icon = null
        sheetBinding.btnPrimarySheetAction.text = if (isConfirmingArrival) {
            getString(R.string.btn_yes_start_serving)
        } else {
            getString(R.string.btn_yes_finish_queue)
        }
        sheetBinding.btnPrimarySheetAction.setOnClickListener {
            sheetDialog.dismiss()
            viewModel.confirmQrAction(queue, isConfirmingArrival)
        }

        sheetBinding.btnSecondarySheetAction.visibility = View.GONE

        sheetBinding.btnCancelFinishSheet.setOnClickListener {
            sheetDialog.dismiss()
        }

        sheetDialog.show()
    }

    private fun observeViewModel() {
        viewModel.adminProfile.observe(viewLifecycleOwner) { user ->
            val firstName = user?.nama?.trim()?.substringBefore(" ").orEmpty()
            binding.tvAdminGreeting.text = if (firstName.isNotEmpty()) {
                getString(R.string.greeting_hello_user, firstName)
            } else {
                getString(R.string.greeting_hello_default)
            }
        }

        viewModel.isLoading.observe(viewLifecycleOwner) { loading ->
            binding.progressBarQueue.visibility = if (loading) View.VISIBLE else View.GONE
        }

        viewModel.dailyStats.observe(viewLifecycleOwner) { (total, waiting, done) ->
            binding.tvStatTotal.text = total.toString()
            binding.tvStatWaiting.text = waiting.toString()
            binding.tvStatDone.text = done.toString()
        }

        viewModel.qrConfirmEvent.observe(viewLifecycleOwner) { event ->
            event ?: return@observe
            val (queue, isConfirmingArrival) = event
            viewModel.clearQrConfirmEvent()
            showQrConfirmationDialog(queue, isConfirmingArrival)
        }

        viewModel.currentlyServing.observe(viewLifecycleOwner) { queue ->
            val ctx = requireContext()
            when {
                queue == null -> {
                    binding.tvServingStatusHeader.text = getString(R.string.label_counter_idle)
                    binding.tvServingNumber.text = getString(R.string.label_no_serving)
                    binding.tvServingNumber.textSize = 20f
                    binding.tvServingDetail.text = ""

                    binding.btnCallNext.isEnabled = true
                    binding.btnCallNext.alpha = 1.0f
                    binding.btnCallNext.text = getString(R.string.btn_call_next)
                    binding.btnCallNext.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.primary_blue)
                    )

                    binding.btnFinishQueue.isEnabled = false
                    binding.btnFinishQueue.alpha = 0.5f
                    binding.btnFinishQueue.text = getString(R.string.btn_finish_queue)
                    binding.btnFinishQueue.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.secondary_teal)
                    )

                    binding.btnRecallQueue.isEnabled = false
                    binding.btnRecallQueue.alpha = 0.5f

                    binding.btnScanQr.isEnabled = true
                    binding.btnScanQr.alpha = 1.0f
                    binding.btnScanQr.text = getString(R.string.btn_scan_qr)
                }

                queue.status == "Dipanggil" -> {
                    binding.tvServingStatusHeader.text = getString(R.string.label_currently_called)
                    binding.tvServingNumber.text = queue.nomorAntrean
                    binding.tvServingNumber.textSize = 34f
                    binding.tvServingDetail.text = getString(
                        R.string.label_student_queue_info,
                        "${queue.namaLayanan} • ${queue.namaMahasiswa}",
                        queue.nimMahasiswa
                    )

                    binding.btnCallNext.isEnabled = true
                    binding.btnCallNext.alpha = 1.0f
                    binding.btnCallNext.text = getString(R.string.btn_start_serving)
                    binding.btnCallNext.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.primary_blue)
                    )

                    binding.btnFinishQueue.isEnabled = true
                    binding.btnFinishQueue.alpha = 1.0f
                    binding.btnFinishQueue.text = getString(R.string.btn_skip_queue)
                    binding.btnFinishQueue.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.error_red)
                    )

                    binding.btnRecallQueue.isEnabled = true
                    binding.btnRecallQueue.alpha = 1.0f

                    binding.btnScanQr.isEnabled = true
                    binding.btnScanQr.alpha = 1.0f
                    binding.btnScanQr.text = getString(R.string.btn_scan_qr_arrival)
                }

                else -> {
                    binding.tvServingStatusHeader.text =
                        getString(R.string.label_currently_serving_active)
                    binding.tvServingNumber.text = queue.nomorAntrean
                    binding.tvServingNumber.textSize = 34f
                    binding.tvServingDetail.text = getString(
                        R.string.label_student_queue_info,
                        "${queue.namaLayanan} • ${queue.namaMahasiswa}",
                        queue.nimMahasiswa
                    )

                    binding.btnCallNext.isEnabled = false
                    binding.btnCallNext.alpha = 0.55f
                    binding.btnCallNext.text = getString(R.string.btn_serving_in_progress)
                    binding.btnCallNext.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.primary_blue)
                    )

                    binding.btnFinishQueue.isEnabled = true
                    binding.btnFinishQueue.alpha = 1.0f
                    binding.btnFinishQueue.text = getString(R.string.btn_finish_queue)
                    binding.btnFinishQueue.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.secondary_teal)
                    )

                    binding.btnRecallQueue.isEnabled = false
                    binding.btnRecallQueue.alpha = 0.5f

                    binding.btnScanQr.isEnabled = false
                    binding.btnScanQr.alpha = 0.5f
                    binding.btnScanQr.text = getString(R.string.btn_scan_qr)
                }
            }
        }

        viewModel.waitingQueues.observe(viewLifecycleOwner) { list ->
            queueAdapter.submitList(list)
            binding.tvAdminWaitingCountBadge.text =
                getString(R.string.badge_waiting_queues_count, list.size)

            binding.layoutEmptyQueue.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
            binding.rvWaitingQueues.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
        }
    }

    override fun onDestroyView() {
        currentSheet?.dismiss()
        currentSheet = null
        super.onDestroyView()
        _binding = null
    }
}