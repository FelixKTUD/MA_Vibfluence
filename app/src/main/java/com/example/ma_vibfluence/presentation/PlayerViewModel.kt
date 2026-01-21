package com.example.ma_vibfluence.presentation

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ma_vibfluence.presentation.data.CsvLogger
import com.example.ma_vibfluence.presentation.sensors.HeartRateTracker
import com.example.ma_vibfluence.presentation.sensors.MotionSensorTracker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.ma_vibfluence.presentation.data.IbiEventLogger
import com.example.ma_vibfluence.presentation.sensors.IbiEvent
import com.example.ma_vibfluence.presentation.sensors.IbiTracker
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat


data class PlayerUiState(
    val isPlaying: Boolean = false,
    val elapsedMillis: Long = 0L,
    val lap: Int = 1,
    val session: Int? = null,
    val isSessionFinished: Boolean = false
)


class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState

    private val logger = CsvLogger(application.applicationContext)

    private var lastTickMillis: Long? = null
    private var lapStartMillis: Long = 0L
    private var lastLoggedSecond = -1

    private val hrTracker = HeartRateTracker(application.applicationContext)
    private val motionTracker = MotionSensorTracker(application.applicationContext)

    private var samplerJob: kotlinx.coroutines.Job? = null

    private val ibiTracker = IbiTracker(application.applicationContext)
    private val ibiLogger = IbiEventLogger(application.applicationContext)

    private var hasBodySensorsPermission: Boolean = false


    //Initialisierung der Stoppuhr, die im Hintergrund läuft
    init {
        viewModelScope.launch {
            while (true) {
                delay(10L)
                val last = lastTickMillis
                if (_uiState.value.isPlaying && last != null) {
                    val now = System.currentTimeMillis()
                    lastTickMillis = now
                    _uiState.update {
                        it.copy(elapsedMillis = it.elapsedMillis + (now - last))
                    }
                }
            }
        }
    }

    //Funktion startet oder stoppt Tracking und Logging
    fun onStartStopClicked() {
        val state = _uiState.value
        if (state.isPlaying) {
            //Stoppt Sensor Tracking
            stopTracking()
            //Logdaten der aktuellen Runde werden abgespeichert
            viewModelScope.launch {
                logger.flushLap()
            }
            lastTickMillis = null
            //Prüft, ob maximale Rundenzahl erreicht ist
            if (state.lap >= 6) {
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        elapsedMillis = 0L,
                        lap = 1,
                        isSessionFinished = true
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        elapsedMillis = 0L,
                        lap = it.lap + 1
                    )
                }
            }
        } else {
            //Prüft, ob Bedinungen für Start gegeben sind
            if (!state.isSessionFinished && state.session != null) {
                lapStartMillis = System.currentTimeMillis()
                lastLoggedSecond = -1

                _uiState.update { it.copy(isPlaying = true) }
                lastTickMillis = lapStartMillis

                viewModelScope.launch {
                    //Prüft, ob CSV Header vorhanden ist
                    logger.startLapIfNeeded()
                    //Startet Sensor Tracking
                    startTracking()
                }
            }
        }
    }

    //Stoppt Tracking und löscht Logdaten aus vorheriger Session
    fun onRestartClicked() {
        //Stoppt Sensor Tracking
        stopTracking()

        _uiState.update {
            it.copy(
                session = null,
                isPlaying = false,
                elapsedMillis = 0L,
                lap = 1,
                isSessionFinished = false
            )
        }
        lastTickMillis = null
        lastLoggedSecond = -1
        logger.clear()
        ibiLogger.clear()
    }


    //Startet Sensoren
    private fun startTracking() {

        val ctx = getApplication<Application>()

        val heartPerm = if (Build.VERSION.SDK_INT >= 36)
            "android.permission.health.READ_HEART_RATE"
        else
            Manifest.permission.BODY_SENSORS

        val hasHeartPermission =
            ContextCompat.checkSelfPermission(ctx, heartPerm) == PackageManager.PERMISSION_GRANTED

        if (!hasHeartPermission) {
            android.util.Log.e("TRACKING", "Heart permission missing ($heartPerm) – abort startTracking()")
            return
        }

        //Startet Bewegungssensoren
        motionTracker.start()
        viewModelScope.launch { runCatching { hrTracker.start() } }
        //Stellt sicher, dass CSV-Header existieren
        viewModelScope.launch {
            logger.startLapIfNeeded()
            ibiLogger.ensureHeader()
        }
        //Startet IBI Event Stream
        ibiTracker.start { event: IbiEvent ->
            val state = _uiState.value
            val session = state.session ?: return@start
            if (!state.isPlaying) return@start
            val nowMs = event.timestampMs
            val elapsedMs = nowMs - lapStartMillis
            //IBI-Wert muss gültigen Wert annehmen
            if (event.ibiMs != 0) {
                ibiLogger.logIbi(
                    session = session,
                    lap = state.lap,
                    timestampMs = nowMs,
                    elapsedMs = elapsedMs,
                    ibiMs = event.ibiMs,
                    ibiStatus = event.status
                )
                //Logdaten der aktuellen Runde werden abgespeichert
                viewModelScope.launch {
                    ibiLogger.flush()
                }
            }
        }
        samplerJob?.cancel()
        samplerJob = viewModelScope.launch {
            while (true) {
                //Prüft alle 250ms, ob neue Sekunde anbricht
                delay(250L)

                val state = _uiState.value
                if (!state.isPlaying) continue
                val session = state.session ?: continue

                //Berechnet die seit Rundenbeginn vergangene Zeit in Sekunden
                val elapsedSec = ((System.currentTimeMillis() - lapStartMillis) / 1000).toInt()
                //Verhindert mehrfaches Logging innerhalb einer Sekunde
                if (elapsedSec == lastLoggedSecond) continue
                lastLoggedSecond = elapsedSec

                val nowMs = System.currentTimeMillis()
                val bpm = hrTracker.getLatestBpm()
                val acc = motionTracker.getLatestAcc()
                val gyro = motionTracker.getLatestGyro()
                val rot = motionTracker.getLatestRot()
                //Schreibt Daten in CSV-Datei
                logger.logSample(
                    session = state.session,
                    lap = state.lap,
                    timestampMs = nowMs,
                    tSeconds = elapsedSec,
                    heartRateBpm = bpm,
                    acc = acc,
                    gyro = gyro,
                    rot = rot
                )
            }
        }
    }

    //Stoppt Sensoren
    private fun stopTracking() {

        samplerJob?.cancel()
        samplerJob = null

        //Stoppt Bewegungssensoren
        motionTracker.stop()
        viewModelScope.launch { runCatching { hrTracker.stop() } }

        //Stoppt IBI Tracker
        runCatching { ibiTracker.stop() }

        //Speichert Daten der aktuellen Runde in CSV-Datei
        viewModelScope.launch {
            logger.flushLap()
            ibiLogger.flush()
        }

    }

    //Funktion, welche die aktive Stizung festlegt
    fun selectSession(session: Int) {
        require(session in 1..4)
        _uiState.update {
            it.copy(
                session = session,
                isPlaying = false,
                elapsedMillis = 0L,
                lap = 1,
                isSessionFinished = false
            )
        }
        lastTickMillis = null
        lastLoggedSecond = -1
        logger.clear()
        ibiLogger.clear()
    }


    fun setBodySensorsPermissionGranted(granted: Boolean) {
        hasBodySensorsPermission = granted
    }

}


