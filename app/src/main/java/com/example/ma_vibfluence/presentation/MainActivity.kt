/* While this template provides a good starting point for using Wear Compose, you can always
 * take a look at https://github.com/android/wear-os-samples/tree/main/ComposeStarter to find the
 * most up to date changes to the libraries and their usages.
 */

package com.example.ma_vibfluence.presentation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.Text
import com.example.ma_vibfluence.presentation.theme.MA_VibfluenceTheme
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

import com.samsung.android.service.health.tracking.ConnectionListener
import com.samsung.android.service.health.tracking.HealthTrackerException
import com.samsung.android.service.health.tracking.HealthTrackingService
import com.samsung.android.service.health.tracking.data.HealthTrackerType

import androidx.activity.viewModels


class MainActivity : ComponentActivity() {

    override fun onResume() {
        super.onResume()
        Log.d("LIFECYCLE", "MainActivity resumed – sensors allowed")
    }

    override fun onPause() {
        super.onPause()
        Log.d("LIFECYCLE", "MainActivity paused – sensors may be blocked")
    }

    //CAPABILITY CHECK: Prüfen, ob Smartwatch Zugriff auf IBI-Daten hat
    private val ibiSupportedState = mutableStateOf<Boolean?>(null)
    //CAPABILITY CHECK
    private val ibiCheckErrorState = mutableStateOf<String?>(null)

    //CAPABILITY CHECK: Samsung Health Tracking Service
    private var healthTrackingService: HealthTrackingService? = null

    private val playerViewModel: PlayerViewModel by viewModels()

    private val requiredPermissions = buildList {
        // API 36+ (Wear OS 6 / One UI 8 Watch): neue Health-Permission
        if (Build.VERSION.SDK_INT >= 36) {
            add("android.permission.health.READ_HEART_RATE")
        } else {
            add(Manifest.permission.BODY_SENSORS)
        }

        // kannst du drin lassen, falls du sie brauchst
        add(Manifest.permission.ACTIVITY_RECOGNITION)
    }

    //CAPABILITY CHECK
//    private val requestBodySensors =
//        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
//            if (granted) {
//                runIbiCapabilityCheck()
//            } else {
//                ibiCheckErrorState.value = "BODY_SENSORS permission denied"
//                ibiSupportedState.value = false
//            }
//
//        }

    private val requestPermissions =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { result ->
            val heartPerm = if (Build.VERSION.SDK_INT >= 36)
                "android.permission.health.READ_HEART_RATE"
            else
                Manifest.permission.BODY_SENSORS

            val grantedHeart = result[heartPerm] == true

            if (grantedHeart) {
                runIbiCapabilityCheck()
            } else {
                Log.e("PERM", "Heart permission denied: $heartPerm result=$result")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        //Display bleibt eingeschaltet
        window.addFlags(
            android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )
        //Prüft, ob Berechtigung zur Nutzung von Bodysensoren (Bewegungssensor, Gyroskop, Rotation) erteilt wurde
//        if (ContextCompat.checkSelfPermission(this, Manifest.permission.BODY_SENSORS)
//            != PackageManager.PERMISSION_GRANTED
//        ) {
//            requestBodySensors.launch(Manifest.permission.BODY_SENSORS)
//        } else {
//            //CAPABILITY CHECK
//            runIbiCapabilityCheck()
//        }

        val missing = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        playerViewModel.setBodySensorsPermissionGranted(missing.isEmpty())

        if (missing.isNotEmpty()) {
            requestPermissions.launch(missing.toTypedArray())
        } else {
            runIbiCapabilityCheck()
        }

        setContent {

            MA_VibfluenceTheme {
                WearMainScreen()
            }
        }
    }
    //CAPABILITY CHECK
    override fun onDestroy() {
        super.onDestroy()

        runCatching { healthTrackingService?.disconnectService() }
        healthTrackingService = null
    }

    //CAPABILITY CHECK
    private fun runIbiCapabilityCheck() {
        ibiSupportedState.value = null
        ibiCheckErrorState.value = null

        val listener = object : ConnectionListener {
            override fun onConnectionSuccess() {
                try {
                    val supported =
                        healthTrackingService!!
                            .getTrackingCapability()
                            .supportHealthTrackerTypes

                    val hasIbi = supported.contains(HealthTrackerType.HEART_RATE_CONTINUOUS)

                    Log.d("IBI", "Supported trackers: $supported")
                    Log.d("IBI", "HEART_RATE_CONTINUOUS supported=$hasIbi")

                    ibiSupportedState.value = hasIbi
                    Log.d("IBI", "ibiSupportedState=${ibiSupportedState.value}, error=${ibiCheckErrorState.value}")
                } catch (t: Throwable) {
                    ibiSupportedState.value = false
                    ibiCheckErrorState.value = "Capability read failed: ${t.message}"
                } finally {
                    runCatching { healthTrackingService?.disconnectService() }
                }
            }
            //CAPABILITY CHECK
            override fun onConnectionEnded() {
            }

            //CAPABILITY CHECK
            override fun onConnectionFailed(exception: HealthTrackerException) {
                ibiSupportedState.value = false

                if (exception.hasResolution()) {
                    ibiCheckErrorState.value =
                        "Samsung Health Platform missing/old. Prompting user to update..."

                    runCatching { exception.resolve(this@MainActivity) }
                        .onFailure { err ->
                            ibiCheckErrorState.value =
                                "Resolution failed: ${err.message}"
                        }
                } else {
                    ibiCheckErrorState.value =
                        "Connection failed: ${exception.errorCode} / ${exception.message}"
                }
            }
        }

        //CAPABILITY CHECK
        healthTrackingService = HealthTrackingService(listener, this)
        runCatching { healthTrackingService?.connectService() }
            .onFailure { err ->
                ibiSupportedState.value = false
                ibiCheckErrorState.value = "connectService failed: ${err.message}"
            }
    }
}



//Haupt Composable der Wear-OS App
@Composable
fun WearMainScreen(viewModel: PlayerViewModel = viewModel()) {

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vibrationJob = remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val activeVibrator = remember { mutableStateOf<Vibrator?>(null)}

    //Falls keine Sitzung ausgewählt wird, wird Session-Liste angezeigt
    if (uiState.session == null) {
        SessionSelectionScreen(
            onSelected = { session ->
                vibrateClick(context)
                viewModel.selectSession(session)
            }
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF101010)),
        contentAlignment = Alignment.Center
    ) {

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            //Zeigt die aktuell gewählte Sitzung als Text an
            Text(text = "Session ${uiState.session}")
            Spacer(Modifier.height(4.dp))

            //Zeigt die aktuelle Runde an
            Text(text = "${uiState.lap}. Runde")
            Spacer(Modifier.height(6.dp))

            //Prüft, ob Sitzung abgeschlossen ist
            if (uiState.isSessionFinished) {

                Button(onClick = {
                    //Löst eine kurze haptische Rückmeldung aus
                    vibrateClick(context)


                    //Stoppt Sensor-Tracking und Logging
                    viewModel.onRestartClicked()
                                 },
                    //Button wird mit "Neustart" beschriftet
                    modifier = Modifier.width(120.dp)) {
                    Text("Neustart")
                }
            } else {
                //Start-Button
                Button(onClick = {
                    //Löst eine kurze haptische Rückmeldung aus
                    vibrateClick(context)
                    //Überprüft, ob aktuell keine Wiedergabe aktiv ist und zuvor eine gültige Sitzung ausgewählt wurde
                    if (!uiState.isPlaying && uiState.session != null) {

                        val session = uiState.session!!
                        val lap = uiState.lap
                        //Definiert eine sessionabhängige Verzögerungszeit in ms
                        val delayMs = when (session) {
                            1 -> 7500L      //Verzögerung von 7500ms bis zum Start des Vibrationsmusters in Session 1
                            2 -> 5500L      //Verzögerung von 5500ms bis zum Start des Vibrationsmusters in Session 2
                            3 -> 8850L      //Verzörgerung von 8850ms bis zum Start des Vibrationsmusters in Session 3
                            4 -> 6000L      //Verzögerung von 6000ms bis zum Start des Vibrationsmusters in Session 4
                            else -> 6000L   //Stellt eine Verzögerung für unerwartete Werte dar
                        }

                        val pauseBetweenPatternsMs = 11000L
                        //Startet Sensor-Tracking und Logging
                        viewModel.onStartStopClicked()

                        vibrationJob.value?.cancel()
                        vibrationJob.value = scope.launch {
                            delay(delayMs)

                            while (true) {
                                val current = viewModel.uiState.value
                                //Beendet die Endlosschleife, sobald die Wiedergabe gestoppt wird oder sich die Runde ändert
                                if (!current.isPlaying || current.lap != lap) break
                                //Ermittelt das zur aktuellen Session und Runde passende Vibrationsmuster
                                val pattern = patternForLap(session, lap)
                                //Das ermittelte Vibrationsmuster wird abgespielt
                                vibratePattern(context, pattern)
                                //Pausiert die Routine um vorher festgelegte Zeit
                                delay(pauseBetweenPatternsMs)
                            }
                        }
                    } else {
                        //Stoppt Sensor-Tracking und Logging
                        viewModel.onStartStopClicked()

                        //Beendet gegebenenfalls eine zuvor laufendes Vibrationsmuster
                        vibrationJob.value?.cancel()
                        vibrationJob.value = null
                    }
                }) {
                    //Legt Button-Beschriftung anhand des UI-Zustands fest: isPlaying == true -> "Stop", isPlaying == false -> "Start"
                    Text(if (uiState.isPlaying) "Stop" else "Start")
                }
            }


            }
        }
    }


//Hilfsfunktion, die eine kurze haptische Rückmeldung auslöst
fun vibrateClick(context: Context) {
    val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = context.getSystemService(VibratorManager::class.java)
        vm.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    if (!vibrator.hasVibrator()) return

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.vibrate(
            VibrationEffect.createOneShot(
                40L,
                VibrationEffect.DEFAULT_AMPLITUDE
            )
        )
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(40L)
    }
}


//Stellt Sessions im Listenlayout dar
@Composable
fun SessionSelectionScreen(onSelected: (Int) -> Unit) {

    val sessions = listOf(1, 2, 3, 4)

    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize()
            .background(Color(0xFF1E1E1E)),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        item {
            Text(
                text = "Session wählen",
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        items(sessions.size) { index ->
            Button(
                onClick = { onSelected(sessions[index]) },
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .padding(vertical = 4.dp)
            ) {
                Text("Session ${sessions[index]}")
            }
        }
    }
}
