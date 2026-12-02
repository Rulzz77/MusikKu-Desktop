package id.musikku.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.musikku.desktop.playback.SleepTimerController

@Composable
internal fun SleepTimerDialog(
    currentMinutes: Int?,
    afterTrack: Boolean,
    onDismiss: () -> Unit,
    onStart: (Int) -> Unit,
    onAfterTrack: () -> Unit,
    onCancel: () -> Unit,
) {
    var selectedMinutes by remember(currentMinutes, afterTrack) {
        mutableIntStateOf(currentMinutes ?: 30)
    }
    val sliderModel = remember { SleepTimerController() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Sleep Timer", fontWeight = FontWeight.Bold, fontSize = 19.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "MusikKu akan menghentikan pemutaran sesuai pilihanmu.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SleepTimerController.PRESETS.forEach { minutes ->
                        FilterChip(
                            selected = selectedMinutes == minutes && !afterTrack,
                            onClick = { selectedMinutes = minutes },
                            label = { Text("${minutes} m", fontSize = 10.sp) },
                        )
                    }
                }
                Text(
                    "Durasi khusus: ${selectedMinutes / 60} jam ${selectedMinutes % 60} menit",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Slider(
                    value = selectedMinutes.toFloat(),
                    onValueChange = {
                        selectedMinutes = sliderModel.minutesAt(
                            (it - SleepTimerController.STEP_MINUTES) /
                                (SleepTimerController.MAX_MINUTES - SleepTimerController.STEP_MINUTES),
                        )
                    },
                    valueRange = SleepTimerController.STEP_MINUTES.toFloat()..
                        SleepTimerController.MAX_MINUTES.toFloat(),
                    steps = (SleepTimerController.MAX_MINUTES - SleepTimerController.STEP_MINUTES) /
                        SleepTimerController.STEP_MINUTES - 1,
                )
                Spacer(Modifier.height(2.dp))
                TextButton(
                    onClick = onAfterTrack,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (afterTrack) "Aktif: berhenti setelah lagu selesai"
                        else "Berhenti setelah lagu selesai",
                        fontSize = 10.sp,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onStart(selectedMinutes) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text("Mulai timer", fontSize = 11.sp)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onCancel) { Text("Matikan", fontSize = 10.sp) }
                TextButton(onClick = onDismiss) { Text("Tutup", fontSize = 10.sp) }
            }
        },
    )
}
