package com.example.queueless.ui.admin

import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.example.queueless.R
import com.example.queueless.databinding.ActivityFormServiceBinding
import com.example.queueless.model.Service
import com.example.queueless.utils.applyStatusBarTopPadding
import com.example.queueless.utils.observeNetworkConnection
import com.example.queueless.viewmodel.AdminViewModel
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import java.util.Locale

class FormServiceActivity : AppCompatActivity() {

    private lateinit var binding: ActivityFormServiceBinding
    private val viewModel: AdminViewModel by viewModels()

    private var existingServiceId: String = ""
    private var existingAntreanTerakhir: Int = 0
    private var existingTanggalTerakhir: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFormServiceBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.headerForm.applyStatusBarTopPadding()
        applyKeyboardInsets()
        observeNetworkConnection(rootView = binding.root)

        loadIntentData()
        setupObservers()
        setupListeners()
    }

    private fun applyKeyboardInsets() {
        val baseBottomPadding = binding.scrollViewForm.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.scrollViewForm) { view, insets ->
            val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())
            val navInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val bottomOffset = maxOf(imeInsets.bottom, navInsets.bottom)
            view.updatePadding(bottom = baseBottomPadding + bottomOffset)

            if (imeInsets.bottom > 0) {
                currentFocus?.let { focusedView ->
                    view.post {
                        binding.scrollViewForm.smoothScrollTo(0, focusedView.bottom)
                    }
                }
            }
            insets
        }
    }

    private fun loadIntentData() {
        existingServiceId = intent.getStringExtra(EXTRA_ID).orEmpty()
        if (existingServiceId.isNotEmpty()) {
            binding.tvFormTitle.text = getString(R.string.title_edit_service)
            binding.etServiceName.setText(intent.getStringExtra(EXTRA_NAMA).orEmpty())
            binding.etServicePrefix.setText(intent.getStringExtra(EXTRA_PREFIX).orEmpty())
            binding.etServiceDesc.setText(intent.getStringExtra(EXTRA_DESKRIPSI).orEmpty())
            binding.etServiceEstimasi.setText(
                intent.getIntExtra(EXTRA_ESTIMASI, 10).toString()
            )
            binding.etServiceKuota.setText(
                intent.getIntExtra(EXTRA_KUOTA, 50).toString()
            )
            binding.etServiceOpenTime.setText(
                intent.getStringExtra(EXTRA_JAM_BUKA).orEmpty().ifEmpty { "08:00" }
            )
            binding.etServiceCloseTime.setText(
                intent.getStringExtra(EXTRA_JAM_TUTUP).orEmpty().ifEmpty { "16:00" }
            )
            binding.switchServiceActive.isChecked =
                intent.getBooleanExtra(EXTRA_IS_AKTIF, true)
            existingAntreanTerakhir = intent.getIntExtra(EXTRA_ANTREAN_TERAKHIR, 0)
            existingTanggalTerakhir = intent.getStringExtra(EXTRA_TANGGAL_TERAKHIR).orEmpty()
        } else {
            binding.etServiceOpenTime.setText("08:00")
            binding.etServiceCloseTime.setText("16:00")
        }
    }

    private fun setupObservers() {
        viewModel.isLoading.observe(this) { loading ->
            binding.progressBarForm.visibility = if (loading) View.VISIBLE else View.GONE
            binding.btnSaveService.isEnabled = !loading
        }

        viewModel.toastEvent.observe(this) { event ->
            event ?: return@observe
            val (code, detail) = event
            viewModel.clearToastEvent()
            if (code == "SERVICE_SAVED") {
                finish()
            } else {
                Snackbar.make(
                    binding.root,
                    getString(R.string.err_general, detail.orEmpty()),
                    Snackbar.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun setupListeners() {
        binding.btnBackForm.setOnClickListener { finish() }
        binding.etServiceOpenTime.setOnClickListener {
            showTimePicker(
                titleRes = R.string.title_pick_open_time,
                currentVal = binding.etServiceOpenTime.text?.toString().orEmpty()
            ) { selected ->
                binding.etServiceOpenTime.setText(selected)
                binding.tilServiceOpenTime.error = null
            }
        }
        binding.etServiceCloseTime.setOnClickListener {
            showTimePicker(
                titleRes = R.string.title_pick_close_time,
                currentVal = binding.etServiceCloseTime.text?.toString().orEmpty()
            ) { selected ->
                binding.etServiceCloseTime.setText(selected)
                binding.tilServiceCloseTime.error = null
            }
        }
        binding.btnSaveService.setOnClickListener { validateAndSave() }
    }

    private fun showTimePicker(titleRes: Int, currentVal: String, onPicked: (String) -> Unit) {
        val parts = currentVal.split(":")
        val initHour = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val initMin = parts.getOrNull(1)?.toIntOrNull() ?: 0

        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(initHour)
            .setMinute(initMin)
            .setTitleText(getString(titleRes))
            .build()

        picker.addOnPositiveButtonClickListener {
            val formatted = String.format(Locale.US, "%02d:%02d", picker.hour, picker.minute)
            onPicked(formatted)
        }
        picker.show(supportFragmentManager, "TIME_PICKER")
    }

    private fun parseMinutes(timeStr: String): Int {
        val parts = timeStr.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }

    private fun validateAndSave() {
        binding.tilServiceName.error = null
        binding.tilServicePrefix.error = null
        binding.tilServiceDesc.error = null
        binding.tilServiceEstimasi.error = null
        binding.tilServiceKuota.error = null
        binding.tilServiceOpenTime.error = null
        binding.tilServiceCloseTime.error = null

        val nama = binding.etServiceName.text?.toString()?.trim().orEmpty()
        val prefix = binding.etServicePrefix.text?.toString()?.trim()?.uppercase().orEmpty()
        val deskripsi = binding.etServiceDesc.text?.toString()?.trim().orEmpty()
        val estimasi = binding.etServiceEstimasi.text?.toString()?.trim()?.toIntOrNull() ?: 0
        val kuota = binding.etServiceKuota.text?.toString()?.trim()?.toIntOrNull() ?: 0
        val jamBuka = binding.etServiceOpenTime.text?.toString()?.trim().orEmpty()
        val jamTutup = binding.etServiceCloseTime.text?.toString()?.trim().orEmpty()
        val isAktif = binding.switchServiceActive.isChecked

        var isValid = true

        if (nama.isEmpty()) {
            binding.tilServiceName.error = getString(R.string.err_empty_field)
            isValid = false
        }
        if (prefix.isEmpty()) {
            binding.tilServicePrefix.error = getString(R.string.err_empty_field)
            isValid = false
        }
        if (deskripsi.isEmpty()) {
            binding.tilServiceDesc.error = getString(R.string.err_empty_field)
            isValid = false
        }
        if (estimasi <= 0) {
            binding.tilServiceEstimasi.error = getString(R.string.err_number_invalid)
            isValid = false
        }
        if (kuota <= 0) {
            binding.tilServiceKuota.error = getString(R.string.err_number_invalid)
            isValid = false
        }
        if (jamBuka.isEmpty()) {
            binding.tilServiceOpenTime.error = getString(R.string.err_empty_field)
            isValid = false
        }
        if (jamTutup.isEmpty()) {
            binding.tilServiceCloseTime.error = getString(R.string.err_empty_field)
            isValid = false
        } else if (jamBuka.isNotEmpty() && parseMinutes(jamTutup) <= parseMinutes(jamBuka)) {
            binding.tilServiceCloseTime.error = getString(R.string.err_close_before_open)
            isValid = false
        }

        if (isValid) {
            val service = Service(
                id = existingServiceId,
                namaLayanan = nama,
                kodePrefix = prefix,
                deskripsi = deskripsi,
                estimasiMenit = estimasi,
                kuotaHarian = kuota,
                jamBuka = jamBuka,
                jamTutup = jamTutup,
                isAktif = isAktif,
                antreanTerakhir = existingAntreanTerakhir,
                tanggalTerakhir = existingTanggalTerakhir
            )
            viewModel.saveService(service)
        }
    }

    companion object {
        const val EXTRA_ID = "extra_id"
        const val EXTRA_NAMA = "extra_nama"
        const val EXTRA_PREFIX = "extra_prefix"
        const val EXTRA_DESKRIPSI = "extra_deskripsi"
        const val EXTRA_ESTIMASI = "extra_estimasi"
        const val EXTRA_KUOTA = "extra_kuota"
        const val EXTRA_JAM_BUKA = "extra_jam_buka"
        const val EXTRA_JAM_TUTUP = "extra_jam_tutup"
        const val EXTRA_IS_AKTIF = "extra_is_aktif"
        const val EXTRA_ANTREAN_TERAKHIR = "extra_antrean_terakhir"
        const val EXTRA_TANGGAL_TERAKHIR = "extra_tanggal_terakhir"
    }
}