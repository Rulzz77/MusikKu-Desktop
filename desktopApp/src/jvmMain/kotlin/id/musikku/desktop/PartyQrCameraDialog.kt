package id.musikku.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.github.sarxos.webcam.Webcam
import id.musikku.desktop.party.DesktopPartyInvite
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PartyQrCameraDialog(
    onDismissRequest: () -> Unit,
    onInvite: (DesktopPartyInvite) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var devices by remember { mutableStateOf<List<Webcam>>(emptyList()) }
    var selectedDevice by remember { mutableStateOf<Webcam?>(null) }
    var loadingDevices by remember { mutableStateOf(true) }
    var scanning by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var message by remember { mutableStateOf("Sedang mencari kamera yang tersedia...") }
    var error by remember { mutableStateOf<String?>(null) }
    var scanJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        val result = runCatching {
            withContext(Dispatchers.IO) {
                DesktopPartyCameraScanner.discoverDevices()
            }
        }
        result.onSuccess { found ->
            devices = found
            selectedDevice = found.firstOrNull()
            message = if (found.isEmpty()) {
                "Kamera tidak ditemukan. Periksa webcam atau gunakan QR dari gambar."
            } else {
                "Pilih kamera lalu tekan Mulai pemindaian."
            }
        }.onFailure { failure ->
            error = failure.message ?: "Kamera tidak dapat diakses pada komputer ini."
            message = "Kamera tidak tersedia."
        }
        loadingDevices = false
    }

    DisposableEffect(Unit) {
        onDispose {
            scanJob?.cancel()
        }
    }

    Dialog(
        onDismissRequest = {
            scanJob?.cancel()
            onDismissRequest()
        },
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    "PINDAI QR DENGAN WEBCAM",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    "Arahkan kamera ke QR undangan Listen Together. Kamera hanya aktif selama pemindaian.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )

                Box {
                    OutlinedButton(
                        onClick = { expanded = true },
                        enabled = !loadingDevices && !scanning && devices.size > 1,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(selectedDevice?.name ?: "Pilih kamera")
                    }
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                    ) {
                        devices.forEach { camera ->
                            DropdownMenuItem(
                                text = { Text(camera.name) },
                                onClick = {
                                    selectedDevice = camera
                                    expanded = false
                                    preview = null
                                    error = null
                                },
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.Black,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(250.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (preview != null) {
                            Image(
                                bitmap = preview!!,
                                contentDescription = "Pratinjau webcam",
                                modifier = Modifier.fillMaxWidth().height(250.dp),
                                contentScale = ContentScale.Fit,
                            )
                        } else if (loadingDevices || scanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                color = Color.White,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text(
                                "Pratinjau kamera akan muncul di sini.",
                                color = Color.White.copy(alpha = 0.8f),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                if (loadingDevices || scanning) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            if (scanning) "Mencari QR undangan..." else "Mendeteksi kamera...",
                            modifier = Modifier.padding(start = 10.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                } else {
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                error?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            scanJob?.cancel()
                            scanJob = null
                            scanning = false
                            preview = null
                            error = null
                            message = "Pemindaian dihentikan."
                        },
                        modifier = Modifier.weight(1f),
                        enabled = scanning,
                    ) {
                        Text("Berhenti")
                    }
                    Button(
                        onClick = {
                            val camera = selectedDevice ?: return@Button
                            error = null
                            preview = null
                            scanning = true
                            message = "Arahkan kamera ke QR undangan."
                            scanJob = scope.launch {
                                try {
                                    val invite = DesktopPartyCameraScanner.scan(camera) { frame ->
                                        withContext(Dispatchers.Main) {
                                            preview = frame
                                        }
                                    }
                                    onInvite(invite)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (failure: Exception) {
                                    error = failure.message ?: "QR tidak dapat dipindai."
                                    message = "Pemindaian tidak berhasil."
                                } finally {
                                    scanning = false
                                    scanJob = null
                                    preview = null
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = !loadingDevices && !scanning && selectedDevice != null,
                    ) {
                        Text("Mulai pemindaian")
                    }
                }

                OutlinedButton(
                    onClick = {
                        scanJob?.cancel()
                        onDismissRequest()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Tutup")
                }
            }
        }
    }
}
