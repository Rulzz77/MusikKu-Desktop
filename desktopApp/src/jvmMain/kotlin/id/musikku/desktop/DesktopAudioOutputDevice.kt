package id.musikku.desktop

/**
 * MPV audio output endpoint. [id] is the exact device token accepted by mpv's
 * audio-device property; [description] is only a human-readable label.
 */
internal data class DesktopAudioOutputDevice(
    val id: String,
    val description: String,
) {
    val displayName: String
        get() = if (id == DEFAULT_ID) "System default" else description.ifBlank { id }

    companion object {
        const val DEFAULT_ID = "auto"
        private const val MAX_DEVICE_COUNT = 64
        private const val MAX_DEVICE_ID_LENGTH = 4_096
        private const val MAX_DESCRIPTION_LENGTH = 1_024

        /**
         * Reads MPV's audio-device-list/N/name and /description sub-properties.
         * The reader seam keeps the parser deterministic and independently testable.
         */
        fun read(readProperty: (String) -> String?): List<DesktopAudioOutputDevice> {
            val found = linkedMapOf<String, DesktopAudioOutputDevice>()
            repeat(MAX_DEVICE_COUNT) { index ->
                val prefix = "audio-device-list/$index"
                val id = readProperty("$prefix/name")
                    ?.takeIf { it.isNotBlank() && it.length <= MAX_DEVICE_ID_LENGTH }
                    ?: return@repeat
                val description = readProperty("$prefix/description")
                    ?.takeIf { it.isNotBlank() && it.length <= MAX_DESCRIPTION_LENGTH }
                    ?: id
                found.putIfAbsent(id, DesktopAudioOutputDevice(id, description))
            }

            val default = DesktopAudioOutputDevice(
                id = DEFAULT_ID,
                description = "Use the default Windows output device",
            )
            return buildList {
                add(default)
                found.values.filterNotTo(this) { it.id == DEFAULT_ID }
            }
        }
    }
}
