package af.shizuku.manager.settings

import af.shizuku.manager.R
import af.shizuku.manager.ShizukuSettings
import org.json.JSONArray
import org.json.JSONObject

object SettingsLayoutStore {
    const val PREF_KEY = "settings_layout_overrides"
    const val SHORTCUT_PREFIX = "shortcut:"
    const val SECTION_PREFIX = "custom:"
    const val ARG_SHOW_ALL = "layout_show_all"

    val lockedKeys get() = SettingsLayoutRules.lockedKeys

    val icons: LinkedHashMap<String, Int> =
        linkedMapOf(
            "sparkle" to R.drawable.ic_sparkle_24,
            "science" to R.drawable.ic_science_24,
            "palette" to R.drawable.ic_palette_24,
            "settings" to R.drawable.ic_settings_outline_24,
            "shield" to R.drawable.ic_shield_24,
            "bolt" to R.drawable.ic_bolt_24,
            "speed" to R.drawable.ic_speed_24,
            "devices" to R.drawable.ic_devices_24,
            "phone" to R.drawable.ic_smartphone_24,
            "notifications" to R.drawable.ic_notifications_24,
            "terminal" to R.drawable.ic_terminal_24,
            "code" to R.drawable.ic_code_24,
            "bug" to R.drawable.ic_bug_report_24,
            "info" to R.drawable.ic_info_24,
            "help" to R.drawable.ic_help_outline_24,
            "favorite" to R.drawable.ic_favorite_24,
            "folder" to R.drawable.ic_folder_24,
            "label" to R.drawable.ic_label_24,
            "category" to R.drawable.ic_category_24,
            "update" to R.drawable.ic_update_24,
            "history" to R.drawable.ic_history_24,
            "animation" to R.drawable.ic_animation_24,
            "contrast" to R.drawable.ic_contrast_24,
            "dark_mode" to R.drawable.ic_outline_dark_mode_24,
            "power" to R.drawable.ic_power_settings_new_24,
            "server" to R.drawable.ic_server_24,
            "touch" to R.drawable.ic_touch_app_24,
            "translate" to R.drawable.ic_outline_translate_24,
        )

    fun isLocked(key: String?): Boolean = SettingsLayoutRules.isLocked(key)

    const val PROFILES_KEY = "settings_layout_profiles"
    private const val ACTIVE_KEY = "settings_layout_active_profile"
    private const val MAX_PROFILES = 30

    fun load(): SettingsLayout {
        val raw = ShizukuSettings.getPreferences().getString(PREF_KEY, null) ?: return SettingsLayout.EMPTY
        return decodeLocal(raw) ?: SettingsLayout.EMPTY
    }

    fun save(layout: SettingsLayout) {
        val edit = ShizukuSettings.getPreferences().edit()
        if (layout.isEmpty) edit.remove(PREF_KEY) else edit.putString(PREF_KEY, SettingsLayoutCodec.encode(layout))
        edit.apply()
    }

    fun update(change: (SettingsLayout) -> SettingsLayout) = save(change(load()))

    fun reset() {
        save(SettingsLayout.EMPTY)
        ShizukuSettings
            .getPreferences()
            .edit()
            .remove(ACTIVE_KEY)
            .apply()
    }

    fun resetItem(key: String) =
        update { l ->
            l.copy(
                titles = l.titles - key,
                summaries = l.summaries - key,
                iconNames = l.iconNames - key,
                moves = l.moves - key,
                order = l.order.mapValues { (_, keys) -> keys - key - "$SHORTCUT_PREFIX$key" },
                hidden = l.hidden - key,
            )
        }

    private fun decodeLocal(raw: String): SettingsLayout? =
        (SettingsLayoutCodec.decode(raw, icons.keys, maxBytes = Int.MAX_VALUE) as? LayoutDecode.Ok)?.layout

    fun inspectRestored(
        layoutRaw: String?,
        profilesRaw: String?,
    ): LayoutRestoreNotes {
        var newer = false
        var dropped = 0
        var skipped = 0

        fun check(raw: String) =
            when (val r = SettingsLayoutCodec.decode(raw, icons.keys, maxBytes = Int.MAX_VALUE)) {
                is LayoutDecode.Ok -> {
                    newer = newer || r.newerSchema
                    dropped += r.dropped
                    true
                }
                is LayoutDecode.Rejected -> false
            }
        if (layoutRaw != null && !check(layoutRaw)) skipped++
        if (profilesRaw != null) {
            try {
                val arr = JSONArray(profilesRaw)
                for (i in 0 until arr.length()) {
                    val ok =
                        try {
                            check(arr.getJSONObject(i).getJSONObject("layout").toString())
                        } catch (_: Exception) {
                            false
                        }
                    if (!ok) skipped++
                }
            } catch (_: Exception) {
                skipped++
            }
        }
        return LayoutRestoreNotes(newer, dropped, skipped)
    }

    fun profiles(): List<LayoutProfile> {
        val raw = ShizukuSettings.getPreferences().getString(PROFILES_KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                try {
                    val o = arr.getJSONObject(i)
                    val layout = decodeLocal(o.getJSONObject("layout").toString()) ?: return@mapNotNull null
                    LayoutProfile(o.getString("id"), o.getString("name"), layout)
                } catch (_: Exception) {
                    null
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeProfiles(list: List<LayoutProfile>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().put("id", p.id).put("name", p.name).put("layout", JSONObject(SettingsLayoutCodec.encode(p.layout))))
        }
        ShizukuSettings
            .getPreferences()
            .edit()
            .putString(PROFILES_KEY, arr.toString())
            .apply()
    }

    fun activeProfile(): LayoutProfile? {
        val id = ShizukuSettings.getPreferences().getString(ACTIVE_KEY, null) ?: return null
        return (profiles() + SettingsLayoutPresets.all).firstOrNull { it.id == id }
    }

    fun hasUnsavedChanges(): Boolean = SettingsLayoutCodec.hasUnsavedChanges(load(), activeProfile())

    fun saveProfile(
        name: String,
        overwriteId: String? = null,
    ): LayoutProfile? {
        val clean = name.trim().take(SettingsLayoutRules.MAX_PROFILE_NAME)
        if (clean.isEmpty()) return null
        val all = profiles()
        if (overwriteId == null && all.size >= MAX_PROFILES) return null
        val id = overwriteId ?: System.currentTimeMillis().toString(36)
        val profile = LayoutProfile(id, clean, load())
        writeProfiles(all.filter { it.id != id } + profile)
        ShizukuSettings
            .getPreferences()
            .edit()
            .putString(ACTIVE_KEY, id)
            .apply()
        return profile
    }

    fun saveImported(
        name: String,
        layout: SettingsLayout,
    ): LayoutProfile? {
        val all = profiles()
        if (all.size >= MAX_PROFILES) return null
        val taken = all.map { it.name.lowercase() }.toSet()
        var unique = name
        var n = 2
        while (unique.lowercase() in taken) unique = "$name ($n)".also { n++ }
        val profile = LayoutProfile(System.currentTimeMillis().toString(36), unique, layout)
        writeProfiles(all + profile)
        return profile
    }

    fun applyProfile(profile: LayoutProfile) {
        save(profile.layout)
        ShizukuSettings
            .getPreferences()
            .edit()
            .putString(ACTIVE_KEY, profile.id)
            .apply()
    }

    fun applyPreset(
        preset: LayoutProfile,
        keepMyEdits: Boolean,
    ) {
        if (keepMyEdits) {
            save(SettingsLayoutCodec.layer(preset.layout, load()))
            ShizukuSettings
                .getPreferences()
                .edit()
                .remove(ACTIVE_KEY)
                .apply()
        } else {

            val edit = ShizukuSettings.getPreferences().edit()
            preset.layout.collapsed.keys
                .forEach { edit.remove(it) }
            edit.apply()
            applyProfile(preset)
        }
    }

    fun deleteProfile(id: String) {
        writeProfiles(profiles().filter { it.id != id })
        val p = ShizukuSettings.getPreferences()
        if (p.getString(ACTIVE_KEY, null) == id) p.edit().remove(ACTIVE_KEY).apply()
    }
}

data class LayoutRestoreNotes(
    val newerSchema: Boolean,
    val droppedEntries: Int,
    val unreadable: Int,
) {
    val isEmpty get() = !newerSchema && droppedEntries == 0 && unreadable == 0
}
