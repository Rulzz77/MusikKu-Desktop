package id.musikku.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.client.j2se.MatrixToImageWriter
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import id.musikku.desktop.party.DesktopPartyClient
import id.musikku.desktop.party.DesktopPartyInvite
import id.musikku.desktop.party.DesktopPartyState
import id.musikku.desktop.party.PartyConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Toolkit
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import java.awt.datatransfer.StringSelection

@Composable
fun ListenTogetherPage(
    client: DesktopPartyClient,
    state: DesktopPartyState,
    modifier: Modifier = Modifier,
) {
    var nickname by remember(client) { mutableStateOf(client.nickname) }
    var serverUrl by remember(client) { mutableStateOf(client.customServerUrl) }
    var roomCode by remember { mutableStateOf("") }
    var inviteServerOverride by remember { mutableStateOf<String?>(null) }
    var showQrCamera by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.code) {
        if (state.code != null) {
            roomCode = ""
            inviteServerOverride = null
        }
    }

    fun performAction(success: String, action: suspend () -> Unit) {
        if (busy) return
        scope.launch {
            busy = true
            notice = null
            try {
                action()
                notice = success
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                notice = failure.message ?: "Listen Together gagal memproses permintaan."
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
            shape = RoundedCornerShape(24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Box(
                    modifier = Modifier.size(58.dp).clip(RoundedCornerShape(19.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Groups,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text("DENGARKAN MUSIK BERSAMA", color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Text("Satu room, satu momen.", fontSize = 23.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "Buat room atau gabung memakai kode. Setiap perangkat tetap memutar audio dari sumbernya sendiri.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (state.inParty) {
            PartyRoomCard(
                state = state,
                busy = busy,
                inviteUrl = DesktopPartyInvite.createUrl(
                    state.code.orEmpty(),
                    client.effectiveServerUrl(),
                ),
                onCopyCode = {
                    runCatching {
                        Toolkit.getDefaultToolkit().systemClipboard.setContents(
                            StringSelection(state.code.orEmpty()),
                            null,
                        )
                    }.onSuccess { notice = "Kode room berhasil disalin." }
                        .onFailure { notice = "Kode room: ${state.code}" }
                },
                onCopyInvite = { url ->
                    runCatching {
                        Toolkit.getDefaultToolkit().systemClipboard.setContents(
                            StringSelection(url),
                            null,
                        )
                    }.onSuccess { notice = "Tautan undangan berhasil disalin." }
                        .onFailure { notice = url }
                },
                onLeave = {
                    performAction("Kamu sudah keluar dari room.") { client.leaveParty() }
                },
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(22.dp),
                tonalElevation = 1.dp,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(15.dp),
                ) {
                    Text("IDENTITAS PERANGKAT", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.35.sp, color = MaterialTheme.colorScheme.primary)
                    Text("Tanpa login Google atau akun musik.", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = nickname,
                        onValueChange = { nickname = it.take(80) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Nama yang ditampilkan") },
                        placeholder = { Text("Listener") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Server khusus (opsional)") },
                        placeholder = { Text("Kosongkan untuk memakai server MusikKu") },
                        singleLine = true,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Button(
                            onClick = {
                                performAction("Pengaturan Listen Together disimpan.") {
                                    client.setNickname(nickname)
                                    client.setCustomServerUrl(serverUrl)
                                }
                            },
                            enabled = !busy,
                        ) {
                            Text("Simpan pengaturan")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    tonalElevation = 1.dp,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(13.dp),
                    ) {
                        Text("BUAT ROOM", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.35.sp, color = MaterialTheme.colorScheme.primary)
                        Text("Mulai sesi mendengarkan baru.", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Room mendukung hingga 5 perangkat.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(
                            onClick = {
                                performAction("Room berhasil dibuat.") { client.createParty(maxMembers = 5) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy,
                        ) {
                            Text("Buat room baru")
                        }
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    tonalElevation = 1.dp,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(13.dp),
                    ) {
                        Text("GABUNG ROOM", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.35.sp, color = MaterialTheme.colorScheme.primary)
                        Text("Masukkan kode dari temanmu.", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = roomCode,
                            onValueChange = {
                                roomCode = it.filter(Char::isLetterOrDigit).uppercase().take(6)
                                inviteServerOverride = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Kode room") },
                            placeholder = { Text("ABC123") },
                            singleLine = true,
                        )
                        OutlinedButton(
                            onClick = { showQrCamera = true },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy,
                        ) {
                            Text("Pindai QR lewat kamera")
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching { choosePartyInviteImage() }
                                    .onSuccess { invite ->
                                        if (invite != null) {
                                            roomCode = invite.code
                                            inviteServerOverride = invite.serverUrl
                                            serverUrl = invite.serverUrl
                                            notice = "QR undangan berhasil dibaca. Kode dan server siap digunakan."
                                        }
                                    }
                                    .onFailure {
                                        notice = it.message ?: "QR undangan tidak dapat dibaca."
                                    }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy,
                        ) {
                            Text("Pindai QR dari gambar")
                        }
                        Button(
                            onClick = {
                                performAction("Berhasil bergabung ke room.") {
                                    client.joinParty(roomCode, inviteServerOverride)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy && roomCode.length == 6,
                        ) {
                            Text("Gabung sekarang")
                        }
                    }
                }
            }
        }

        if (busy) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.size(10.dp))
                Text("Menghubungkan ke room...", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
        }

        (notice ?: state.error)?.let { message ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    message,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontSize = 12.sp,
                )
            }
        }

        Text(
            "Koneksi Listen Together menggunakan server online. Party tidak menyinkronkan file audio lokal yang tidak memiliki ID katalog bersama.",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (showQrCamera) {
        PartyQrCameraDialog(
            onDismissRequest = { showQrCamera = false },
            onInvite = { invite ->
                roomCode = invite.code
                inviteServerOverride = invite.serverUrl
                serverUrl = invite.serverUrl
                notice = "QR undangan berhasil dibaca. Kode dan server siap digunakan."
                showQrCamera = false
            },
        )
    }
}

@Composable
private fun PartyRoomCard(
    state: DesktopPartyState,
    busy: Boolean,
    inviteUrl: String,
    onCopyCode: () -> Unit,
    onCopyInvite: (String) -> Unit,
    onLeave: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("ROOM AKTIF", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.35.sp, color = MaterialTheme.colorScheme.primary)
                    Text(state.code.orEmpty(), fontSize = 31.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val connected = state.connection == PartyConnection.LIVE
                        Icon(
                            if (connected) Icons.Default.Wifi else Icons.Default.WifiOff,
                            contentDescription = null,
                            tint = if (connected) Color(0xFF4CAF83) else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            when (state.connection) {
                                PartyConnection.LIVE -> "Terhubung"
                                PartyConnection.CONNECTING -> "Menghubungkan"
                                PartyConnection.OFFLINE -> "Terputus"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                    Text("${state.members.size} / ${state.maxMembers} anggota", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onCopyCode, enabled = !busy) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Salin kode")
                }
                OutlinedButton(
                    onClick = { onCopyInvite(inviteUrl) },
                    enabled = !busy,
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Salin tautan undangan")
                }
                Button(
                    onClick = onLeave,
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                ) {
                    Text("Keluar room")
                }
            }

            PartyInviteQr(inviteUrl)

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("ANGGOTA ROOM", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    state.members.forEach { member ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(34.dp).clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(member.displayName.ifBlank { "Listener" }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    when {
                                        member.isHost -> "Host"
                                        member.connected -> "Anggota"
                                        else -> "Menyambung kembali"
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Box(
                                modifier = Modifier.size(8.dp).clip(CircleShape)
                                    .background(if (member.connected) Color(0xFF4CAF83) else MaterialTheme.colorScheme.outline),
                            )
                        }
                    }
                    if (state.members.isEmpty()) {
                        Text("Menunggu anggota lain bergabung.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            val track = state.playback.track
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("PEMUTARAN BERSAMA", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(track?.title ?: "Belum ada lagu yang dipilih di room", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    if (track != null) {
                        Text(track.artist, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            if (state.playback.isPlaying) "Sedang diputar" else "Dijeda",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun PartyInviteQr(inviteUrl: String) {
    val image by produceState<ImageBitmap?>(null, inviteUrl) {
        value = withContext(Dispatchers.Default) {
            runCatching { createPartyInviteQr(inviteUrl) }.getOrNull()
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(14.dp),
            ) {
                if (image != null) {
                    Image(
                        bitmap = image!!,
                        contentDescription = "QR undangan Listen Together",
                        modifier = Modifier.padding(8.dp).size(164.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier.size(180.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "PINDAI UNTUK BERGABUNG",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.25.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "Tunjukkan QR ini ke teman yang memakai MusikKu Android. Format undangan mengikuti aplikasi Android.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    inviteUrl,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun createPartyInviteQr(content: String): ImageBitmap {
    val matrix = QRCodeWriter().encode(
        content,
        BarcodeFormat.QR_CODE,
        360,
        360,
        mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        ),
    )
    return MatrixToImageWriter.toBufferedImage(matrix).toComposeImageBitmap()
}

private fun choosePartyInviteImage(): DesktopPartyInvite? {
    val chooser = JFileChooser().apply {
        dialogTitle = "Pilih gambar QR undangan Listen Together"
        isAcceptAllFileFilterUsed = false
        fileFilter = FileNameExtensionFilter(
            "Gambar QR (PNG, JPG, JPEG, BMP, GIF)",
            "png",
            "jpg",
            "jpeg",
            "bmp",
            "gif",
        )
    }
    if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) return null
    return DesktopPartyInvite.readFromImage(chooser.selectedFile)
}
