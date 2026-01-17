package com.example.ma_vibfluence.presentation.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.ma_vibfluence.presentation.model.Vec3
import com.example.ma_vibfluence.presentation.model.RotQuat

class CsvLogger(
    private val context: Context,
    private val fileName: String = "results.csv"
) {

    private val buffer = mutableListOf<String>()
    private var headerWritten = false

    //Funktion prüft, ob CSV-Datei Spaltennamen besitzt. Falls nicht, werden diese hinzugefügt
    suspend fun startLapIfNeeded() {
        withContext(Dispatchers.IO) {
            val file = context.getFileStreamPath(fileName)
            headerWritten = file.exists()

            if (!headerWritten) {
                context.openFileOutput(fileName, Context.MODE_APPEND).use { out ->
                    out.write(
                        "session,lap,timestamp_ms,t_seconds,heart_rate_bpm,acc_x,acc_y,acc_z,gyro_x,gyro_y,gyro_z,rot_x,rot_y,rot_z,rot_w\n".toByteArray()
                    )
                }
                headerWritten = true
            }
        }
    }

    //Funktion speichert Daten zwischen
    fun logSample(
        session: Int,
        lap: Int,
        timestampMs: Long,
        tSeconds: Int,
        heartRateBpm: Int?,
        acc: Vec3?,
        gyro: Vec3?,
        rot: RotQuat?
    ) {
        val sessionLabel = "session$session"
        fun i(v: Int?) = v?.toString() ?: ""
        fun f(v: Float?) = v?.toString() ?: ""

        val line = listOf(
            sessionLabel,
            lap.toString(),
            timestampMs.toString(),
            tSeconds.toString(),
            i(heartRateBpm),
            f(acc?.x), f(acc?.y), f(acc?.z),
            f(gyro?.x), f(gyro?.y), f(gyro?.z),
            f(rot?.x), f(rot?.y), f(rot?.z), f(rot?.w)
        ).joinToString(",")
        buffer.add(line)
    }

    //Funktion schreibt alle zwischengespeicherten Daten dauerhaft in CSV
    suspend fun flushLap() {
        if (buffer.isEmpty()) return

        val linesToWrite = buffer.toList()
        buffer.clear()

        withContext(Dispatchers.IO) {
            context.openFileOutput(fileName, Context.MODE_APPEND).use { out ->
                linesToWrite.forEach {
                    out.write((it + "\n").toByteArray())
                }
            }
        }
    }

    //Löscht alle zwischengespeicherten Daten
    fun clear() {
        buffer.clear()
    }
}