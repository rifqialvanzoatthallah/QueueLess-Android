package com.example.queueless.model

import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.PropertyName
import java.util.Calendar

data class Service(
    val id: String = "",
    val namaLayanan: String = "",
    val kodePrefix: String = "",
    val deskripsi: String = "",
    val estimasiMenit: Int = 0,
    val kuotaHarian: Int = 0,
    val jamBuka: String = "08:00",
    val jamTutup: String = "16:00",
    @get:PropertyName("isAktif")
    @set:PropertyName("isAktif")
    var isAktif: Boolean = true,
    val antreanTerakhir: Int = 0,
    val tanggalTerakhir: String = ""
) {
    @Exclude
    fun isOpenNow(): Boolean {
        if (!isAktif) return false
        val openMin = parseMinutes(jamBuka) ?: return true
        val closeMin = parseMinutes(jamTutup) ?: return true

        val cal = Calendar.getInstance()
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        return if (closeMin > openMin) {
            nowMin in openMin until closeMin
        } else if (closeMin < openMin) {
            nowMin >= openMin || nowMin < closeMin
        } else {
            true
        }
    }

    private fun parseMinutes(timeStr: String): Int? {
        val parts = timeStr.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }
}