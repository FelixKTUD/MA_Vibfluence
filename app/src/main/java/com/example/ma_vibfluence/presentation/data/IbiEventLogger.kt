package com.example.ma_vibfluence.presentation.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class IbiEventLogger(
    private val context: Context,
    private val fileName: String = "ibi_events.csv"
) {
    private val buffer = mutableListOf<String>()
    private var headerWritten = false

    //Funktion prüft, ob CSV-Datei Spaltennamen besitzt. Falls nicht, werden diese hinzugefügt
    suspend fun ensureHeader() {
        withContext(Dispatchers.IO) {
            val file = context.getFileStreamPath(fileName)
            headerWritten = file.exists()
            if (!headerWritten) {
                context.openFileOutput(fileName, Context.MODE_APPEND).use { out ->
                    out.write(
                        "session,lap,timestamp_ms,elapsed_ms,ibi_ms,ibi_status\n".toByteArray()
                    )
                }
                headerWritten = true
            }
        }
    }

    //Funktion speichert Daten zwischen
    fun logIbi(
        session: Int,
        lap: Int,
        timestampMs: Long,
        elapsedMs: Long,
        ibiMs: Int,
        ibiStatus: Int
    ) {
        val sessionLabel = "session$session"
        val line = listOf(
            sessionLabel,
            lap.toString(),
            timestampMs.toString(),
            elapsedMs.toString(),
            ibiMs.toString(),
            ibiStatus.toString()
        ).joinToString(",")
        buffer.add(line)
    }

    //Funktion schreibt alle zwischengespeicherten Daten dauerhaft in CSV
    suspend fun flush() {
        if (buffer.isEmpty()) return
        val lines = buffer.toList()
        buffer.clear()

        withContext(Dispatchers.IO) {
            context.openFileOutput(fileName, Context.MODE_APPEND).use { out ->
                lines.forEach { out.write((it + "\n").toByteArray()) }
            }
        }
    }

    //Löscht alle zwischengespeicherten Daten
    fun clear() {
        buffer.clear()
    }
}