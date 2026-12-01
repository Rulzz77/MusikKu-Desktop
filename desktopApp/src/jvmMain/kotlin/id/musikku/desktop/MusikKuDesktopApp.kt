package id.musikku.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF111116)
private val Panel = Color(0xFF191920)
private val PanelRaised = Color(0xFF22222B)
private val TextPrimary = Color(0xFFF4F1F7)
private val TextSecondary = Color(0xFFA6A2AF)
private val Accent = Color(0xFFE6C7F0)

private val MusikKuColors = darkColorScheme(
    primary = Accent,
    onPrimary = Ink,
    secondary = Color(0xFFCDB6E8),
    background = Ink,
    onBackground = TextPrimary,
    surface = Panel,
    onSurface = TextPrimary,
    surfaceVariant = PanelRaised,
    onSurfaceVariant = TextSecondary,
)

private enum class Destination(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Default.Home),
    Explore("Explore", Icons.Default.Explore),
    Search("Search", Icons.Default.Search),
    Library("Library", Icons.Default.Album),
    Settings("Settings", Icons.Default.Settings),
}

@Composable
fun MusikKuDesktopApp() {
    var selected by rememberSaveable { mutableStateOf(Destination.Home.name) }

    MaterialTheme(colorScheme = MusikKuColors) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(Ink)
                .padding(14.dp),
        ) {
            Surface(
                modifier = Modifier
                    .width(232.dp)
                    .fillMaxHeight(),
                color = Panel,
                shape = RoundedCornerShape(24.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 22.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(Accent, RoundedCornerShape(13.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = Ink,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Spacer(Modifier.width(11.dp))
                        Column {
                            Text("MusikKu", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            Text("DESKTOP", color = TextSecondary, fontSize = 10.sp, letterSpacing = 2.sp)
                        }
                    }

                    Spacer(Modifier.height(34.dp))
                    Text(
                        "MENU",
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.6.sp,
                        modifier = Modifier.padding(start = 12.dp, bottom = 10.dp),
                    )

                    Destination.entries.forEach { destination ->
                        NavigationDrawerItem(
                            selected = selected == destination.name,
                            onClick = { selected = destination.name },
                            icon = { Icon(destination.icon, contentDescription = null) },
                            label = { Text(destination.label) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                        )
                    }

                    Spacer(Modifier.weight(1f))
                    Surface(
                        color = PanelRaised,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("Versi Desktop", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Tahap 1 · Fondasi aplikasi", color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.width(14.dp))

            Surface(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                color = Panel,
                shape = RoundedCornerShape(24.dp),
            ) {
                Column(Modifier.fillMaxSize().padding(34.dp)) {
                    Text("MUSIKKU / ${selected.uppercase()}", color = TextSecondary, fontSize = 11.sp, letterSpacing = 1.5.sp)
                    Spacer(Modifier.height(28.dp))
                    DestinationContent(Destination.valueOf(selected))
                    Spacer(Modifier.weight(1f))
                    Surface(
                        color = PanelRaised,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Belum ada lagu diputar", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text("Mesin playback PC akan dibuat pada tahap berikutnya.", color = TextSecondary, fontSize = 11.sp)
                            }
                            Text("PLAYER", color = Accent, fontSize = 10.sp, letterSpacing = 1.5.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationContent(destination: Destination) {
    val (eyebrow, title, description) = when (destination) {
        Destination.Home -> Triple("SELAMAT DATANG", "MusikKu di Windows", "Fondasi aplikasi Desktop sudah disiapkan. Berikutnya kita porting fitur musik secara bertahap.")
        Destination.Explore -> Triple("JELAJAHI", "Explore", "Halaman Explore akan dihubungkan ke layanan katalog musik pada tahap porting data.")
        Destination.Search -> Triple("TEMUKAN MUSIK", "Search", "Pencarian lagu, album, dan artis akan diaktifkan setelah mesin sumber musik siap.")
        Destination.Library -> Triple("KOLEKSI KAMU", "Library", "Playlist dan koleksi lokal akan menggunakan penyimpanan khusus Desktop.")
        Destination.Settings -> Triple("PREFERENSI", "Settings", "Pengaturan Desktop akan disimpan terpisah dari pengaturan aplikasi Android.")
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(eyebrow, color = Accent, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 1.7.sp)
        Text(title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 34.sp)
        Text(description, color = TextSecondary, fontSize = 15.sp, lineHeight = 23.sp)
        Spacer(Modifier.height(8.dp))
        Surface(color = PanelRaised, shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Status pengerjaan", color = TextSecondary, fontSize = 12.sp)
                Text("Tahap 1 dari beberapa tahap", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Text(
                    "Ini baru kerangka UI. Belum ada pemutaran musik, login, download, atau sinkronisasi yang diklaim aktif.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                )
            }
        }
    }
}
