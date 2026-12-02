package com.example.queueless.ui.admin

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.queueless.R
import com.example.queueless.adapter.QueueAdapter
import com.example.queueless.databinding.DialogAboutSheetBinding
import com.example.queueless.databinding.DialogAdminSettingsBinding
import com.example.queueless.databinding.DialogExportReportSheetBinding
import com.example.queueless.databinding.DialogExportSuccessSheetBinding
import com.example.queueless.databinding.DialogGuideSheetBinding
import com.example.queueless.databinding.DialogHistorySheetBinding
import com.example.queueless.databinding.FragmentAdminHistoryBinding
import com.example.queueless.ui.auth.LoginActivity
import com.example.queueless.utils.ProfilePhotoHelper
import com.example.queueless.utils.ReportExportHelper
import com.example.queueless.utils.SettingsHelper
import com.example.queueless.viewmodel.AdminViewModel
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.shape.ShapeAppearanceModel
import com.google.android.material.snackbar.Snackbar

class AdminHistoryFragment : Fragment() {

    private var _binding: FragmentAdminHistoryBinding? = null
    private val binding get() = _binding!!
    private val viewModel: AdminViewModel by activityViewModels()
    private var currentSheet: BottomSheetDialog? = null

    private val pickAvatarLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri ?: return@registerForActivityResult
        val ctx = requireContext()
        if (ProfilePhotoHelper.saveAvatarFromUri(ctx, uri)) {
            ProfilePhotoHelper.loadAvatarInto(ctx, binding.ivAdminAvatar)
            Snackbar.make(binding.root, getString(R.string.msg_avatar_updated), Snackbar.LENGTH_SHORT).show()
        } else {
            Snackbar.make(binding.root, getString(R.string.msg_avatar_failed), Snackbar.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAdminHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.ivAdminAvatar.shapeAppearanceModel = ShapeAppearanceModel.builder()
            .setAllCornerSizes(ShapeAppearanceModel.PILL)
            .build()
        ProfilePhotoHelper.loadAvatarInto(requireContext(), binding.ivAdminAvatar)
        binding.frameAdminAvatar.setOnClickListener {
            pickAvatarLauncher.launch("image/*")
        }

        binding.rowAdminHistory.setOnClickListener { showAdminHistorySheet() }
        binding.rowAdminExportReport.setOnClickListener { showExportReportSheet() }
        binding.rowAdminTtsSettings.setOnClickListener { showAdminSettingsSheet() }
        binding.rowAdminGuide.setOnClickListener { showAdminGuideSheet() }
        binding.rowAdminAbout.setOnClickListener { showAboutBottomSheet() }
        binding.btnAdminLogout.setOnClickListener { confirmLogout() }

        observeViewModel()
    }

    override fun onResume() {
        super.onResume()
        ProfilePhotoHelper.loadAvatarInto(requireContext(), binding.ivAdminAvatar)
    }

    private fun observeViewModel() {
        viewModel.adminProfile.observe(viewLifecycleOwner) { user ->
            if (user != null) {
                binding.tvAdminName.text = user.nama
                binding.tvAdminEmail.text = user.email
            }
        }

        viewModel.historyQueues.observe(viewLifecycleOwner) { list ->
            binding.tvAdminHistoryCountPill.text =
                getString(R.string.badge_history_count, list.size)
        }
    }

    private fun showExportReportSheet() {
        currentSheet?.dismiss()
        val ctx = requireContext()
        val sheetDialog = BottomSheetDialog(ctx)
        currentSheet = sheetDialog
        val sheetBinding = DialogExportReportSheetBinding.inflate(layoutInflater)
        sheetDialog.setContentView(sheetBinding.root)
        applyTransparentSheetContainer(sheetDialog)

        val dateStr = viewModel.getTodayDateString()
        val services = viewModel.getAllServicesSnapshot()
        val queues = viewModel.getTodayQueuesSnapshot()
        val doneCount = queues.count { it.status == "Selesai" }
        val adminName = viewModel.adminProfile.value?.nama.orEmpty()

        sheetBinding.tvExportSummaryDate.text = dateStr
        sheetBinding.tvExportSummaryServices.text =
            getString(R.string.value_services_count, services.size)
        sheetBinding.tvExportSummaryDone.text =
            getString(R.string.value_done_ratio, doneCount, queues.size)

        sheetBinding.cardExportPdf.setOnClickListener {
            sheetDialog.dismiss()
            val result = ReportExportHelper.exportDailyReportPdf(
                context = ctx,
                dateStr = dateStr,
                adminName = adminName,
                services = services,
                queues = queues
            )
            handleExportResult(result)
        }

        sheetBinding.cardExportCsv.setOnClickListener {
            sheetDialog.dismiss()
            val result = ReportExportHelper.exportDailyReportCsv(
                context = ctx,
                dateStr = dateStr,
                adminName = adminName,
                services = services,
                queues = queues
            )
            handleExportResult(result)
        }

        sheetBinding.btnCancelExportSheet.setOnClickListener {
            sheetDialog.dismiss()
        }

        sheetDialog.show()
    }

    private fun handleExportResult(result: Result<ReportExportHelper.ExportResult>) {
        val ctx = requireContext()
        result.onSuccess { exported ->
            currentSheet?.dismiss()
            val successDialog = BottomSheetDialog(ctx)
            currentSheet = successDialog
            val successBinding = DialogExportSuccessSheetBinding.inflate(layoutInflater)
            successDialog.setContentView(successBinding.root)
            applyTransparentSheetContainer(successDialog)

            successBinding.tvExportedFileName.text = exported.fileName

            if (exported.uri != null) {
                successBinding.btnOpenExportedFile.visibility = View.VISIBLE
                successBinding.btnOpenExportedFile.setOnClickListener {
                    successDialog.dismiss()
                    try {
                        val openIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(exported.uri, exported.mimeType)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(openIntent, exported.fileName))
                    } catch (_: Exception) {
                        Snackbar.make(
                            binding.root,
                            getString(R.string.msg_no_app_open_file),
                            Snackbar.LENGTH_LONG
                        ).show()
                    }
                }
            } else {
                successBinding.btnOpenExportedFile.visibility = View.GONE
            }

            successBinding.btnCloseExportSuccess.setOnClickListener {
                successDialog.dismiss()
            }

            successDialog.show()
        }.onFailure { error ->
            Snackbar.make(
                binding.root,
                getString(R.string.msg_export_failed, error.localizedMessage.orEmpty()),
                Snackbar.LENGTH_LONG
            ).show()
        }
    }

    private fun applyTransparentSheetContainer(sheetDialog: BottomSheetDialog) {
        sheetDialog.setOnShowListener {
            sheetDialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundResource(android.R.color.transparent)
        }
    }

    private fun showAdminHistorySheet() {
        currentSheet?.dismiss()
        val ctx = requireContext()
        val sheetDialog = BottomSheetDialog(ctx)
        currentSheet = sheetDialog
        val sheetBinding = DialogHistorySheetBinding.inflate(layoutInflater)
        sheetDialog.setContentView(sheetBinding.root)
        applyTransparentSheetContainer(sheetDialog)

        val allHistory = viewModel.historyQueues.value.orEmpty()
        sheetBinding.tvHistorySheetTitle.text = getString(R.string.label_today_history)

        val adapter = QueueAdapter()
        sheetBinding.rvHistorySheet.layoutManager = LinearLayoutManager(ctx)
        sheetBinding.rvHistorySheet.adapter = adapter

        fun applyHistoryFilter(checkedId: Int) {
            val filtered = when (checkedId) {
                R.id.chipHistoryDone -> allHistory.filter { it.status == "Selesai" }
                R.id.chipHistoryCancelled -> allHistory.filter { it.status == "Dibatalkan" }
                else -> allHistory
            }
            sheetBinding.tvHistorySheetBadge.text =
                getString(R.string.badge_history_count, filtered.size)
            adapter.submitList(filtered)

            sheetBinding.layoutEmptyHistorySheet.visibility =
                if (filtered.isEmpty()) View.VISIBLE else View.GONE
            sheetBinding.rvHistorySheet.visibility =
                if (filtered.isEmpty()) View.GONE else View.VISIBLE
            sheetBinding.tvEmptyHistorySheetMsg.text = if (allHistory.isEmpty()) {
                getString(R.string.empty_history)
            } else {
                getString(R.string.empty_filter_history)
            }
        }

        applyHistoryFilter(R.id.chipHistoryAll)
        sheetBinding.chipGroupHistoryFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            applyHistoryFilter(checkedIds.firstOrNull() ?: R.id.chipHistoryAll)
        }

        sheetDialog.show()
    }

    private fun showAdminGuideSheet() {
        currentSheet?.dismiss()
        val sheetDialog = BottomSheetDialog(requireContext())
        currentSheet = sheetDialog
        val guideBinding = DialogGuideSheetBinding.inflate(layoutInflater)
        sheetDialog.setContentView(guideBinding.root)
        applyTransparentSheetContainer(sheetDialog)

        guideBinding.tvGuideTitle.text = getString(R.string.guide_admin_title)
        guideBinding.tvGuideSubtitle.text = getString(R.string.guide_admin_subtitle)
        guideBinding.tvStep1Title.text = getString(R.string.guide_admin_s1_title)
        guideBinding.tvStep1Desc.text = getString(R.string.guide_admin_s1_desc)
        guideBinding.tvStep2Title.text = getString(R.string.guide_admin_s2_title)
        guideBinding.tvStep2Desc.text = getString(R.string.guide_admin_s2_desc)
        guideBinding.tvStep3Title.text = getString(R.string.guide_admin_s3_title)
        guideBinding.tvStep3Desc.text = getString(R.string.guide_admin_s3_desc)
        guideBinding.tvStep4Title.text = getString(R.string.guide_admin_s4_title)
        guideBinding.tvStep4Desc.text = getString(R.string.guide_admin_s4_desc)

        guideBinding.btnCloseGuideSheet.setOnClickListener { sheetDialog.dismiss() }
        sheetDialog.show()
    }

    private fun showAboutBottomSheet() {
        currentSheet?.dismiss()
        val sheetDialog = BottomSheetDialog(requireContext())
        currentSheet = sheetDialog
        val aboutBinding = DialogAboutSheetBinding.inflate(layoutInflater)
        sheetDialog.setContentView(aboutBinding.root)
        applyTransparentSheetContainer(sheetDialog)

        aboutBinding.btnCloseAboutSheet.setOnClickListener { sheetDialog.dismiss() }
        sheetDialog.show()
    }

    private fun showAdminSettingsSheet() {
        currentSheet?.dismiss()
        val ctx = requireContext()
        val sheetDialog = BottomSheetDialog(ctx)
        currentSheet = sheetDialog
        val sheetBinding = DialogAdminSettingsBinding.inflate(layoutInflater)
        sheetDialog.setContentView(sheetBinding.root)
        applyTransparentSheetContainer(sheetDialog)

        sheetBinding.switchAdminTts.isChecked = SettingsHelper.isAdminTtsEnabled(ctx)
        sheetBinding.etAdminCounterName.setText(SettingsHelper.getAdminCounterName(ctx))
        sheetBinding.btnAdminDeletePhotoSheet.isEnabled = ProfilePhotoHelper.hasCustomAvatar(ctx)

        val currentRate = SettingsHelper.getAdminSpeechRate(ctx)
        val initialCheckedId = when {
            currentRate <= 0.80f -> R.id.btnSpeedSlow
            currentRate >= 1.10f -> R.id.btnSpeedFast
            else -> R.id.btnSpeedNormal
        }
        sheetBinding.toggleTtsSpeed.check(initialCheckedId)

        fun getSelectedRate(): Float {
            return when (sheetBinding.toggleTtsSpeed.checkedButtonId) {
                R.id.btnSpeedSlow -> 0.75f
                R.id.btnSpeedFast -> 1.20f
                else -> 0.95f
            }
        }

        sheetBinding.btnTestAdminTts.setOnClickListener {
            val counterText = sheetBinding.etAdminCounterName.text?.toString().orEmpty()
            (activity as? AdminMainActivity)?.testVoiceAnnouncement(counterText, getSelectedRate())
        }

        sheetBinding.btnSaveAdminSettings.setOnClickListener {
            SettingsHelper.setAdminTtsEnabled(ctx, sheetBinding.switchAdminTts.isChecked)
            SettingsHelper.setAdminCounterName(
                ctx,
                sheetBinding.etAdminCounterName.text?.toString().orEmpty()
            )
            SettingsHelper.setAdminSpeechRate(ctx, getSelectedRate())
            sheetDialog.dismiss()
            Snackbar.make(binding.root, getString(R.string.msg_settings_saved), Snackbar.LENGTH_SHORT).show()
        }

        sheetBinding.btnAdminChangePhotoSheet.setOnClickListener {
            sheetDialog.dismiss()
            pickAvatarLauncher.launch("image/*")
        }

        sheetBinding.btnAdminDeletePhotoSheet.setOnClickListener {
            ProfilePhotoHelper.deleteAvatar(ctx)
            ProfilePhotoHelper.loadAvatarInto(ctx, binding.ivAdminAvatar)
            sheetDialog.dismiss()
            Snackbar.make(binding.root, getString(R.string.msg_avatar_removed), Snackbar.LENGTH_SHORT).show()
        }

        sheetDialog.show()
    }

    private fun confirmLogout() {
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.dialog_logout_title))
            .setMessage(getString(R.string.dialog_logout_msg))
            .setPositiveButton(getString(R.string.btn_yes_logout)) { _, _ ->
                viewModel.logout()
                val intent = Intent(requireContext(), LoginActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                requireActivity().finish()
            }
            .setNegativeButton(getString(R.string.btn_cancel), null)
            .show()
    }

    override fun onDestroyView() {
        currentSheet?.dismiss()
        currentSheet = null
        super.onDestroyView()
        _binding = null
    }
}