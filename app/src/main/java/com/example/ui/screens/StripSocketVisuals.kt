package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.DirectStripServerState
import com.example.data.model.StripConnectionMode
import com.example.data.model.StripOutlet
import com.example.data.model.StripRoom
import com.example.data.model.StripStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalVoiceHubColors
import java.util.Locale

@Composable
fun AnimatedPowerGlowLine(
  isConnected: Boolean,
  isAnimated: Boolean,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  if (!isConnected) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline, modifier = modifier)
    return
  }

  val sweep =
    if (isAnimated) {
      val infinite = rememberInfiniteTransition(label = "power_glow_line")
      val pos by
        infinite.animateFloat(
          initialValue = -0.35f,
          targetValue = 1.35f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 1750, easing = LinearEasing),
              repeatMode = RepeatMode.Restart,
            ),
          label = "power_glow_sweep",
        )
      pos
    } else {
      0.5f
    }

  val highlightColor = Color.White.copy(alpha = 0.72f)
  Canvas(modifier = modifier.fillMaxWidth().height(3.dp)) {
    val w = size.width
    val h = size.height
    drawRect(
      color = accentColor.copy(alpha = 0.20f),
      size = Size(w, h),
    )
    if (w > 0f) {
      val bandW = w * 0.42f
      val center = w * sweep
      val startX = center - bandW / 2f
      val endX = center + bandW / 2f
      drawRect(
        brush =
          Brush.horizontalGradient(
            colors =
              listOf(
                Color.Transparent,
                accentColor.copy(alpha = 0.85f),
                highlightColor,
                accentColor.copy(alpha = 0.85f),
                Color.Transparent,
              ),
            startX = startX,
            endX = endX,
          ),
        size = Size(w, h),
      )
    }
  }
}

@Composable
fun DoubleProngSocketBadge(
  isOn: Boolean,
  isLocked: Boolean = false,
  isFault: Boolean = false,
  badgeSize: Dp = 42.dp,
  modifier: Modifier = Modifier,
) {
  val ext = LocalVoiceHubColors.current
  val primary = MaterialTheme.colorScheme.primary
  val ringColor =
    when {
      isFault -> ext.bad
      isOn -> primary
      else -> MaterialTheme.colorScheme.outline
    }
  val fillColor =
    when {
      isFault -> ext.badSoft
      isOn -> MaterialTheme.colorScheme.surface
      else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
  val slotColor =
    when {
      isFault -> ext.bad
      isOn -> primary
      else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    }

  Box(
    modifier = modifier.size(badgeSize),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val strokePx = (this.size.minDimension * 0.065f).coerceAtLeast(2f)
      val radius = (this.size.minDimension - strokePx) / 2f
      drawCircle(color = fillColor, radius = radius)
      drawCircle(color = ringColor, radius = radius, style = Stroke(width = strokePx))
      val prongW = this.size.minDimension * 0.095f
      val prongH = this.size.minDimension * 0.34f
      val gap = this.size.minDimension * 0.16f
      val top = (this.size.height - prongH) / 2f
      val leftX = this.size.width / 2f - gap / 2f - prongW
      val rightX = this.size.width / 2f + gap / 2f
      val cr = CornerRadius(prongW / 2f, prongW / 2f)
      drawRoundRect(
        color = slotColor,
        topLeft = Offset(leftX, top),
        size = Size(prongW, prongH),
        cornerRadius = cr,
      )
      drawRoundRect(
        color = slotColor,
        topLeft = Offset(rightX, top),
        size = Size(prongW, prongH),
        cornerRadius = cr,
      )
    }
    if (isOn && !isFault && !isLocked) {
      Box(
        modifier =
          Modifier
            .align(Alignment.TopEnd)
            .size(9.dp)
            .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
            .background(ext.ok, CircleShape),
      )
    }
    if (isLocked) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.warn),
        modifier = Modifier.align(Alignment.BottomEnd).size(17.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            Icons.Rounded.Lock,
            contentDescription = null,
            tint = ext.warn,
            modifier = Modifier.size(10.dp),
          )
        }
      }
    }
  }
}

@Composable
fun OutletTemperaturePill(
  tempC: Int,
  hasTelemetry: Boolean,
  modifier: Modifier = Modifier,
) {
  val ext = LocalVoiceHubColors.current
  val validTemp = hasTelemetry && tempC > 0
  val tint =
    when {
      !validTemp -> MaterialTheme.colorScheme.onSurfaceVariant
      tempC >= 60 -> ext.bad
      tempC >= 45 -> ext.warn
      else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
  val bg =
    when {
      !validTemp -> MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
      tempC >= 60 -> ext.badSoft
      tempC >= 45 -> ext.warn.copy(alpha = 0.14f)
      else -> MaterialTheme.colorScheme.surface
    }

  Surface(
    shape = CircleShape,
    color = bg,
    border =
      BorderStroke(
        0.75.dp,
        if (tempC >= 45 && validTemp) tint.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.outline,
      ),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.DeviceThermostat,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(11.dp),
      )
      Text(
        text = if (validTemp) "${tempC}°C" else "--°C",
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        color = tint,
      )
    }
  }
}

@Composable
fun StripCompactModeBar(
  connectionMode: StripConnectionMode,
  directState: DirectStripServerState,
  onSelectMode: (StripConnectionMode) -> Unit,
  onOpenDirectGuide: () -> Unit,
) {
  val ext = LocalVoiceHubColors.current
  val s = LocalAppStrings.current
  val isDirect = connectionMode == StripConnectionMode.DIRECT_LAN

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.weight(1f),
    ) {
      Row(
        modifier = Modifier.padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        StripModeTabPill(
          selected = !isDirect,
          label = s.strip.stripModeHubTiny,
          icon = Icons.Rounded.Router,
          onClick = { onSelectMode(StripConnectionMode.ESP32_HUB) },
          testTag = "strip_mode_hub",
          modifier = Modifier.weight(1f),
        )
        StripModeTabPill(
          selected = isDirect,
          label = s.strip.stripModeDirectTiny,
          icon = Icons.Rounded.WifiTethering,
          onClick = { onSelectMode(StripConnectionMode.DIRECT_LAN) },
          testTag = "strip_mode_direct",
          modifier = Modifier.weight(1f),
        )
      }
    }

    if (isDirect) {
      val dotColor = if (directState.isConnected) ext.ok else MaterialTheme.colorScheme.primary
      val label =
        when {
          directState.isConnected ->
            "${directState.phoneIp.ifBlank { "LAN" }}:${directState.port}"
          directState.phoneIp.isNotBlank() ->
            "${directState.phoneIp}:${directState.port}"
          else -> s.strip.stripDirectOpenWifiBtn
        }
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier =
          Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenDirectGuide)
            .testTag("strip_direct_setup_chip"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = s.strip.stripDirectGuideTitle,
            tint = dotColor,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun StripModeTabPill(
  selected: Boolean,
  label: String,
  icon: ImageVector,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val bg by animateColorAsState(
    targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
    label = "strip_mode_bg",
  )
  val fg = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
  Row(
    modifier =
      modifier
        .height(34.dp)
        .clip(RoundedCornerShape(11.dp))
        .background(bg)
        .clickable(onClick = onClick)
        .padding(horizontal = 8.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
    Spacer(Modifier.width(5.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      color = fg,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun StripCompactHeroCard(
  isConnected: Boolean,
  isDirectMode: Boolean,
  isStale: Boolean,
  isAnimated: Boolean,
  totalWatts: Float,
  volts: Float,
  maxTempC: Int,
  todayKwh: Double,
  activeCount: Int,
  pulseAlpha: Float,
  onStatusBadgeClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val ext = LocalVoiceHubColors.current
  val s = LocalAppStrings.current
  val primary = MaterialTheme.colorScheme.primary
  val displayVolts = if (volts > 0f) volts else 220f
  val hasRealVolts = volts > 0f
  val amps = totalWatts / displayVolts

  val statusDotColor =
    when {
      !isConnected -> MaterialTheme.colorScheme.onSurfaceVariant
      isStale -> ext.warn
      else -> ext.ok
    }
  val glowColor =
    when {
      !isConnected -> MaterialTheme.colorScheme.outline
      isStale -> ext.warn
      else -> primary
    }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    tonalElevation = 1.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.Bottom,
          modifier = Modifier.weight(1f),
        ) {
          Text(
            text = String.format(Locale.US, "%.1f", totalWatts),
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            color = if (isConnected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 30.sp,
          )
          Spacer(Modifier.width(4.dp))
          Text(
            text = "W",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 3.dp),
          )
          Spacer(Modifier.width(12.dp))
          Column(modifier = Modifier.padding(bottom = 2.dp)) {
            Text(
              text =
                String.format(
                  Locale.US,
                  "%s%.2fA · %s%.0fV",
                  if (hasRealVolts) "" else "≈",
                  amps,
                  if (hasRealVolts) "" else "~",
                  displayVolts,
                ),
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 11.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
            Text(
              text = "${activeCount}/4 ${s.activeLabel} · ${String.format(Locale.US, "%.2f", todayKwh)} kWh",
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 10.5.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
          }
        }

        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier =
              if (onStatusBadgeClick != null) {
                Modifier.clip(CircleShape).clickable(onClick = onStatusBadgeClick)
              } else {
                Modifier
              },
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Box(
                modifier =
                  Modifier
                    .size(7.dp)
                    .alpha(if (isConnected && !isStale) pulseAlpha else 1f)
                    .background(statusDotColor, CircleShape),
              )
              Text(
                text =
                  when {
                    !isConnected -> s.offlineBadge
                    isStale -> s.staleBadge
                    isDirectMode -> s.strip.stripDirectBadge
                    else -> s.liveBadge
                  },
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          OutletTemperaturePill(
            tempC = maxTempC,
            hasTelemetry = isConnected && maxTempC > 0,
          )
        }
      }

      AnimatedPowerGlowLine(
        isConnected = isConnected,
        isAnimated = isAnimated,
        accentColor = glowColor,
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Strip2x2GridPanel(
  stripName: String,
  strip: StripStatus?,
  isConnected: Boolean,
  outletNames: Map<Int, String>,
  rooms: List<StripRoom>,
  lockedTargets: Set<Int>,
  confirmArmIndex: Int?,
  searchQuery: String,
  onOutletTap: (Int) -> Unit,
  onOutletLongPress: (Int) -> Unit,
  onMasterTap: () -> Unit,
  onRefreshClick: () -> Unit,
) {
  val ext = LocalVoiceHubColors.current
  val s = LocalAppStrings.current
  val primary = MaterialTheme.colorScheme.primary
  val volts = if (strip != null && strip.v > 0f) strip.v else 220f
  val approxPrefix = if (strip != null && strip.v > 0f) "" else "≈"
  val activeCount = strip?.o?.count { it.isOn } ?: 0
  val totalWatts = strip?.o?.sumOf { it.w.toDouble() }?.toFloat() ?: 0f
  val query = searchQuery.trim().lowercase()

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    tonalElevation = 1.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column {
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier =
              Modifier
                .size(8.dp)
                .background(if (isConnected) ext.ok else MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
          )
          Text(
            text = stripName.ifBlank { s.powerStripTitle },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Surface(
            shape = CircleShape,
            color = if (isConnected && activeCount > 0) ext.chip else MaterialTheme.colorScheme.background,
            border = BorderStroke(0.75.dp, if (isConnected && activeCount > 0) primary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline),
          ) {
            Text(
              text = if (isConnected) "$activeCount/4" else "—",
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp,
              color = if (isConnected && activeCount > 0) primary else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = String.format(Locale.US, "%.1f W", totalWatts),
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp,
            color = if (isConnected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          IconButton(
            onClick = onRefreshClick,
            modifier = Modifier.minimumInteractiveComponentSize().size(48.dp).testTag("strip_refresh_button"),
          ) {
            Icon(
              Icons.Rounded.Refresh,
              contentDescription = stringResource(R.string.cd_refresh),
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outline)

      // Recessed Well (matching Voice Hub ControlScreen tactile palette)
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = ext.well,
        modifier = Modifier.fillMaxWidth().padding(10.dp),
      ) {
        Box(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (rowIdx in 0..1) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                for (colIdx in 0..1) {
                  val idx = rowIdx * 2 + colIdx
                  val outlet = strip?.o?.getOrNull(idx) ?: StripOutlet()
                  val name = outletNames[idx] ?: "${s.outletDefaultPrefix} ${idx + 1}"
                  val room = rooms.firstOrNull { idx in it.outletIndices }
                  val matchesSearch =
                    query.isEmpty() ||
                      name.lowercase().contains(query) ||
                      (room?.name?.lowercase()?.contains(query) == true)
                  val active = isConnected && outlet.isOn
                  val isLocked = idx in lockedTargets
                  val isArmed = confirmArmIndex == idx
                  val ampStr = approxPrefix + String.format(Locale.US, "%.2f A", outlet.w / volts)

                  val tileBg by animateColorAsState(
                    targetValue =
                      when {
                        isArmed -> ext.warn.copy(alpha = 0.14f)
                        !outlet.isHealthy -> ext.badSoft
                        active -> ext.onSoft
                        else -> MaterialTheme.colorScheme.background
                      },
                    label = "strip_tile_bg_$idx",
                  )
                  val borderColor by animateColorAsState(
                    targetValue =
                      when {
                        isArmed -> ext.warn
                        !outlet.isHealthy -> ext.bad
                        active -> primary.copy(alpha = 0.65f)
                        else -> MaterialTheme.colorScheme.outline
                      },
                    label = "strip_tile_border_$idx",
                  )

                  Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = tileBg,
                    border = BorderStroke(if (active || isArmed || !outlet.isHealthy) 1.5.dp else 1.dp, borderColor),
                    modifier =
                      Modifier
                        .weight(1f)
                        .heightIn(min = 146.dp)
                        .alpha(
                          when {
                            !matchesSearch -> 0.25f
                            !isConnected -> 0.58f
                            else -> 1f
                          },
                        )
                        .clip(RoundedCornerShape(13.dp))
                        .combinedClickable(
                          enabled = isConnected,
                          onClick = { onOutletTap(idx) },
                          onLongClick = { onOutletLongPress(idx) },
                        )
                        .testTag("strip_detail_outlet_$idx"),
                  ) {
                    Column(
                      modifier = Modifier.fillMaxWidth().padding(12.dp),
                      verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                      ) {
                        if (colIdx == 0) {
                          Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                          ) {
                            DoubleProngSocketBadge(
                              isOn = active,
                              isLocked = isLocked,
                              isFault = !outlet.isHealthy,
                              badgeSize = 40.dp,
                            )
                            if (!outlet.isHealthy) {
                              Icon(
                                Icons.Rounded.WarningAmber,
                                contentDescription = "Fault",
                                tint = ext.bad,
                                modifier = Modifier.size(15.dp),
                              )
                            }
                          }
                          OutletTemperaturePill(
                            tempC = outlet.t,
                            hasTelemetry = isConnected,
                          )
                        } else {
                          OutletTemperaturePill(
                            tempC = outlet.t,
                            hasTelemetry = isConnected,
                          )
                          Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                          ) {
                            if (!outlet.isHealthy) {
                              Icon(
                                Icons.Rounded.WarningAmber,
                                contentDescription = "Fault",
                                tint = ext.bad,
                                modifier = Modifier.size(15.dp),
                              )
                            }
                            DoubleProngSocketBadge(
                              isOn = active,
                              isLocked = isLocked,
                              isFault = !outlet.isHealthy,
                              badgeSize = 40.dp,
                            )
                          }
                        }
                      }

                      Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (colIdx == 1) Alignment.End else Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                      ) {
                        Text(
                          text = if (isArmed) s.strip.stripDoubleTapHint else name,
                          style = MaterialTheme.typography.titleSmall,
                          fontWeight = FontWeight.Bold,
                          color = if (isArmed) ext.warn else MaterialTheme.colorScheme.onSurface,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        if (room != null) {
                          Text(
                            text = room.name,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                        Text(
                          text =
                            if (!isConnected) "—"
                            else if (active) String.format(Locale.US, "%.1f W", outlet.w)
                            else s.statusOff,
                          fontFamily = if (active || !isConnected) JetBrainsMonoFontFamily else MaterialTheme.typography.labelMedium.fontFamily,
                          fontWeight = FontWeight.Bold,
                          fontSize = 15.sp,
                          color = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                          text = if (active) ampStr else "0.00 A",
                          fontFamily = JetBrainsMonoFontFamily,
                          fontSize = 11.sp,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 1,
                        )
                      }
                    }
                  }
                }
              }
            }
          }

          MasterHubCenterButton(
            strip = strip,
            isConnected = isConnected,
            isLocked = -1 in lockedTargets,
            hubOn = isConnected && activeCount > 0,
            onClick = onMasterTap,
            modifier = Modifier.align(Alignment.Center),
          )
        }
      }

      Text(
        text = s.longPressRenameHint,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
      )
    }
  }
}

@Composable
private fun MasterHubCenterButton(
  strip: StripStatus?,
  isConnected: Boolean,
  isLocked: Boolean,
  hubOn: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val ext = LocalVoiceHubColors.current
  val primary = MaterialTheme.colorScheme.primary
  val centerBg by animateColorAsState(
    targetValue =
      when {
        isLocked -> ext.warn.copy(alpha = 0.22f)
        hubOn -> primary
        else -> MaterialTheme.colorScheme.surface
      },
    label = "strip_master_bg",
  )
  val iconTint =
    when {
      isLocked -> ext.warn
      hubOn -> Color.White
      else -> primary
    }

  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Surface(
      shape = CircleShape,
      color = centerBg,
      shadowElevation = if (hubOn) 6.dp else 2.dp,
      border = BorderStroke(3.dp, ext.well),
      modifier =
        Modifier
          .size(56.dp)
          .clip(CircleShape)
          .clickable(enabled = isConnected, onClick = onClick)
          .alpha(if (isConnected) 1f else 0.55f)
          .testTag("strip_master_hub_button"),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.PowerSettingsNew,
          contentDescription = stringResource(R.string.cd_master_power),
          tint = iconTint,
          modifier = Modifier.size(24.dp),
        )
      }
    }

    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        for (i in 0..3) {
          val lit = isConnected && (strip?.o?.getOrNull(i)?.isOn == true)
          Box(
            modifier =
              Modifier
                .size(5.dp)
                .background(
                  if (lit) ext.ok else MaterialTheme.colorScheme.outline,
                  CircleShape,
                ),
          )
        }
      }
    }
  }
}

@Composable
fun StripDirectFailoverDialog(
  directState: DirectStripServerState,
  espHostIp: String,
  onDismiss: () -> Unit,
  onCopyIp: (String) -> Unit,
  onRestartServer: () -> Unit,
  onOpenWifiSettings: () -> Unit,
) {
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  val hasPhoneIp = directState.phoneIp.isNotBlank()
  val cleanEspIp =
    espHostIp
      .trim()
      .removePrefix("http://")
      .removePrefix("https://")
      .substringBefore("/")
      .substringBefore(":")

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          Icons.Rounded.WifiTethering,
          contentDescription = null,
          tint = if (directState.isConnected) ext.ok else MaterialTheme.colorScheme.primary,
        )
        Text(
          text = s.strip.stripDirectGuideTitle,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Fast Failover without MTTL Control
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = ext.chip,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        ) {
          Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = s.strip.stripDirectNoMttlTip,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            if (cleanEspIp.isNotBlank()) {
              Text(
                text = "${s.strip.stripDirectEspIpLabel}: $cleanEspIp",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (cleanEspIp.isNotBlank()) {
                OutlinedButton(
                  onClick = { onCopyIp(cleanEspIp) },
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  modifier = Modifier.weight(1f).height(40.dp).testTag("strip_direct_copy_esp"),
                ) {
                  Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(s.strip.stripDirectCopyEspBtn, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
              }
              Button(
                onClick = onOpenWifiSettings,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f).height(40.dp).testTag("strip_direct_wifi_settings"),
              ) {
                Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(s.strip.stripDirectOpenWifiBtn, style = MaterialTheme.typography.labelSmall, maxLines = 1)
              }
            }
          }
        }

        // 2. TCP :10086 Server & Diagnostics
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.background,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
          Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = s.strip.stripDirectDiagLabel,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text =
                if (hasPhoneIp) "${s.strip.stripDirectListening} ${directState.phoneIp}:${directState.port}"
                else s.strip.stripDirectNoWifiIp,
              fontFamily = if (hasPhoneIp) JetBrainsMonoFontFamily else MaterialTheme.typography.labelSmall.fontFamily,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = if (directState.isConnected) ext.ok else MaterialTheme.colorScheme.onSurface,
            )
            if (directState.lastClientIp.isNotBlank()) {
              Text(
                text = "Peer: ${directState.lastClientIp} · ${directState.lastRxNote}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (directState.lastError.isNotBlank()) {
              Text(
                text = directState.lastError,
                fontSize = 11.sp,
                color = ext.bad,
              )
            }
            Spacer(Modifier.height(4.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (hasPhoneIp) {
                OutlinedButton(
                  onClick = { onCopyIp(directState.phoneIp) },
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  modifier = Modifier.weight(1f).height(38.dp).testTag("strip_direct_copy_ip"),
                ) {
                  Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(s.strip.stripDirectCopyIpBtn, style = MaterialTheme.typography.labelSmall)
                }
              }
              OutlinedButton(
                onClick = onRestartServer,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f).height(38.dp).testTag("strip_direct_restart"),
              ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(s.strip.stripDirectRestartBtn, style = MaterialTheme.typography.labelSmall)
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text(s.doneBtn) }
    },
  )
}
