package com.example.ma_vibfluence.presentation.sensors

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.samsung.android.service.health.tracking.ConnectionListener
import com.samsung.android.service.health.tracking.HealthTracker
import com.samsung.android.service.health.tracking.HealthTrackerException
import com.samsung.android.service.health.tracking.HealthTrackingService
import com.samsung.android.service.health.tracking.data.DataPoint
import com.samsung.android.service.health.tracking.data.HealthTrackerType
import com.samsung.android.service.health.tracking.data.ValueKey

class IbiTracker(private val context: Context) {

    private var service: HealthTrackingService? = null
    private var tracker: HealthTracker? = null

    private var onIbiEvent: ((IbiEvent) -> Unit)? = null

    private val connectionListener = object : ConnectionListener {
        //Funktion wird aufgerufen, wenn die Verbindung zum Samsung Health Service erfolgreich hergestellt wurde
        override fun onConnectionSuccess() {
//            try {
//                tracker = service!!.getHealthTracker(HealthTrackerType.HEART_RATE_CONTINUOUS)        //HEART_RATE_CONTINUOUS
//                tracker!!.setEventListener(eventListener)
//                Log.d("IBI", "Samsung service connected. Creating HEART_RATE_CONTINUOUS tracker…")
//            } catch (t: Throwable) {
//                Log.e("IBI", "Tracker init failed: ${t.message}", t)
//            }
//        }
            try {
                tracker = service!!.getHealthTracker(
                    HealthTrackerType.HEART_RATE_CONTINUOUS
                )

                try {
                    tracker!!.setEventListener(eventListener)
                    Log.d("IBI", "IBI tracker listener registered successfully")
                } catch (e: SecurityException) {
                    Log.e(
                        "IBI",
                        "SecurityException while registering IBI listener – Samsung consent missing?",
                        e
                    )
                }

            } catch (t: Throwable) {
                Log.e("IBI", "Tracker init failed: ${t.message}", t)
            }
        }


        //Funktion wird aufgerufen, wenn die Verbindung zum Samsung Health Service fehlschlägt
        override fun onConnectionFailed(exception: HealthTrackerException) {
            Log.e("IBI", "Connection failed: ${exception.errorCode} / ${exception.message}")
        }

        //Funktion wird aufgerufen, wenn die Verbindung zum Samsung Health Service beendet wird
        override fun onConnectionEnded() = Unit
    }

    //Funktion konvertiert unterschiedliche Datentypen einhetlich in Ganzzahlen
    private fun asIntList(v: Any?): List<Int> = when (v) {
        is IntArray -> v.toList()
        is LongArray -> v.map { it.toInt() }
        is ShortArray -> v.map { it.toInt() }
        is Array<*> -> v.mapNotNull { (it as? Number)?.toInt() }
        is List<*> -> v.mapNotNull { (it as? Number)?.toInt() }
        else -> emptyList()
    }

    //Listener empfängt ereignisbasiert Daten vom Samsung Health Service, sobald neue Werte verfügbar sind
    private val eventListener = object : HealthTracker.TrackerEventListener {
        override fun onDataReceived(dataPoints: MutableList<DataPoint>) {

            Log.d("IBI", "onDataReceived points=${dataPoints.size}")
            val wallClockMs = System.currentTimeMillis()

            //Iteriert über alle empfangenen Datapoint-Objekte, da jeder Datapoint IBI-Werte enthalten kann
            for (dp in dataPoints) {

                //Liest die Liste der IBI-Werte aus Datenpunkt
                val ibiValuesAny = runCatching {
                    dp.getValue(ValueKey.HeartRateSet.IBI_LIST) as Any
                }.getOrNull()
                //Analog wird zugehöriger Statuscode der IBI-Werte extrahiert
                val ibiStatusesAny = runCatching {
                    dp.getValue(ValueKey.HeartRateSet.IBI_STATUS_LIST) as Any
                }.getOrNull()

                val ibiValues = asIntList(ibiValuesAny)
                val ibiStatuses = asIntList(ibiStatusesAny)

                //DEBUG: Überprüfung, ob Daten ankommen
                android.util.Log.d("IBI", "ibiValues=${ibiValues.size}, ibiStatuses=${ibiStatuses.size}, rawTypes=${ibiValuesAny?.javaClass?.name}/${ibiStatusesAny?.javaClass?.name}")
                if (ibiValues.isNotEmpty()) {
                    Log.d("IBI", "first IBI=${ibiValues[0]} status=${ibiStatuses.getOrNull(0)}")
                } else {
                    Log.d("IBI", "no IBI in this callback")
                }

                //Stellt sicher, dass IBI-Wert und Statuswert paarweise verarbeitet werden
                val n = minOf(ibiValues.size, ibiStatuses.size)
                for (i in 0 until n) {
                    val ibi = ibiValues[i]
                    val st = ibiStatuses[i]

                    //Überprüft, ob der IBI-Wert innerhalb eines realistischen Bereichs liegt (entspricht grob 50-130BPM)
                    val plausible = ibi in 450..1200

                    //Filtert gültige IBI-Werte
                    if (st >= 0 && ibi != 0 && plausible) {
                        onIbiEvent?.invoke(IbiEvent(timestampMs = wallClockMs, ibiMs = ibi, status = st))
                    } else if (ibi != 0) {
                        Log.d("IBI", "discard IBI=$ibi status=$st plausible=$plausible")
                    }
                }
            }
        }

        override fun onFlushCompleted() = Unit
        override fun onError(trackerError: HealthTracker.TrackerError?) {
            Log.e("IBI", "Tracker error: $trackerError")
        }
    }

    //Funktion startet IBI-Erfassung
    fun start(onEvent: (IbiEvent) -> Unit) {
        onIbiEvent = onEvent
        service = HealthTrackingService(connectionListener, context)
        service!!.connectService()
    }

    //Funktion beendet IBI-Erfassung
    fun stop() {
        onIbiEvent = null
        runCatching { tracker?.unsetEventListener() }
        tracker = null
        runCatching { service?.disconnectService() }
        service = null
    }
}