package id.musikku.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun AudioEqualizerSettingsCard(
    engine: DesktopAudioEngine,
    enabled: Boolean,
    gains: List<Float>,
    onSettingsChanged: (Boolean, List<Float>) -> Boolean,
) {
    val scope = rememberCoroutineScope()
    var draftEnabled by remember(enabled, gains) { mutableStateOf(enabled) }
    var draftGains by remember(enabled, gains) { mutableStateOf(gains) }
    var applying by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun applySettings(nextEnabled: Boolean, nextGains: List<Float>) {
        if (applying) return
        applying = true
        notice = null
        error = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    engine.setEqualizer(nextEnabled, nextGains)
                }
                if (onSettingsChanged(nextEnabled, nextGains)) {
                    draftEnabled = nextEnabled
                    draftGains = nextGains
                    notice = "Equalizer berhasil diterapkan."
                } else {
                    withContext(Dispatchers.IO) {
                        engine.setEqualizer(enabled, gains)
                    }
                    draftEnabled = enabled
                    draftGains = gains
                    error = "Equalizer tidak dapat disimpan. Pengaturan sebelumnya dipulihkan."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                draftEnabled = enabled
                draftGains = gains
                error = failure.message ?: "Equalizer tidak dapat diterapkan."
            } finally {
                applying = false
            }
        }
    }

    LaunchedEffect(enabled, gains) {
        draftEnabled = enabled
        draftGains = gains
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.46f),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Equalizer 10-band", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "Atur bass, mid, dan treble untuk output speaker, headphone, atau USB DAC.",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = draftEnabled,
                    enabled = !applying,
                    onCheckedChange = { applySettings(it, draftGains) },
                )
            }

            Text(
                if (draftEnabled) "Equalizer aktif" else "Equalizer nonaktif",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                DesktopEqualizer.PRESETS.forEach { (name, preset) ->
                    FilterChip(
                        selected = draftGains == preset,
                        enabled = !applying,
                        onClick = { applySettings(draftEnabled, preset) },
                        label = { Text(name, fontSize = 9.sp) },
                    )
                }
            }

            DesktopEqualizer.FREQUENCIES_HZ.forEachIndexed { index, frequency ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.width(58.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            formatFrequency(frequency),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text("Hz", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Slider(
                        modifier = Modifier.weight(1f),
                        value = draftGains[index],
                        onValueChange = { value ->
                            draftGains = draftGains.toMutableList().also {
                                it[index] = (value * 2f).toInt() / 2f
                            }
                        },
                        onValueChangeFinished = {
                            applySettings(draftEnabled, draftGains)
                        },
                        valueRange = DesktopEqualizer.MIN_GAIN_DB..DesktopEqualizer.MAX_GAIN_DB,
                        steps = 47,
                        enabled = !applying,
                    )
                    Text(
                        formatGain(draftGains[index]),
                        modifier = Modifier.width(52.dp),
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    )
                }
            }

            Text(
                "Gain positif dapat menyebabkan clipping. Turunkan volume jika suara mulai pecah.",
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = false,
                    enabled = !applying && draftGains != DesktopEqualizer.FLAT_GAINS,
                    onClick = { applySettings(draftEnabled, DesktopEqualizer.FLAT_GAINS) },
                    label = { Text("Reset flat", fontSize = 9.sp) },
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "−12 hingga +12 dB · perubahan diterapkan ke kedua pemutar.",
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
            notice?.let { Text(it, color = MaterialTheme.colorScheme.primary, fontSize = 10.sp) }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 10.sp) }
        }
    }
}

private fun formatFrequency(value: Float): String =
    if (value >= 1_000f) {
        val khz = value / 1_000f
        if (khz == khz.toInt().toFloat()) khz.toInt().toString() + "k" else khz.toString() + "k"
    } else if (value == value.toInt().toFloat()) {
        value.toInt().toString()
    } else {
        value.toString()
    }

private fun formatGain(value: Float): String =
    (if (value > 0f) "+" else "") + "%.1f".format(Locale.US, value) + " dB"
