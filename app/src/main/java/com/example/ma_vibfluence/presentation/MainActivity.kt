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


class MainActivity : ComponentActivity() {

    private val requestBodySensors =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->

        }

    override fun onCreate(savedInstanceState: Bundle?) {


        super.onCreate(savedInstanceState)


        if (ContextCompat.checkSelfPermission(this, Manifest.permission.BODY_SENSORS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestBodySensors.launch(Manifest.permission.BODY_SENSORS)
        }

        setContent {

            MA_VibfluenceTheme {
                WearMainScreen()
            }
        }
    }
}


@Composable
fun WearMainScreen(viewModel: PlayerViewModel = viewModel()) {

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vibrationJob = remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val activeVibrator = remember { mutableStateOf<Vibrator?>(null)}

    // Wenn noch keine Session gewählt: Auswahl-Screen anzeigen und zurück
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
        //zeit oben => am ende muss das nicht mehr angezeigt werden!
//        Text(
//            text = formattedTime,
//            modifier = Modifier
//                .align(Alignment.TopCenter)
//                .padding(top = 12.dp)
//        )



        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Text(text = "Session ${uiState.session}")
            Spacer(Modifier.height(4.dp))

            Text(text = "${uiState.lap}. Runde")
            Spacer(Modifier.height(6.dp))

            if (uiState.isSessionFinished) {
                //nach runde 6
                Button(onClick = {
                    vibrateClick(context)       //vibration für buttonklick
                    activeVibrator.value?.cancel()      //vibrationsmuster stoppen
                    activeVibrator.value = null
                    viewModel.onRestartClicked()
                                 },
                    modifier = Modifier.width(120.dp)) {
                    Text("Neustart")
                }
            } else {

                Button(onClick = {
                    vibrateClick(context)       //vibration für buttonklick

                    // Start Button wird gedrückt
                    if (!uiState.isPlaying && uiState.session != null) {

                        val session = uiState.session!!
                        val lap = uiState.lap

                        val delayMs = when (session) {
                            1 -> 7500L  //delay nach start bis vibrationsmuster startet für session 1
                            2 -> 5500L  // für session 2
                            3 -> 8850L  // für session 3
                            4 -> 6000L  // für session 4
                            else -> 6000L
                        }
                        val pauseBetweenPatternsMs = 11000L // Pause zwischen Wiederholungen

                        // Runde starten
                        viewModel.onStartStopClicked()


                        //vibrationsloop starten
                        vibrationJob.value?.cancel()
                        vibrationJob.value = scope.launch {
                            delay(delayMs) // delay zwischen 6000 und 8850 millis

                            while (true) {
                                val current = viewModel.uiState.value

                                // Abbruchbedingung
                                if (!current.isPlaying || current.lap != lap) break

                                val pattern = patternForLap(session, lap)
                                vibratePattern(context, pattern)

                                // Wartezeit zwischen zwei Mustern
                                delay(pauseBetweenPatternsMs)
                            }
                        }



                    } else {
                        // Stop Button wird gedrückt
                        viewModel.onStartStopClicked()

                        // Vibrations-Loop beenden
                        vibrationJob.value?.cancel()
                        vibrationJob.value = null
//
                    }

                }) {
                    Text(if (uiState.isPlaying) "Stop" else "Start")
                }
            }


            }
        }
    }



fun formatMillis(millis: Long): String {
            val totalSeconds = millis / 1000
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            val ms = millis % 1000
            return String.format("%02d:%02d.%03d", minutes, seconds, ms)
        }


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
                40L,                       // sehr kurz
                VibrationEffect.DEFAULT_AMPLITUDE
            )
        )
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(40L)
    }
}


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
