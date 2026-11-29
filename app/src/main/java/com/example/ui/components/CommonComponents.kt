package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ConnectionState
import com.example.data.model.ControlSlot
import com.example.data.model.VoiceCommand
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalVoiceHubColors

fun performHaptic(haptics: HapticFeedback, enabled: Boolean, heavy: Boolean = false) {
  if (!enabled) return
  haptics.performHapticFeedback(
    if (heavy) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
  )
}

@Composable
fun ConnectionStatusChip(
  state: ConnectionState,
  ipText: String?,
  modifier: Modifier = Modifier,
  customLabel: String? = null,
  onClick: (() -> Unit)? = null,
) {
  val ext = LocalVoiceHubColors.current
  val s = LocalAppStrings.current
  val pulseTransition = rememberInfiniteTransition(label = "conn_pulse")
  val pulseAlpha by
    pulseTransition.animateFloat(
      initialValue = 1f,
      targetValue = 0.35f,
      animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
      label = "pulse_alpha",
    )

  val dotColor by
    animateColorAsState(
      targetValue =
        when (state) {
          ConnectionState.ONLINE -> ext.ok
          ConnectionState.CONNECTING -> ext.warn
          ConnectionState.OFFLINE -> ext.bad
          ConnectionState.UNCONFIGURED -> MaterialTheme.colorScheme.onSurfaceVariant
        },
      label = "dot_color",
    )

  val label =
    customLabel
      ?: when (state) {
        ConnectionState.ONLINE ->
          if (!ipText.isNullOrBlank()) "${s.connOnlinePrefix} · $ipText" else s.connConnected
        ConnectionState.CONNECTING -> s.connConnecting
        ConnectionState.OFFLINE -> s.connOffline
        ConnectionState.UNCONFIGURED -> s.connSetIp
      }

  Surface(
    modifier =
      modifier
        .clip(CircleShape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .testTag("connection_status_chip"),
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(8.dp)
            .alpha(if (state == ConnectionState.CONNECTING) pulseAlpha else 1f)
            .background(dotColor, CircleShape),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun RenameOutletDialog(
  outletIndex: Int,
  currentName: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  val s = LocalAppStrings.current
  var name by remember(outletIndex, currentName) { mutableStateOf(currentName) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${s.renameOutletTitle} ${outletIndex + 1}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          s.renameOutletHint,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text(s.outletNameLabel) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("rename_outlet_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(name) },
        modifier = Modifier.testTag("rename_outlet_save"),
      ) {
        Text(s.save)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(s.cancel) }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PinCommandDialog(
  command: VoiceCommand,
  currentSlot: ControlSlot?,
  isHidden: Boolean,
  onDismiss: () -> Unit,
  onPinSlot: (ControlSlot) -> Unit,
  onUnpinSlot: (ControlSlot) -> Unit,
  onToggleHide: () -> Unit,
) {
  val s = LocalAppStrings.current
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text(command.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        Text(
          s.pinDialogSubtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          ControlSlot.entries.forEach { slot ->
            FilterChip(
              selected = currentSlot == slot,
              onClick = { onPinSlot(slot) },
              label = { Text(slot.label, fontWeight = FontWeight.Medium) },
              modifier = Modifier.testTag("pin_slot_${slot.key}"),
            )
          }
        }
        if (currentSlot != null) {
          OutlinedButton(
            onClick = { onUnpinSlot(currentSlot) },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("${s.unpinFrom} ${currentSlot.label}")
          }
        }
        OutlinedButton(
          onClick = onToggleHide,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(if (isHidden) s.showInList else s.hideFromList)
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text(s.close) }
    },
  )
}
