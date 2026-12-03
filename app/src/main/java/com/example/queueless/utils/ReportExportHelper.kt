package com.example.queueless.utils

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.queueless.model.Queue
import com.example.queueless.model.Service
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object ReportExportHelper {

    data class ExportResult(
        val fileName: String,
        val uri: Uri?,
        val mimeType: String
    )

    private data class ServiceSummaryRow(
        val kode: String,
        val namaLayanan: String,
        val total: Int,
        val selesai: Int,
        val batal: Int,
        val aktif: Int,
        val avgMinutesText: String,
        val avgMinutesRaw: Double?
    )

    fun exportDailyReportPdf(
        context: Context,
        dateStr: String,
        adminName: String,
        services: List<Service>,
        queues: List<Queue>
    ): Result<ExportResult> {
        return try {
            val fileName = "Laporan_QueueLess_${dateStr}.pdf"
            val summaryRows = buildSummaryRows(services, queues)
            val document = PdfDocument()

            val pageWidth = 595
            val pageHeight = 842
            val margin = 36f
            val contentWidth = pageWidth - (margin * 2)

            val paintHeaderBg = Paint().apply { color = Color.parseColor("#1565C0") }
            val paintTitle = Paint().apply {
                color = Color.WHITE
                textSize = 17f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            val paintSubtitle = Paint().apply {
                color = Color.parseColor("#E3F2FD")
                textSize = 10.5f
                isAntiAlias = true
            }
            val paintSection = Paint().apply {
                color = Color.parseColor("#0D47A1")
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            val paintTableHeadBg = Paint().apply { color = Color.parseColor("#E8EEF5") }
            val paintTableHead = Paint().apply {
                color = Color.parseColor("#1E293B")
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            val paintBody = Paint().apply {
                color = Color.parseColor("#1E293B")
                textSize = 9.5f
                isAntiAlias = true
            }
            val paintBodyBold = Paint().apply {
                color = Color.parseColor("#0F172A")
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            val paintMuted = Paint().apply {
                color = Color.parseColor("#64748B")
                textSize = 8.5f
                isAntiAlias = true
            }
            val paintLine = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 0.8f
            }

            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            var page = document.startPage(pageInfo)
            var canvas: Canvas = page.canvas

            val printTimestamp = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID"))
                .format(Date())

            // Header Banner
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 96f, paintHeaderBg)
            canvas.drawText("LAPORAN PELAYANAN HARIAN QUEUELESS", margin, 36f, paintTitle)
            canvas.drawText("Universitas Malikussaleh • Sistem Antrean Layanan Akademik", margin, 55f, paintSubtitle)
            canvas.drawText(
                "Tanggal Laporan: $dateStr   |   Dicetak: $printTimestamp WIB   |   Petugas: ${adminName.ifEmpty { "Admin" }}",
                margin,
                76f,
                paintSubtitle
            )

            var y = 122f

            // Ringkasan KPI Harian
            val totalAll = queues.size
            val totalDone = queues.count { it.status == "Selesai" }
            val totalCancelled = queues.count { it.status == "Dibatalkan" }
            val totalActive = queues.count {
                it.status == "Menunggu" || it.status == "Dipanggil" || it.status == "Dilayani"
            }
            val validAverages = summaryRows.mapNotNull { it.avgMinutesRaw }
            val overallAvgText = if (validAverages.isNotEmpty()) {
                val avg = validAverages.average()
                String.format(Locale.US, "%.1f menit", avg)
            } else {
                "-"
            }

            canvas.drawText("1. Ringkasan Statistik Pelayanan Hari Ini", margin, y, paintSection)
            y += 14f
            canvas.drawRect(margin, y, margin + contentWidth, y + 42f, paintTableHeadBg)
            canvas.drawText(
                "Total Antrean: $totalAll   |   Selesai: $totalDone   |   Aktif/Menunggu: $totalActive   |   Dibatalkan: $totalCancelled",
                margin + 10f,
                y + 17f,
                paintBodyBold
            )
            canvas.drawText(
                "Rata-rata Durasi Layanan Keseluruhan: $overallAvgText",
                margin + 10f,
                y + 33f,
                paintBody
            )
            y += 62f

            // Tabel Rekap Per Jenis Layanan
            canvas.drawText("2. Rekapitulasi Per Jenis Layanan Administrasi", margin, y, paintSection)
            y += 12f

            val colX = floatArrayOf(
                margin + 6f,        // Kode
                margin + 46f,       // Nama Layanan
                margin + 245f,      // Total
                margin + 295f,      // Selesai
                margin + 350f,      // Batal
                margin + 405f       // Rata-rata Waktu
            )

            canvas.drawRect(margin, y, margin + contentWidth, y + 22f, paintTableHeadBg)
            canvas.drawText("Kode", colX[0], y + 15f, paintTableHead)
            canvas.drawText("Jenis Layanan", colX[1], y + 15f, paintTableHead)
            canvas.drawText("Total", colX[2], y + 15f, paintTableHead)
            canvas.drawText("Selesai", colX[3], y + 15f, paintTableHead)
            canvas.drawText("Batal", colX[4], y + 15f, paintTableHead)
            canvas.drawText("Rata-rata Layanan", colX[5], y + 15f, paintTableHead)
            y += 22f

            if (summaryRows.isEmpty()) {
                y += 18f
                canvas.drawText("Belum ada data layanan tersedia.", colX[0], y, paintMuted)
                y += 16f
            } else {
                for (row in summaryRows) {
                    if (y > pageHeight - 80f) {
                        drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber, paintMuted, paintLine)
                        document.finishPage(page)
                        pageNumber++
                        pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                        page = document.startPage(pageInfo)
                        canvas = page.canvas
                        y = 48f
                    }
                    y += 18f
                    canvas.drawText(row.kode, colX[0], y, paintBodyBold)
                    canvas.drawText(truncateText(row.namaLayanan, 34), colX[1], y, paintBody)
                    canvas.drawText(row.total.toString(), colX[2], y, paintBody)
                    canvas.drawText(row.selesai.toString(), colX[3], y, paintBody)
                    canvas.drawText(row.batal.toString(), colX[4], y, paintBody)
                    canvas.drawText(row.avgMinutesText, colX[5], y, paintBodyBold)
                    y += 7f
                    canvas.drawLine(margin, y, margin + contentWidth, y, paintLine)
                }

                // Baris Total Keseluruhan
                y += 18f
                canvas.drawText("TOTAL", colX[0], y, paintBodyBold)
                canvas.drawText("Seluruh Layanan (${summaryRows.size})", colX[1], y, paintBodyBold)
                canvas.drawText(totalAll.toString(), colX[2], y, paintBodyBold)
                canvas.drawText(totalDone.toString(), colX[3], y, paintBodyBold)
                canvas.drawText(totalCancelled.toString(), colX[4], y, paintBodyBold)
                canvas.drawText(overallAvgText, colX[5], y, paintBodyBold)
                y += 10f
                canvas.drawLine(margin, y, margin + contentWidth, y, paintLine)
            }

            y += 26f

            // Bagian 3: Detail Log Antrean Hari Ini
            if (y > pageHeight - 110f) {
                drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber, paintMuted, paintLine)
                document.finishPage(page)
                pageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                page = document.startPage(pageInfo)
                canvas = page.canvas
                y = 48f
            }

            canvas.drawText("3. Rincian Log Antrean Hari Ini", margin, y, paintSection)
            y += 12f

            val logX = floatArrayOf(
                margin + 6f,        // No Tiket
                margin + 66f,       // Mahasiswa (NIM)
                margin + 225f,      // Layanan
                margin + 365f,      // Status
                margin + 435f       // Durasi
            )

            canvas.drawRect(margin, y, margin + contentWidth, y + 22f, paintTableHeadBg)
            canvas.drawText("No. Tiket", logX[0], y + 15f, paintTableHead)
            canvas.drawText("Mahasiswa (NIM)", logX[1], y + 15f, paintTableHead)
            canvas.drawText("Layanan", logX[2], y + 15f, paintTableHead)
            canvas.drawText("Status", logX[3], y + 15f, paintTableHead)
            canvas.drawText("Durasi", logX[4], y + 15f, paintTableHead)
            y += 22f

            val sortedQueues = queues.sortedBy { it.nomorUrut }
            if (sortedQueues.isEmpty()) {
                y += 18f
                canvas.drawText("Belum ada transaksi antrean pada tanggal $dateStr.", logX[0], y, paintMuted)
            } else {
                val serviceMap = services.associateBy { it.id }
                for (q in sortedQueues) {
                    if (y > pageHeight - 60f) {
                        drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber, paintMuted, paintLine)
                        document.finishPage(page)
                        pageNumber++
                        pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                        page = document.startPage(pageInfo)
                        canvas = page.canvas
                        y = 48f
                    }
                    y += 17f
                    val mhsInfo = "${q.namaMahasiswa} (${q.nimMahasiswa})"
                    val durationStr = formatQueueDuration(q, serviceMap[q.serviceId])
                    canvas.drawText(q.nomorAntrean, logX[0], y, paintBodyBold)
                    canvas.drawText(truncateText(mhsInfo, 26), logX[1], y, paintBody)
                    canvas.drawText(truncateText(q.namaLayanan, 22), logX[2], y, paintBody)
                    canvas.drawText(q.status, logX[3], y, paintBody)
                    canvas.drawText(durationStr, logX[4], y, paintBody)
                    y += 6f
                    canvas.drawLine(margin, y, margin + contentWidth, y, paintLine)
                }
            }

            drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber, paintMuted, paintLine)
            document.finishPage(page)

            val savedUri = writeToDownloads(context, fileName, "application/pdf") { out ->
                document.writeTo(out)
            }
            document.close()

            Result.success(ExportResult(fileName, savedUri, "application/pdf"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportDailyReportCsv(
        context: Context,
        dateStr: String,
        adminName: String,
        services: List<Service>,
        queues: List<Queue>
    ): Result<ExportResult> {
        return try {
            val fileName = "Laporan_QueueLess_${dateStr}.csv"
            val summaryRows = buildSummaryRows(services, queues)
            val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

            val sb = StringBuilder()
            // UTF-8 BOM agar kolom terbuka rapi di Microsoft Excel
            sb.append('\uFEFF')
            sb.appendLine("LAPORAN PELAYANAN HARIAN QUEUELESS - UNIVERSITAS MALIKUSSALEH")
            sb.appendLine("Tanggal Laporan,${escapeCsv(dateStr)}")
            sb.appendLine("Petugas Admin,${escapeCsv(adminName.ifEmpty { "Admin" })}")
            sb.appendLine()

            sb.appendLine("REKAPITULASI PER JENIS LAYANAN")
            sb.appendLine("Kode Layanan,Nama Layanan,Total Antrean,Selesai,Dibatalkan,Antrean Aktif,Rata-Rata Waktu Layanan")
            for (row in summaryRows) {
                sb.appendLine(
                    listOf(
                        escapeCsv(row.kode),
                        escapeCsv(row.namaLayanan),
                        row.total.toString(),
                        row.selesai.toString(),
                        row.batal.toString(),
                        row.aktif.toString(),
                        escapeCsv(row.avgMinutesText)
                    ).joinToString(",")
                )
            }

            sb.appendLine()
            sb.appendLine("RINCIAN LOG ANTREAN HARIAN")
            sb.appendLine("Nomor Antrean,NIM,Nama Mahasiswa,Layanan,Status,Waktu Ambil,Waktu Dilayani,Waktu Selesai,Durasi Layanan")
            val serviceMap = services.associateBy { it.id }
            for (q in queues.sortedBy { it.nomorUrut }) {
                val ambilStr = q.waktuAmbil?.toDate()?.let { timeFormat.format(it) } ?: "-"
                val dilayaniStr = q.waktuDilayani?.toDate()?.let { timeFormat.format(it) } ?: "-"
                val selesaiStr = q.waktuSelesai?.toDate()?.let { timeFormat.format(it) } ?: "-"
                val durasiStr = formatQueueDuration(q, serviceMap[q.serviceId])
                sb.appendLine(
                    listOf(
                        escapeCsv(q.nomorAntrean),
                        escapeCsv(q.nimMahasiswa),
                        escapeCsv(q.namaMahasiswa),
                        escapeCsv(q.namaLayanan),
                        escapeCsv(q.status),
                        escapeCsv(ambilStr),
                        escapeCsv(dilayaniStr),
                        escapeCsv(selesaiStr),
                        escapeCsv(durasiStr)
                    ).joinToString(",")
                )
            }

            val bytes = sb.toString().toByteArray(Charsets.UTF_8)
            val savedUri = writeToDownloads(context, fileName, "text/csv") { out ->
                out.write(bytes)
            }

            Result.success(ExportResult(fileName, savedUri, "text/csv"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun buildSummaryRows(
        services: List<Service>,
        queues: List<Queue>
    ): List<ServiceSummaryRow> {
        val queuesByService = queues.groupBy { it.serviceId }
        val knownIds = services.map { it.id }.toSet()

        val rows = services.sortedBy { it.kodePrefix }.map { svc ->
            val svcQueues = queuesByService[svc.id].orEmpty()
            createRowForService(svc.kodePrefix, svc.namaLayanan, svc.estimasiMenit, svcQueues)
        }.toMutableList()

        // Antisipasi jika ada antrean hari ini dari layanan yang sudah dihapus
        queuesByService.filterKeys { it !in knownIds }.forEach { (_, orphanQueues) ->
            val sample = orphanQueues.firstOrNull()
            if (sample != null) {
                val prefix = sample.nomorAntrean.substringBefore("-", "-")
                rows.add(createRowForService(prefix, sample.namaLayanan, 10, orphanQueues))
            }
        }

        return rows
    }

    private fun createRowForService(
        kode: String,
        namaLayanan: String,
        fallbackEstimasi: Int,
        svcQueues: List<Queue>
    ): ServiceSummaryRow {
        val total = svcQueues.size
        val doneList = svcQueues.filter { it.status == "Selesai" }
        val batal = svcQueues.count { it.status == "Dibatalkan" }
        val aktif = svcQueues.count {
            it.status == "Menunggu" || it.status == "Dipanggil" || it.status == "Dilayani"
        }

        val durations = doneList.map { q ->
            computeDurationMinutes(q, fallbackEstimasi)
        }
        val avgRaw = if (durations.isNotEmpty()) durations.average() else null
        val avgText = if (avgRaw != null) {
            String.format(Locale.US, "%.1f menit", avgRaw)
        } else {
            "-"
        }

        return ServiceSummaryRow(
            kode = kode,
            namaLayanan = namaLayanan,
            total = total,
            selesai = doneList.size,
            batal = batal,
            aktif = aktif,
            avgMinutesText = avgText,
            avgMinutesRaw = avgRaw
        )
    }

    private fun computeDurationMinutes(queue: Queue, fallbackEstimasi: Int): Double {
        val endSec = queue.waktuSelesai?.seconds
        val startSec = queue.waktuDilayani?.seconds
            ?: queue.waktuDipanggil?.seconds
            ?: queue.waktuAmbil?.seconds
        if (endSec != null && startSec != null && endSec >= startSec) {
            val diffSec = endSec - startSec
            val mins = diffSec / 60.0
            return if (mins < 1.0) 1.0 else (mins * 10.0).roundToInt() / 10.0
        }
        return fallbackEstimasi.coerceAtLeast(1).toDouble()
    }

    private fun formatQueueDuration(queue: Queue, service: Service?): String {
        if (queue.status != "Selesai") return "-"
        val fallback = service?.estimasiMenit ?: 10
        val mins = computeDurationMinutes(queue, fallback)
        return String.format(Locale.US, "%.1f mnt", mins)
    }

    private fun drawFooter(
        canvas: Canvas,
        pageWidth: Int,
        pageHeight: Int,
        margin: Float,
        pageNumber: Int,
        paintMuted: Paint,
        paintLine: Paint
    ) {
        val footerY = pageHeight - 28f
        canvas.drawLine(margin, footerY - 12f, pageWidth - margin, footerY - 12f, paintLine)
        canvas.drawText(
            "Dokumen dihasilkan otomatis oleh aplikasi QueueLess • Halaman $pageNumber",
            margin,
            footerY,
            paintMuted
        )
    }

    private fun truncateText(text: String, maxLen: Int): String {
        return if (text.length <= maxLen) text else text.take(maxLen - 1) + "…"
    }

    private fun escapeCsv(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return "\"$clean\""
    }

    private fun writeToDownloads(
        context: Context,
        fileName: String,
        mimeType: String,
        writer: (OutputStream) -> Unit
    ): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Gagal membuat file di folder Download")

            resolver.openOutputStream(uri)?.use { out ->
                writer(out)
            }

            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, fileName)
            FileOutputStream(file).use { out ->
                writer(out)
            }
            Uri.fromFile(file)
        }
    }
}