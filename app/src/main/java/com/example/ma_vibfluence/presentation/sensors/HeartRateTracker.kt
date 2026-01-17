package com.example.ma_vibfluence.presentation.sensors

import android.content.Context
import androidx.health.services.client.HealthServices
import androidx.health.services.client.MeasureCallback
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.DataTypeAvailability
import androidx.health.services.client.data.DeltaDataType
import kotlinx.coroutines.guava.await
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

class HeartRateTracker(context: Context) {

    private val measureClient = HealthServices.getClient(context).measureClient
    private val latestBpm = AtomicReference<Int?>(null)

    private val callback = object : MeasureCallback {

        //Teilt mit, ob Herzfreqzenz-Daten verfügbar sind oder nicht
        override fun onAvailabilityChanged(
            dataType: DeltaDataType<*, *>,
            availability: Availability
        ) {
            if (availability is DataTypeAvailability) {
                //Wenn nicht verfügbar, wird der Wert gelöscht
                if (availability != DataTypeAvailability.AVAILABLE) {
                    latestBpm.set(null)
                }
            }
        }

        //Stellt den zuletzt bekannten Herzfrequenzwert bereit
        override fun onDataReceived(data: DataPointContainer) {
            val dp = data.getData(DataType.HEART_RATE_BPM).lastOrNull() ?: return

            val bpm = dp.value.roundToInt()
            android.util.Log.d("HR", "bpm=$bpm")
            latestBpm.set(bpm)
        }
    }

    //Startet die Herzfrequenzmessung über Health Service
    fun start() {
        latestBpm.set(null)
        measureClient.registerMeasureCallback(DataType.Companion.HEART_RATE_BPM, callback)
    }

    //Beendet die Herzfrequenzmessung über Health Service
    suspend fun stop() {
        measureClient
            .unregisterMeasureCallbackAsync(DataType.Companion.HEART_RATE_BPM, callback)
            .await()
    }

    //Gibt den zuletzt empfangenen Herzfrequenzwert zurück
    fun getLatestBpm(): Int? = latestBpm.get()
}