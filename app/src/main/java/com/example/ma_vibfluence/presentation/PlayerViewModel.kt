package com.example.ma_vibfluence.presentation

import android.app.Application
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
import android.os.PowerManager


data class PlayerUiState(
    val isPlaying: Boolean = false,
    val elapsedMillis: Long = 0L,
    val lap: Int = 1,
    val session: Int? = null,   // am anfang noch nicht gewählt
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


    init {
        // Timer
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

    fun onStartStopClicked() {
        val state = _uiState.value

        if (state.isPlaying) {
            // Stop sensort tracking
            stopTracking()


            viewModelScope.launch {
                logger.flushLap()
            }

            lastTickMillis = null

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
            // Start
            if (!state.isSessionFinished && state.session != null) {
                lapStartMillis = System.currentTimeMillis()
                lastLoggedSecond = -1



                _uiState.update { it.copy(isPlaying = true) }
                lastTickMillis = lapStartMillis

                viewModelScope.launch {
                    logger.startLapIfNeeded() // sicherstellen dass header da ist
                    startTracking() //dann samples erzeugen

                }




            }
        }
    }

    fun onRestartClicked() {
        _uiState.update {
            it.copy(
                isPlaying = false,
                elapsedMillis = 0L,
                lap = 1,
                isSessionFinished = false
            )
        }
        lastTickMillis = null
        logger.clear()
    }


    private fun startTracking() {
        // Sensoren starten
        motionTracker.start()
        viewModelScope.launch { runCatching { hrTracker.start() } }

        samplerJob?.cancel()
        samplerJob = viewModelScope.launch {
            while (true) {
                delay(250L)     //alle 250millisek wird geprüft ob neue sekunde ambricht

                val state = _uiState.value
                if (!state.isPlaying) continue
                val session = state.session ?: continue

                val elapsedSec = ((System.currentTimeMillis() - lapStartMillis) / 1000).toInt()
                if (elapsedSec == lastLoggedSecond) continue
                lastLoggedSecond = elapsedSec       //einmal pro sekunde wird geloggt

                val bpm = hrTracker.getLatestBpm()
                val acc = motionTracker.getLatestAcc()
                val gyro = motionTracker.getLatestGyro()
                val rot = motionTracker.getLatestRot()


                logger.logSample(
                    session = state.session,
                    lap = state.lap,
                    tSeconds = elapsedSec,
                    heartRateBpm = bpm,
                    acc = acc,
                    gyro = gyro,
                    rot = rot
                )
            }
        }
    }

    private fun stopTracking() {
        //sensor tracking stoppen
        samplerJob?.cancel()
        samplerJob = null

        motionTracker.stop()
        viewModelScope.launch { runCatching { hrTracker.stop() } }
    }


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
    }

}


