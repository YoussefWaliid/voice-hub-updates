package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CommandStep
import com.example.data.model.IrSignal
import com.example.data.model.StepType
import com.example.data.model.VoiceCommand
import com.example.ui.components.performHaptic
import com.example.ui.theme.AppStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalVoiceHubColors
import com.example.ui.viewmodel.VoiceHubUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommandsScreen(
  uiState: VoiceHubUiState,
  onSearchChange: (String) -> Unit,
  onToggleCategory: (String) -> Unit,
  onSetAllCategories: (Boolean, List<String>) -> Unit,
  onMoveCategory: (List<String>, Int, Int) -> Unit,
  onSaveCommand: (Int, String, String, String, List<CommandStep>, () -> Unit) -> Unit,
  onRunCommand: (Int, String) -> Unit,
  onDeleteCommand: (Int, String) -> Unit,
  onClearAllCommands: () -> Unit,
  onToggleHeardOpen: () -> Unit,
  onRefreshHeard: () -> Unit,
  onClearHeard: () -> Unit,
  onSetHeardEnabled: (Boolean) -> Unit,
  onShowToast: (String) -> Unit,
) {
  val ext = LocalVoiceHubColors.current
  val s = LocalAppStrings.current
  val haptics = LocalHapticFeedback.current
  val clipboard = LocalClipboardManager.current

  var editorVisible by remember { mutableStateOf(false) }
  var editingCommand by remember { mutableStateOf<VoiceCommand?>(null) }
  var appendedPhraseDraft by remember { mutableStateOf<String?>(null) }
  var commandToDelete by remember { mutableStateOf<VoiceCommand?>(null) }
  var showClearAllConfirm by remember { mutableStateOf(false) }

  val foundCats =
    remember(uiState.commands) {
      uiState.commands.map { it.cat.ifBlank { "General" } }.distinct()
    }
  val orderedCats =
    remember(foundCats, uiState.prefs.categoryOrder) {
      val saved = uiState.prefs.categoryOrder.filter { it in foundCats }
      saved + foundCats.filter { it !in saved }
    }

    val query = uiState.commandSearchQuery.trim().lowercase()
    val filteredCategories =
      remember(uiState.commands, orderedCats, query) {
        orderedCats.mapNotNull { cat ->
          val list =
            uiState.commands
              .filter { it.cat.ifBlank { "General" } == cat }
              .filter { cmd ->
                if (query.isEmpty()) true
                else {
                  val haystack = "$cat ${cmd.name} ${cmd.phrases.joinToString(" ")}".lowercase()
                  haystack.contains(query)
                }
              }
          if (list.isEmpty()) null else cat to list
        }
      }

  Scaffold(
    containerColor = Color.Transparent,
    floatingActionButton = {
      if (!uiState.isRemoteMode) {
        SmallFloatingActionButton(
          onClick = {
            editingCommand = null
            appendedPhraseDraft = null
            editorVisible = true
          },
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = Color.White,
          modifier = Modifier.size(48.dp).testTag("add_command_fab"),
        ) {
          Icon(
            Icons.Rounded.Add,
            contentDescription = stringResource(R.string.cd_add_command),
            modifier = Modifier.size(22.dp),
          )
        }
      }
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 76.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (uiState.isRemoteMode) {
        item(key = "cmd_remote_banner", contentType = "banner") {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = ext.chip,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
          ) {
            Text(
              text = s.remoteCommandsSubtitle,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            )
          }
        }
      }

      // Search & Expand/Collapse Row
      item(key = "cmd_search_bar", contentType = "search") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          OutlinedTextField(
            value = uiState.commandSearchQuery,
            onValueChange = onSearchChange,
            placeholder = {
              Text(
                s.searchCommandsPlaceholder,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            leadingIcon = {
              Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            trailingIcon = {
              if (uiState.commandSearchQuery.isNotEmpty()) {
                IconButton(onClick = { onSearchChange("") }, modifier = Modifier.size(34.dp)) {
                  Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                }
              }
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).testTag("commands_search_input"),
          )
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          ) {
            Row {
              IconButton(
                onClick = { onSetAllCategories(true, orderedCats) },
                modifier = Modifier.size(42.dp).testTag("expand_all_cats"),
              ) {
                Icon(
                  Icons.Rounded.UnfoldMore,
                  contentDescription = s.expandAll,
                  modifier = Modifier.size(18.dp),
                )
              }
              IconButton(
                onClick = { onSetAllCategories(false, orderedCats) },
                modifier = Modifier.size(42.dp).testTag("collapse_all_cats"),
              ) {
                Icon(
                  Icons.Rounded.UnfoldLess,
                  contentDescription = s.collapseAll,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }

      // Heard Log Collapsible Card
      item(key = "cmd_heard_log", contentType = "heard_log") {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(8.dp))
                  .clickable(onClick = onToggleHeardOpen)
                  .padding(vertical = 2.dp)
                  .testTag("heard_log_header"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector =
                    if (uiState.heardOpen) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Text(s.recentlyHeard, style = MaterialTheme.typography.titleSmall)
              }
              Surface(shape = CircleShape, color = ext.chip) {
                Text(
                  text = "${uiState.heardEntries.size}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
              }
            }

            AnimatedVisibility(visible = uiState.heardOpen) {
              Column(
                modifier = Modifier.padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  OutlinedButton(
                    onClick = onRefreshHeard,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp).testTag("heard_refresh_button"),
                  ) {
                    Icon(
                      Icons.Rounded.Refresh,
                      contentDescription = null,
                      modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(s.refresh, style = MaterialTheme.typography.labelMedium)
                  }
                  OutlinedButton(
                    onClick = onClearHeard,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp).testTag("heard_clear_button"),
                  ) {
                    Icon(
                      Icons.Rounded.DeleteSweep,
                      contentDescription = null,
                      modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(s.clear, style = MaterialTheme.typography.labelMedium)
                  }
                  Spacer(Modifier.weight(1f))
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      s.recordSwitch,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(4.dp))
                    Switch(
                      checked = uiState.heardEnabled,
                      onCheckedChange = onSetHeardEnabled,
                      modifier = Modifier.testTag("heard_enable_switch"),
                    )
                  }
                }

                Text(
                  s.heardHint,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (uiState.heardEntries.isEmpty()) {
                  Text(
                    text = if (uiState.heardEnabled) s.heardEmptyEnabled else s.heardEmptyDisabled,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                  )
                } else {
                  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    uiState.heardEntries.forEach { entry ->
                      Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                      ) {
                        Row(
                          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                          Icon(
                            imageVector = if (entry.ok) Icons.Rounded.Check else Icons.Rounded.Close,
                            contentDescription = if (entry.ok) "Matched" else "Unmatched",
                            tint = if (entry.ok) ext.ok else ext.bad,
                            modifier = Modifier.size(16.dp),
                          )
                          Text(
                            text = entry.t,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                          )
                          IconButton(
                            onClick = {
                              editingCommand = null
                              appendedPhraseDraft = entry.t
                              editorVisible = true
                            },
                            modifier = Modifier.size(34.dp),
                          ) {
                            Icon(
                              Icons.Rounded.Add,
                              contentDescription = "Add phrase to command",
                              modifier = Modifier.size(18.dp),
                            )
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Empty State
      if (uiState.commands.isEmpty()) {
        item(key = "cmd_empty", contentType = "empty") {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(20.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(s.noCommandsSaved, style = MaterialTheme.typography.titleMedium)
              Text(
                s.noCommandsHint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        if (filteredCategories.isEmpty()) {
          item(key = "cmd_no_results", contentType = "empty") {
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                "${s.noSearchResults}: \"$query\"",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
              )
            }
          }
        } else {
          itemsIndexed(
            items = filteredCategories,
            key = { _, pair -> pair.first },
            contentType = { _, _ -> "category" },
          ) { _, (cat, list) ->
            val isOpen = query.isNotEmpty() || uiState.prefs.openCategories.contains(cat)
            val catIndexInFullOrder = orderedCats.indexOf(cat)

            Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Row(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(8.dp))
                      .clickable { if (query.isEmpty()) onToggleCategory(cat) }
                      .padding(vertical = 2.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                  ) {
                    Icon(
                      imageVector =
                        if (isOpen) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Text(
                      text = cat,
                      style = MaterialTheme.typography.titleSmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Surface(shape = CircleShape, color = ext.chip) {
                      Text(
                        text = "${list.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                      )
                    }
                  }
                  Row {
                    IconButton(
                      onClick = { onMoveCategory(orderedCats, catIndexInFullOrder, -1) },
                      enabled = catIndexInFullOrder > 0 && query.isEmpty(),
                      modifier = Modifier.size(34.dp),
                    ) {
                      Icon(
                        Icons.Rounded.ArrowUpward,
                        contentDescription = "Move category up",
                        modifier = Modifier.size(16.dp),
                      )
                    }
                    IconButton(
                      onClick = { onMoveCategory(orderedCats, catIndexInFullOrder, 1) },
                      enabled = catIndexInFullOrder < orderedCats.lastIndex && query.isEmpty(),
                      modifier = Modifier.size(34.dp),
                    ) {
                      Icon(
                        Icons.Rounded.ArrowDownward,
                        contentDescription = "Move category down",
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                }

                AnimatedVisibility(visible = isOpen) {
                  Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    list.forEach { cmd ->
                      CommandCardItem(
                        command = cmd,
                        baseHost = uiState.prefs.espHost,
                        outletNames = uiState.prefs.outletNames,
                        irSignals = uiState.irSignals,
                        onCopyUrl = { url ->
                          clipboard.setText(AnnotatedString(url))
                          onShowToast("Endpoint URL copied")
                        },
                        onRun = {
                          performHaptic(haptics, uiState.prefs.hapticsEnabled)
                          onRunCommand(cmd.id, cmd.name)
                        },
                        onEdit = {
                          editingCommand = cmd
                          appendedPhraseDraft = null
                          editorVisible = true
                        },
                        onDelete = { commandToDelete = cmd },
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Clear All Commands Card
      item(key = "cmd_clear_all", contentType = "clear_all") {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(s.allCommandsTitle, style = MaterialTheme.typography.titleSmall)
              Surface(shape = CircleShape, color = ext.chip) {
                Text(
                  text = "${uiState.commands.size}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
              }
            }
            Button(
              onClick = { showClearAllConfirm = true },
              enabled = uiState.commands.isNotEmpty(),
              colors = ButtonDefaults.buttonColors(containerColor = ext.bad, contentColor = Color.White),
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
              modifier = Modifier.fillMaxWidth().height(42.dp).testTag("clear_all_commands_button"),
            ) {
              Text(s.clearAllCommands, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
            }
          }
        }
      }
    }
  }

  if (editorVisible) {
    CommandEditorSheet(
      initialCommand = editingCommand,
      initialPhraseDraft = appendedPhraseDraft,
      existingCategories = orderedCats,
      irSignals = uiState.irSignals,
      outletNames = uiState.prefs.outletNames,
      onDismiss = { editorVisible = false },
      onSave = { editId, name, cat, phrases, steps ->
        onSaveCommand(editId, name, cat, phrases, steps) {
          editorVisible = false
        }
      },
    )
  }

  commandToDelete?.let { cmd ->
    AlertDialog(
      onDismissRequest = { commandToDelete = null },
      title = { Text(s.deleteCommandTitle) },
      text = { Text("\"${cmd.name}\"") },
      confirmButton = {
        Button(
          onClick = {
            onDeleteCommand(cmd.id, cmd.name)
            commandToDelete = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = ext.bad, contentColor = Color.White),
        ) {
          Text(s.deleteWord)
        }
      },
      dismissButton = {
        TextButton(onClick = { commandToDelete = null }) { Text(s.cancel) }
      },
    )
  }

  if (showClearAllConfirm) {
    AlertDialog(
      onDismissRequest = { showClearAllConfirm = false },
      title = { Text(s.clearAllConfirmTitle) },
      text = { Text(s.clearAllConfirmBody) },
      confirmButton = {
        Button(
          onClick = {
            showClearAllConfirm = false
            onClearAllCommands()
          },
          colors = ButtonDefaults.buttonColors(containerColor = ext.bad, contentColor = Color.White),
        ) {
          Text(s.clearAllCommands)
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearAllConfirm = false }) { Text(s.cancel) }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommandCardItem(
  command: VoiceCommand,
  baseHost: String,
  outletNames: Map<Int, String>,
  irSignals: List<IrSignal>,
  onCopyUrl: (String) -> Unit,
  onRun: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  val ext = LocalVoiceHubColors.current
  val s = LocalAppStrings.current
  val endpointUrl =
    if (baseHost.isNotBlank()) "${baseHost.removeSuffix("/")}/api/run?id=${command.id}"
    else "/api/run?id=${command.id}"

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.background,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth().testTag("command_card_${command.id}"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = command.name,
          style = MaterialTheme.typography.titleSmall,
          modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          BadgeChip("${command.steps.size} ${s.stepsWord}")
          BadgeChip("${command.phrases.size} ${s.phrasesWord}")
        }
      }

      // Spoken Phrases
      if (command.phrases.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          command.phrases.forEach { phrase ->
            Surface(shape = CircleShape, color = ext.chip) {
              Text(
                text = phrase,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
              )
            }
          }
        }
      }

      // Ordered Steps
      if (command.steps.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
          Column {
            command.steps.forEachIndexed { idx, step ->
              if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
              val stepType = StepType.fromApi(step.type)
              val formattedVal = formatStepDescription(step, outletNames, irSignals, s)
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Box(
                  modifier = Modifier.size(18.dp).background(ext.chip, CircleShape),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = "${idx + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                  )
                }
                Surface(shape = RoundedCornerShape(5.dp), color = ext.chip) {
                  Text(
                    text = if (stepType == StepType.CLAP) s.v63.clapStepTypeLabel else stepType.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                  )
                }
                Text(
                  text = formattedVal,
                  style = MaterialTheme.typography.bodyMedium,
                  modifier = Modifier.weight(1f),
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      // Endpoint URL Copy Box
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = ext.chip,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(start = 8.dp, end = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = endpointUrl,
            fontFamily = JetBrainsMonoFontFamily,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = { onCopyUrl(endpointUrl) },
            modifier = Modifier.size(34.dp).testTag("copy_endpoint_${command.id}"),
          ) {
            Icon(
              Icons.Rounded.ContentCopy,
              contentDescription = stringResource(R.string.cd_copy_url),
              modifier = Modifier.size(14.dp),
            )
          }
        }
      }

      // Run / Edit / Delete
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Button(
          onClick = onRun,
          colors = ButtonDefaults.buttonColors(containerColor = ext.ok, contentColor = Color.White),
          shape = RoundedCornerShape(8.dp),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
          modifier = Modifier.weight(1f).height(44.dp).testTag("run_command_${command.id}"),
        ) {
          Icon(
            Icons.Rounded.PlayArrow,
            contentDescription = stringResource(R.string.cd_run_command),
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text(s.runBtn, style = MaterialTheme.typography.labelMedium)
        }
        OutlinedButton(
          onClick = onEdit,
          shape = RoundedCornerShape(8.dp),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
          modifier = Modifier.weight(1f).height(44.dp).testTag("edit_command_${command.id}"),
        ) {
          Icon(
            Icons.Rounded.Edit,
            contentDescription = stringResource(R.string.cd_edit_command),
            modifier = Modifier.size(15.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text(s.editWord, style = MaterialTheme.typography.labelMedium)
        }
        OutlinedButton(
          onClick = onDelete,
          shape = RoundedCornerShape(8.dp),
          border = BorderStroke(1.dp, ext.bad),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.bad),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
          modifier = Modifier.height(44.dp).testTag("delete_command_${command.id}"),
        ) {
          Icon(
            Icons.Rounded.Delete,
            contentDescription = stringResource(R.string.cd_delete_command),
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun BadgeChip(text: String) {
  val ext = LocalVoiceHubColors.current
  Surface(shape = CircleShape, color = ext.chip) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
    )
  }
}

private fun formatStepDescription(
  step: CommandStep,
  outletNames: Map<Int, String>,
  irSignals: List<IrSignal>,
  s: AppStrings,
): String {
  return when (StepType.fromApi(step.type)) {
    StepType.IR -> irSignals.firstOrNull { it.id.toString() == step.`val` }?.name ?: "#${step.`val`}"
    StepType.DELAY -> "${step.`val`} ${s.secUnit}"
    StepType.STRIP -> {
      val parts = step.`val`.split(':')
      val idx = parts.getOrNull(0)?.toIntOrNull() ?: 0
      val action =
        when (parts.getOrNull(1)) {
          "on" -> s.statusOn
          "off" -> s.statusOff
          "toggle" -> s.toggleAction
          else -> parts.getOrNull(1).orEmpty()
        }
      val target = if (idx == 0) s.allOutlets else (outletNames[idx - 1] ?: "${s.outletDefaultPrefix} $idx")
      "$target → $action"
    }
    StepType.CLAP ->
      when (step.`val`.trim().lowercase()) {
        "on" -> s.v63.clapStepOnShort
        "off" -> s.v63.clapStepOffShort
        "toggle" -> s.toggleAction
        else -> step.`val`
      }
    else -> step.`val`
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CommandEditorSheet(
  initialCommand: VoiceCommand?,
  initialPhraseDraft: String?,
  existingCategories: List<String>,
  irSignals: List<IrSignal>,
  outletNames: Map<Int, String>,
  onDismiss: () -> Unit,
  onSave: (Int, String, String, String, List<CommandStep>) -> Unit,
) {
  val s = LocalAppStrings.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var name by remember(initialCommand) { mutableStateOf(initialCommand?.name.orEmpty()) }
  var category by remember(initialCommand) { mutableStateOf(initialCommand?.cat.orEmpty()) }
  var phrasesText by remember(initialCommand, initialPhraseDraft) {
    val base = initialCommand?.phrases?.joinToString("\n").orEmpty()
    mutableStateOf(
      if (!initialPhraseDraft.isNullOrBlank()) {
        if (base.isBlank()) initialPhraseDraft else "$base\n$initialPhraseDraft"
      } else base,
    )
  }

  val steps = remember(initialCommand) {
    mutableStateListOf<CommandStep>().apply {
      if (initialCommand != null && initialCommand.steps.isNotEmpty()) {
        addAll(initialCommand.steps)
      } else {
        add(CommandStep(type = StepType.HTTP.apiValue, `val` = ""))
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp)
          .navigationBarsPadding()
          .padding(bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = if (initialCommand != null) "${s.editCommandPrefix}: ${initialCommand.name}" else s.addNewCommand,
        style = MaterialTheme.typography.headlineSmall,
      )

      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text(s.commandNameLabel) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("editor_name_input"),
      )

      OutlinedTextField(
        value = category,
        onValueChange = { category = it },
        label = { Text(s.categoryLabel) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("editor_category_input"),
      )

      if (existingCategories.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          existingCategories.forEach { cat ->
            FilterChip(
              selected = category.equals(cat, ignoreCase = true),
              onClick = { category = cat },
              label = { Text(cat) },
            )
          }
        }
      }

      OutlinedTextField(
        value = phrasesText,
        onValueChange = { phrasesText = it },
        label = { Text(s.spokenPhrasesLabel) },
        placeholder = { Text("turn on ceiling light\nشغل نور السقف") },
        minLines = 3,
        maxLines = 5,
        modifier = Modifier.fillMaxWidth().testTag("editor_phrases_input"),
      )

      Text(s.executionStepsLabel, style = MaterialTheme.typography.titleSmall)

      steps.forEachIndexed { idx, step ->
        StepEditorRow(
          index = idx,
          total = steps.size,
          step = step,
          irSignals = irSignals,
          outletNames = outletNames,
          onUpdate = { updated -> steps[idx] = updated },
          onMoveUp = {
            if (idx > 0) {
              val item = steps.removeAt(idx)
              steps.add(idx - 1, item)
            }
          },
          onMoveDown = {
            if (idx < steps.lastIndex) {
              val item = steps.removeAt(idx)
              steps.add(idx + 1, item)
            }
          },
          onRemove = {
            if (steps.size > 1) steps.removeAt(idx)
          },
        )
      }

      OutlinedButton(
        onClick = { steps.add(CommandStep(StepType.HTTP.apiValue, "")) },
        modifier = Modifier.fillMaxWidth().testTag("editor_add_step_button"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text(s.addStepBtn)
      }

      Button(
        onClick = { onSave(initialCommand?.id ?: 0, name, category, phrasesText, steps.toList()) },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().height(46.dp).testTag("editor_save_command_button"),
      ) {
        Text(if (initialCommand != null) s.updateCommandBtn else s.saveCommandBtn, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StepEditorRow(
  index: Int,
  total: Int,
  step: CommandStep,
  irSignals: List<IrSignal>,
  outletNames: Map<Int, String>,
  onUpdate: (CommandStep) -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  onRemove: () -> Unit,
) {
  val s = LocalAppStrings.current
  val stepType = StepType.fromApi(step.type)
  var typeMenuOpen by remember { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.background,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        ExposedDropdownMenuBox(
          expanded = typeMenuOpen,
          onExpandedChange = { typeMenuOpen = it },
          modifier = Modifier.weight(1f),
        ) {
          OutlinedTextField(
            value = if (stepType == StepType.CLAP) s.v63.clapStepTypeLabel else stepType.label,
            onValueChange = {},
            readOnly = true,
            label = { Text("${s.stepLabel} ${index + 1}") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuOpen) },
            modifier =
              Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
          )
          ExposedDropdownMenu(
            expanded = typeMenuOpen,
            onDismissRequest = { typeMenuOpen = false },
          ) {
            StepType.entries.forEach { t ->
              DropdownMenuItem(
                text = { Text(if (t == StepType.CLAP) s.v63.clapStepTypeLabel else t.label) },
                onClick = {
                  typeMenuOpen = false
                  val defaultVal =
                    when (t) {
                      StepType.STRIP -> "1:on"
                      StepType.IR -> irSignals.firstOrNull()?.id?.toString().orEmpty()
                      StepType.DELAY -> "5"
                      StepType.CLAP -> "on"
                      else -> ""
                    }
                  onUpdate(CommandStep(t.apiValue, defaultVal))
                },
              )
            }
          }
        }

        IconButton(onClick = onMoveUp, enabled = index > 0, modifier = Modifier.size(34.dp)) {
          Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move step up", modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onMoveDown, enabled = index < total - 1, modifier = Modifier.size(34.dp)) {
          Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move step down", modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onRemove, enabled = total > 1, modifier = Modifier.size(34.dp)) {
          Icon(
            Icons.Rounded.Close,
            contentDescription = "Remove step",
            tint = if (total > 1) LocalVoiceHubColors.current.bad else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      when (stepType) {
        StepType.IR -> {
          var irMenuOpen by remember { mutableStateOf(false) }
          val selectedName =
            irSignals.firstOrNull { it.id.toString() == step.`val` }?.name
              ?: if (irSignals.isEmpty()) s.noIrSaved else s.irSignalLabel
          ExposedDropdownMenuBox(
            expanded = irMenuOpen,
            onExpandedChange = { irMenuOpen = it },
          ) {
            OutlinedTextField(
              value = selectedName,
              onValueChange = {},
              readOnly = true,
              label = { Text(s.irSignalLabel) },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = irMenuOpen) },
              modifier =
                Modifier
                  .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                  .fillMaxWidth(),
            )
            ExposedDropdownMenu(
              expanded = irMenuOpen,
              onDismissRequest = { irMenuOpen = false },
            ) {
              irSignals.forEach { sig ->
                DropdownMenuItem(
                  text = { Text(sig.name) },
                  onClick = {
                    irMenuOpen = false
                    onUpdate(step.copy(`val` = sig.id.toString()))
                  },
                )
              }
            }
          }
        }
        StepType.STRIP -> {
          val parts = step.`val`.split(':')
          val currentOutlet = parts.getOrNull(0) ?: "1"
          val currentAction = parts.getOrNull(1) ?: "on"
          var outletMenuOpen by remember { mutableStateOf(false) }
          var actionMenuOpen by remember { mutableStateOf(false) }
          val outletOptions =
            listOf("0" to s.allOutlets) +
              (1..4).map { n -> n.toString() to (outletNames[n - 1] ?: "${s.outletDefaultPrefix} $n") }
          val actionOptions = listOf("on" to s.statusOn, "off" to s.statusOff, "toggle" to s.toggleAction)

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExposedDropdownMenuBox(
              expanded = outletMenuOpen,
              onExpandedChange = { outletMenuOpen = it },
              modifier = Modifier.weight(1f),
            ) {
              OutlinedTextField(
                value = outletOptions.firstOrNull { it.first == currentOutlet }?.second ?: "${s.outletDefaultPrefix} 1",
                onValueChange = {},
                readOnly = true,
                label = { Text(s.outletLabel) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = outletMenuOpen) },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
              )
              ExposedDropdownMenu(
                expanded = outletMenuOpen,
                onDismissRequest = { outletMenuOpen = false },
              ) {
                outletOptions.forEach { (k, label) ->
                  DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                      outletMenuOpen = false
                      onUpdate(step.copy(`val` = "$k:$currentAction"))
                    },
                  )
                }
              }
            }
            ExposedDropdownMenuBox(
              expanded = actionMenuOpen,
              onExpandedChange = { actionMenuOpen = it },
              modifier = Modifier.weight(1f),
            ) {
              OutlinedTextField(
                value = actionOptions.firstOrNull { it.first == currentAction }?.second ?: s.statusOn,
                onValueChange = {},
                readOnly = true,
                label = { Text(s.actionLabel) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = actionMenuOpen) },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
              )
              ExposedDropdownMenu(
                expanded = actionMenuOpen,
                onDismissRequest = { actionMenuOpen = false },
              ) {
                actionOptions.forEach { (k, label) ->
                  DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                      actionMenuOpen = false
                      onUpdate(step.copy(`val` = "$currentOutlet:$k"))
                    },
                  )
                }
              }
            }
          }
        }
        StepType.DELAY -> {
          OutlinedTextField(
            value = step.`val`,
            onValueChange = { onUpdate(step.copy(`val` = it)) },
            label = { Text(s.delaySecLabel) },
            placeholder = { Text("5") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
          )
        }
        StepType.CLAP -> {
          var clapMenuOpen by remember { mutableStateOf(false) }
          val clapOptions =
            listOf(
              "on" to s.v63.clapStepOn,
              "off" to s.v63.clapStepOff,
              "toggle" to s.toggleAction,
            )
          val currentAction = step.`val`.trim().lowercase().ifEmpty { "on" }
          ExposedDropdownMenuBox(
            expanded = clapMenuOpen,
            onExpandedChange = { clapMenuOpen = it },
          ) {
            OutlinedTextField(
              value = clapOptions.firstOrNull { it.first == currentAction }?.second ?: s.v63.clapStepOn,
              onValueChange = {},
              readOnly = true,
              label = { Text(s.actionLabel) },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = clapMenuOpen) },
              modifier =
                Modifier
                  .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                  .fillMaxWidth()
                  .testTag("clap_step_action_dropdown"),
            )
            ExposedDropdownMenu(
              expanded = clapMenuOpen,
              onDismissRequest = { clapMenuOpen = false },
            ) {
              clapOptions.forEach { (k, label) ->
                DropdownMenuItem(
                  text = { Text(label) },
                  onClick = {
                    clapMenuOpen = false
                    onUpdate(step.copy(`val` = k))
                  },
                )
              }
            }
          }
        }
        else -> {
          val placeholder =
            when (stepType) {
              StepType.HTTP -> "http://192.168.1.36/TOGGLE"
              StepType.WOL -> "D8:5E:D3:C2:A1:F8"
              StepType.RELAY -> "1:on  |  1:off  |  2:toggle"
              else -> ""
            }
          OutlinedTextField(
            value = step.`val`,
            onValueChange = { onUpdate(step.copy(`val` = it)) },
            label = { Text("${stepType.label} ${s.targetValueLabel}") },
            placeholder = { Text(placeholder) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
  }
}
