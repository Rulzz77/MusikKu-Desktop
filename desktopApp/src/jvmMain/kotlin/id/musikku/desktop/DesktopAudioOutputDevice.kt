package id.musikku.desktop

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
        private const val MAX_RAW_LIST_LENGTH = 256 * 1_024

        /**
         * Reads MPV's audio-device-list/N/name and /description sub-properties.
         * The reader seam keeps the parser deterministic and independently testable.
         */
        fun read(readProperty: (String) -> String?): List<DesktopAudioOutputDevice> {
            val found = linkedMapOf<String, DesktopAudioOutputDevice>()
            for (index in 0 until MAX_DEVICE_COUNT) {
                val prefix = "audio-device-list/$index"
                val id = readProperty("$prefix/name")
                    ?.takeIf { it.isNotBlank() && it.length <= MAX_DEVICE_ID_LENGTH }
                    ?: break
                val description = readProperty("$prefix/description")
                    ?.takeIf { it.isNotBlank() && it.length <= MAX_DESCRIPTION_LENGTH }
                    ?: id
                found.putIfAbsent(id, DesktopAudioOutputDevice(id, description))
            }

            // Some MPV builds expose the NODE property as a JSON-formatted
            // string but do not expose its indexed sub-properties.
            if (found.isEmpty()) {
                parseJsonList(readProperty("audio-device-list")).forEach { device ->
                    found.putIfAbsent(device.id, device)
                }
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

        private fun parseJsonList(raw: String?): List<DesktopAudioOutputDevice> {
            val value = raw?.takeIf { it.length <= MAX_RAW_LIST_LENGTH } ?: return emptyList()
            val element = runCatching { Json.parseToJsonElement(value) }.getOrNull()
                ?: return emptyList()
            val entries = runCatching { element.jsonArray }.getOrNull() ?: return emptyList()
            return entries.take(MAX_DEVICE_COUNT).mapNotNull { item ->
                val map = runCatching { item.jsonObject }.getOrNull() ?: return@mapNotNull null
                val id = map["name"]
                    ?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
                    ?.takeIf { it.isNotBlank() && it.length <= MAX_DEVICE_ID_LENGTH }
                    ?: return@mapNotNull null
                val description = map["description"]
                    ?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
                    ?.takeIf { it.isNotBlank() && it.length <= MAX_DESCRIPTION_LENGTH }
                    ?: id
                DesktopAudioOutputDevice(id, description)
            }
        }
    }
}
