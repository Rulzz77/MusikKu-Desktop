package id.musikku.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AudioOutputSettingsCard(
    engine: DesktopAudioEngine,
    selectedDeviceId: String,
    onDeviceSelected: (String) -> Boolean,
) {
    val scope = rememberCoroutineScope()
    var devices by remember(engine) { mutableStateOf<List<DesktopAudioOutputDevice>>(emptyList()) }
    var loading by remember(engine) { mutableStateOf(true) }
    var applying by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun reloadDevices() {
        loading = true
        error = null
        try {
            devices = withContext(Dispatchers.IO) { engine.availableAudioOutputDevices() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = failure.message ?: "Perangkat audio tidak dapat dibaca dari MPV."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(engine) {
        reloadDevices()
    }

    val selected = devices.firstOrNull { it.id == selectedDeviceId }
    val selectedLabel = selected?.displayName
        ?: if (selectedDeviceId == DesktopAudioOutputDevice.DEFAULT_ID) {
            "System default"
        } else {
            "Saved device is unavailable"
        }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.46f),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "Perangkat output audio",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
            )
            Text(
                "Pilih speaker, headphone, HDMI, atau USB DAC yang terdeteksi oleh Windows/MPV.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        selectedLabel,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                    )
                    if (selected != null && selected.id != DesktopAudioOutputDevice.DEFAULT_ID) {
                        Text(
                            selected.description,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        scope.launch { reloadDevices() }
                    },
                    enabled = !loading && !applying,
                ) {
                    Text("Muat ulang")
                }
            }

            if (!loading && devices.size == 1 && devices.single().id == DesktopAudioOutputDevice.DEFAULT_ID) {
                Text(
                    "MPV hanya melaporkan perangkat output sistem utama. Sambungkan USB DAC lalu tekan Muat ulang.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 9.sp,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Box {
                    Button(
                        onClick = { expanded = true },
                        enabled = !loading && !applying && devices.isNotEmpty(),
                    ) {
                        Text("Pilih perangkat")
                    }
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                    ) {
                        devices.forEach { device ->
                            DropdownMenuItem(
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(device.displayName, fontWeight = FontWeight.SemiBold)
                                        if (device.id != DesktopAudioOutputDevice.DEFAULT_ID) {
                                            Text(
                                                device.description,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    expanded = false
                                    if (device.id == selectedDeviceId) return@DropdownMenuItem
                                    scope.launch {
                                        applying = true
                                        notice = null
                                        error = null
                                        try {
                                            withContext(Dispatchers.IO) {
                                                engine.setAudioOutputDevice(device.id)
                                            }
                                            if (!onDeviceSelected(device.id)) {
                                                withContext(Dispatchers.IO) {
                                                    engine.setAudioOutputDevice(selectedDeviceId)
                                                }
                                                error = "Pengaturan tidak dapat disimpan. Output sebelumnya dipulihkan."
                                            } else {
                                                notice = "Output audio berhasil diubah."
                                            }
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (failure: Exception) {
                                            error = failure.message ?: "Perangkat audio tidak dapat diterapkan."
                                        } finally {
                                            applying = false
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
                if (loading || applying) {
                    Spacer(Modifier.width(10.dp))
                    CircularProgressIndicator(modifier = Modifier.padding(4.dp), strokeWidth = 2.dp)
                }
            }

            Text(
                "USB DAC akan muncul di daftar saat driver Windows dan MPV mendeteksinya. Mengganti perangkat dapat membuat output audio tersambung ulang.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 9.sp,
            )
            notice?.let {
                Text(it, color = MaterialTheme.colorScheme.primary)
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
