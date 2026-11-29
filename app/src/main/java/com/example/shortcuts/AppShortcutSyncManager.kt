package com.example.shortcuts

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.ControlSlot
import com.example.data.model.VoiceCommand
import com.example.ui.theme.AppStrings

data class ShortcutSpec(
  val id: String,
  val shortLabel: String,
  val longLabel: String,
  val action: String,
  val commandId: Int = -1,
  val iconRes: Int,
)

object AppShortcutSyncManager {

  const val EXTRA_SHORTCUT_ACTION = "com.example.extra.SHORTCUT_ACTION"
  const val EXTRA_SHORTCUT_COMMAND_ID = "com.example.extra.SHORTCUT_COMMAND_ID"

  const val ACTION_EVERYTHING_OFF = "everything_off"
  const val ACTION_STRIP_ALL_OFF = "strip_all_off"
  const val ACTION_OPEN_STRIP = "open_strip"
  const val ACTION_RUN_COMMAND = "run_command"

  const val MAX_SHORTCUTS = 4

  fun buildShortcutSpecs(
    s: AppStrings,
    commands: List<VoiceCommand>,
    resolvedSlots: Map<ControlSlot, Int>,
  ): List<ShortcutSpec> {
    val list = mutableListOf<ShortcutSpec>()

    list +=
      ShortcutSpec(
        id = "shortcut_everything_off",
        shortLabel = s.smart.shortcutEverythingOffShort,
        longLabel = s.smart.shortcutEverythingOffLong,
        action = ACTION_EVERYTHING_OFF,
        iconRes = R.drawable.ic_widget_power_off,
      )

    list +=
      ShortcutSpec(
        id = "shortcut_strip_all_off",
        shortLabel = s.smart.shortcutStripOffShort,
        longLabel = s.smart.shortcutStripOffLong,
        action = ACTION_STRIP_ALL_OFF,
        iconRes = R.drawable.ic_widget_bolt,
      )

    list +=
      ShortcutSpec(
        id = "shortcut_open_strip",
        shortLabel = s.smart.shortcutOpenStripShort,
        longLabel = s.smart.shortcutOpenStripLong,
        action = ACTION_OPEN_STRIP,
        iconRes = R.drawable.ic_widget_strip,
      )

    // Add up to 1 highest-priority pinned command (PC ON, Ceiling ON, AC ON, or first command)
    val preferredCmdId =
      resolvedSlots[ControlSlot.PC_ON]
        ?: resolvedSlots[ControlSlot.CEIL_ON]
        ?: resolvedSlots[ControlSlot.AC_ON]
        ?: commands.firstOrNull()?.id
    val pinnedCmd = preferredCmdId?.let { id -> commands.firstOrNull { it.id == id } }
    if (pinnedCmd != null && pinnedCmd.name.isNotBlank()) {
      val trimmed = pinnedCmd.name.trim()
      list +=
        ShortcutSpec(
          id = "shortcut_cmd_${pinnedCmd.id}",
          shortLabel = trimmed.take(24),
          longLabel = "${s.runBtn}: $trimmed",
          action = ACTION_RUN_COMMAND,
          commandId = pinnedCmd.id,
          iconRes = R.drawable.ic_widget_power,
        )
    }

    return list.take(MAX_SHORTCUTS)
  }

  fun sync(
    context: Context,
    s: AppStrings,
    commands: List<VoiceCommand>,
    resolvedSlots: Map<ControlSlot, Int>,
  ) {
    val specs = buildShortcutSpecs(s, commands, resolvedSlots)
    val shortcuts =
      specs.map { spec ->
        val launchIntent =
          Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("voicehub://shortcut/${spec.id}")
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SHORTCUT_ACTION, spec.action)
            if (spec.commandId > 0) {
              putExtra(EXTRA_SHORTCUT_COMMAND_ID, spec.commandId)
            }
          }
        ShortcutInfoCompat.Builder(context, spec.id)
          .setShortLabel(spec.shortLabel)
          .setLongLabel(spec.longLabel)
          .setIcon(IconCompat.createWithResource(context, spec.iconRes))
          .setIntent(launchIntent)
          .build()
      }
    runCatching {
      ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
    }
  }
}
