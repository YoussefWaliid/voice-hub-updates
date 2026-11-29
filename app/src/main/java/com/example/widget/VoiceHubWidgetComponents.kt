package com.example.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartService
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProvider as DayNightColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.MainActivity
import com.example.R
import com.example.data.local.UserPreferences
import com.example.data.model.ConnectionMode
import com.example.ui.theme.AppLanguage
import com.example.ui.theme.AppStrings
import com.example.ui.theme.ArabicStrings
import com.example.ui.theme.DarkBad
import com.example.ui.theme.DarkBadSoft
import com.example.ui.theme.DarkBadText
import com.example.ui.theme.DarkBg
import com.example.ui.theme.DarkCard
import com.example.ui.theme.DarkChip
import com.example.ui.theme.DarkLine
import com.example.ui.theme.DarkMuted
import com.example.ui.theme.DarkOk
import com.example.ui.theme.DarkPrimary
import com.example.ui.theme.DarkPrimarySoft
import com.example.ui.theme.DarkText
import com.example.ui.theme.DarkWarn
import com.example.ui.theme.EnglishStrings
import com.example.ui.theme.LightBad
import com.example.ui.theme.LightBadSoft
import com.example.ui.theme.LightBadText
import com.example.ui.theme.LightBg
import com.example.ui.theme.LightCard
import com.example.ui.theme.LightLine
import com.example.ui.theme.LightMuted
import com.example.ui.theme.LightOk
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.LightPrimarySoft
import com.example.ui.theme.LightText
import com.example.ui.theme.LightWarn
import com.example.ui.theme.LightWell
import com.example.ui.theme.ThemeMode
import java.util.Locale
import kotlin.math.roundToInt

data class WidgetPalette(
  val bg: ColorProvider,
  val card: ColorProvider,
  val well: ColorProvider,
  val text: ColorProvider,
  val muted: ColorProvider,
  val primary: ColorProvider,
  val primarySoft: ColorProvider,
  val ok: ColorProvider,
  val okSoft: ColorProvider,
  val okBorder: ColorProvider,
  val bad: ColorProvider,
  val badSoft: ColorProvider,
  val badText: ColorProvider,
  val warn: ColorProvider,
  val outline: ColorProvider,
  val transparent: ColorProvider,
) {
  companion object {
    private fun pick(mode: ThemeMode, day: Color, night: Color): ColorProvider =
      when (mode) {
        ThemeMode.LIGHT -> ColorProvider(day)
        ThemeMode.DARK -> ColorProvider(night)
        ThemeMode.SYSTEM -> DayNightColorProvider(day = day, night = night)
      }

    fun fromTheme(mode: ThemeMode): WidgetPalette =
      WidgetPalette(
        bg = pick(mode, LightCard, DarkBg),
        card = pick(mode, LightBg, DarkCard),
        well = pick(mode, LightWell, DarkChip),
        text = pick(mode, LightText, DarkText),
        muted = pick(mode, LightMuted, DarkMuted),
        primary = pick(mode, LightPrimary, DarkPrimary),
        primarySoft = pick(mode, LightPrimarySoft, DarkPrimarySoft),
        ok = pick(mode, LightOk, DarkOk),
        okSoft = pick(mode, Color(0xFFEAFBF0), Color(0xFF102A20)),
        okBorder = pick(mode, Color(0xFF86EFAC), Color(0xFF1E563B)),
        bad = pick(mode, LightBad, DarkBad),
        badSoft = pick(mode, LightBadSoft, DarkBadSoft),
        badText = pick(mode, LightBadText, DarkBadText),
        warn = pick(mode, LightWarn, DarkWarn),
        outline = pick(mode, LightLine, DarkLine),
        transparent = ColorProvider(Color.Transparent),
      )
  }
}

fun UserPreferences.widgetStrings(): AppStrings =
  if (language == AppLanguage.ARABIC) ArabicStrings else EnglishStrings

internal fun ltrIsolate(value: String): String = "\u2066$value\u2069"

internal fun buildWidgetStatusText(
  isAr: Boolean,
  isConfigured: Boolean,
  isRemote: Boolean,
  stripLive: Boolean,
  hubOnline: Boolean,
  totalWatts: Double,
  s: AppStrings,
): String =
  when {
    !isConfigured -> if (isAr) "اضبط IP" else s.setIpBtn
    stripLive -> {
      val modeTag = if (isRemote) s.modeRemoteShort else s.modeLocalShort
      if (totalWatts >= 1.0) {
        val wattsNum =
          if (totalWatts < 100.0) String.format(Locale.US, "%.1fW", totalWatts)
          else "${totalWatts.roundToInt()}W"
        val wattsToken = if (isAr) ltrIsolate(wattsNum) else wattsNum
        "$modeTag · $wattsToken"
      } else {
        modeTag
      }
    }
    hubOnline -> if (isAr) "المشترك مفصول" else "Unpaired"
    else -> s.connOffline
  }

internal fun buildWidgetSubtitleText(
  isAr: Boolean,
  isConfigured: Boolean,
  stripLive: Boolean,
  activeCount: Int,
  voltage: Float,
): String =
  when {
    !isConfigured ->
      if (isAr) "افتح التطبيق لإعداد الاتصال" else "Open app to configure connection"
    !stripLive ->
      if (isAr) "${ltrIsolate("0/4")} مخارج شغّالة" else "0/4 outlets on"
    else -> {
      val base =
        if (isAr) "${ltrIsolate("$activeCount/4")} مخارج شغّالة"
        else "$activeCount/4 outlets on"
      if (voltage > 0f) {
        val vNum = "${voltage.roundToInt()}V"
        val vToken = if (isAr) ltrIsolate(vNum) else vNum
        "$base · $vToken"
      } else {
        base
      }
    }
  }

@Composable
fun PowerStripWidgetCard(
  prefs: UserPreferences,
  snapshot: WidgetSnapshot,
  palette: WidgetPalette,
  s: AppStrings,
  isCompactHeight: Boolean = false,
) {
  val context = LocalContext.current
  val isRemote = prefs.connectionMode == ConnectionMode.REMOTE
  val isConfigured = if (isRemote) prefs.mqttHost.isNotBlank() else prefs.espHost.isNotBlank()
  val isAr = prefs.language == AppLanguage.ARABIC

  val strip = snapshot.stripStatus
  val stripLive = snapshot.hubOnline && strip?.on == true
  val activeCount = if (stripLive && strip != null) strip.o.count { it.isOn } else 0
  val totalWatts = if (stripLive && strip != null) strip.o.sumOf { it.w.toDouble() } else 0.0
  val voltage = if (stripLive && strip != null) strip.v else 0f

  val dotColor =
    when {
      !isConfigured -> palette.warn
      stripLive -> palette.ok
      snapshot.hubOnline -> palette.warn
      else -> palette.muted
    }

  val statusRightText =
    buildWidgetStatusText(
      isAr = isAr,
      isConfigured = isConfigured,
      isRemote = isRemote,
      stripLive = stripLive,
      hubOnline = snapshot.hubOnline,
      totalWatts = totalWatts,
      s = s,
    )

  val subtitleText =
    buildWidgetSubtitleText(
      isAr = isAr,
      isConfigured = isConfigured,
      stripLive = stripLive,
      activeCount = activeCount,
      voltage = voltage,
    )

  val tileHeight = if (isCompactHeight) 36.dp else 46.dp
  val btnHeight = if (isCompactHeight) 31.dp else 36.dp
  val vPad = if (isCompactHeight) 8.dp else 11.dp
  val hPad = if (isCompactHeight) 11.dp else 13.dp

  // Outer card frame with crisp 1.dp themed border; inner Column MUST keep <= 10 direct children for Glance!
  Box(
    modifier =
      GlanceModifier
        .fillMaxSize()
        .cornerRadius(22.dp)
        .background(palette.outline)
        .padding(1.dp),
  ) {
    Column(
      modifier =
        GlanceModifier
          .fillMaxSize()
          .cornerRadius(21.dp)
          .background(palette.bg)
          .padding(horizontal = hPad, vertical = vPad),
    ) {
      // Child 1: Header Row (Dot + Title -> opens app | Status + Refresh -> foreground service)
      Row(
        modifier = GlanceModifier.fillMaxWidth().padding(bottom = if (isCompactHeight) 1.dp else 2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>()),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              GlanceModifier
                .size(9.dp)
                .cornerRadius(99.dp)
                .background(dotColor),
          ) {}
          Spacer(GlanceModifier.width(7.dp))
          Text(
            text = s.powerStripTitle,
            style =
              TextStyle(
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
              ),
            maxLines = 1,
          )
        }

        Row(
          modifier =
            GlanceModifier
              .cornerRadius(99.dp)
              .padding(horizontal = 6.dp, vertical = 2.dp)
              .clickable(
                actionStartService(
                  intent = WidgetActionService.refreshIntent(context),
                  isForegroundService = true,
                ),
              ),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = statusRightText,
            style =
              TextStyle(
                color = if (stripLive) palette.primary else palette.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
              ),
            maxLines = 1,
          )
          Spacer(GlanceModifier.width(5.dp))
          Image(
            provider = ImageProvider(R.drawable.ic_widget_refresh),
            contentDescription = s.refresh,
            colorFilter = ColorFilter.tint(if (stripLive) palette.primary else palette.muted),
            modifier = GlanceModifier.size(14.dp),
          )
        }
      }

      // Child 2: Subtitle ("2/4 outlets on · 204V")
      Text(
        text = subtitleText,
        style =
          TextStyle(
            color = palette.muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
          ),
        modifier = GlanceModifier.fillMaxWidth().padding(bottom = if (isCompactHeight) 5.dp else 8.dp),
        maxLines = 1,
      )

      // Child 3: Continuous Pill Progress Bar (4 gapless segments inside rounded track)
      Box(
        modifier =
          GlanceModifier
            .fillMaxWidth()
            .padding(bottom = if (isCompactHeight) 6.dp else 9.dp),
      ) {
        Row(
          modifier =
            GlanceModifier
              .fillMaxWidth()
              .height(if (isCompactHeight) 4.dp else 5.dp)
              .cornerRadius(99.dp)
              .background(palette.well),
        ) {
          for (i in 0..3) {
            val filled = stripLive && i < activeCount
            Box(
              modifier =
                GlanceModifier
                  .defaultWeight()
                  .height(if (isCompactHeight) 4.dp else 5.dp)
                  .background(if (filled) palette.primary else palette.transparent),
            ) {}
          }
        }
      }

      // Child 4: Four Side-by-Side Outlet Tiles (Bordered Icon Card + Crisp Name Label)
      Row(
        modifier =
          GlanceModifier
            .fillMaxWidth()
            .padding(bottom = if (isCompactHeight) 6.dp else 9.dp),
      ) {
        for (idx in 0..3) {
          if (idx > 0) Spacer(GlanceModifier.width(6.dp))
          val outlet = strip?.o?.getOrNull(idx)
          val isOn = stripLive && outlet?.isOn == true
          val label =
            prefs.outletNames[idx]?.takeIf { it.isNotBlank() }
              ?: "${s.outletDefaultPrefix} ${idx + 1}"

          Column(
            modifier =
              GlanceModifier
                .defaultWeight()
                .clickable(
                  actionStartService(
                    intent = WidgetActionService.toggleOutletIntent(context, idx),
                    isForegroundService = true,
                  ),
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Box(
              modifier =
                GlanceModifier
                  .fillMaxWidth()
                  .height(tileHeight)
                  .cornerRadius(if (isCompactHeight) 11.dp else 14.dp)
                  .background(if (isOn) palette.primary else palette.outline)
                  .padding(1.dp),
            ) {
              Box(
                modifier =
                  GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(if (isCompactHeight) 10.dp else 13.dp)
                    .background(if (isOn) palette.primarySoft else palette.card),
                contentAlignment = Alignment.Center,
              ) {
                Image(
                  provider = ImageProvider(R.drawable.ic_widget_bolt),
                  contentDescription = label,
                  colorFilter = ColorFilter.tint(if (isOn) palette.primary else palette.muted),
                  modifier = GlanceModifier.size(if (isCompactHeight) 17.dp else 20.dp),
                )
              }
            }
            Spacer(GlanceModifier.height(if (isCompactHeight) 3.dp else 4.dp))
            Text(
              text = label,
              style =
                TextStyle(
                  color = if (isOn) palette.text else palette.muted,
                  fontSize = 10.5.sp,
                  fontWeight = if (isOn) FontWeight.Bold else FontWeight.Medium,
                  textAlign = TextAlign.Center,
                ),
              maxLines = 1,
            )
          }
        }
      }

      // Child 5: Subtle Divider Line
      Box(
        modifier =
          GlanceModifier
            .fillMaxWidth()
            .padding(bottom = if (isCompactHeight) 5.dp else 8.dp),
      ) {
        Box(
          modifier =
            GlanceModifier
              .fillMaxWidth()
              .height(1.dp)
              .background(palette.outline),
        ) {}
      }

      // Child 6: Bottom Action Row (All ON | All OFF)
      Row(
        modifier = GlanceModifier.fillMaxWidth().height(btnHeight),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            GlanceModifier
              .defaultWeight()
              .height(btnHeight)
              .cornerRadius(12.dp)
              .background(palette.okBorder)
              .padding(1.dp)
              .clickable(
                actionStartService(
                  intent = WidgetActionService.stripAllIntent(context, true),
                  isForegroundService = true,
                ),
              ),
        ) {
          Row(
            modifier =
              GlanceModifier
                .fillMaxSize()
                .cornerRadius(11.dp)
                .background(palette.okSoft)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Image(
              provider = ImageProvider(R.drawable.ic_widget_power),
              contentDescription = s.allOn,
              colorFilter = ColorFilter.tint(palette.ok),
              modifier = GlanceModifier.size(14.dp),
            )
            Spacer(GlanceModifier.width(6.dp))
            Text(
              text = s.allOn,
              style =
                TextStyle(
                  color = palette.ok,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                ),
              maxLines = 1,
            )
          }
        }

        Spacer(GlanceModifier.width(8.dp))

        Box(
          modifier =
            GlanceModifier
              .defaultWeight()
              .height(btnHeight)
              .cornerRadius(12.dp)
              .background(palette.outline)
              .padding(1.dp)
              .clickable(
                actionStartService(
                  intent = WidgetActionService.stripAllIntent(context, false),
                  isForegroundService = true,
                ),
              ),
        ) {
          Row(
            modifier =
              GlanceModifier
                .fillMaxSize()
                .cornerRadius(11.dp)
                .background(palette.card)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Image(
              provider = ImageProvider(R.drawable.ic_widget_power_off),
              contentDescription = s.allOff,
              colorFilter = ColorFilter.tint(palette.text),
              modifier = GlanceModifier.size(14.dp),
            )
            Spacer(GlanceModifier.width(6.dp))
            Text(
              text = s.allOff,
              style =
                TextStyle(
                  color = palette.text,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                ),
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

private fun deviceIconRes(key: com.example.data.model.ControlDeviceKey): Int =
  when (key) {
    com.example.data.model.ControlDeviceKey.CEIL -> R.drawable.ic_widget_ceil
    com.example.data.model.ControlDeviceKey.RING -> R.drawable.ic_widget_ring
    com.example.data.model.ControlDeviceKey.TV -> R.drawable.ic_widget_tv
    com.example.data.model.ControlDeviceKey.AC -> R.drawable.ic_widget_ac
  }

private fun com.example.data.model.ControlDeviceKey.widgetTitle(s: AppStrings): String =
  when (this) {
    com.example.data.model.ControlDeviceKey.CEIL -> s.ceilingLight
    com.example.data.model.ControlDeviceKey.RING -> s.ringLight
    com.example.data.model.ControlDeviceKey.TV -> s.tvName
    com.example.data.model.ControlDeviceKey.AC -> s.acName
  }

@Composable
fun ControlWidgetCard(
  prefs: UserPreferences,
  snapshot: WidgetSnapshot,
  palette: WidgetPalette,
  s: AppStrings,
  isCompactHeight: Boolean = false,
) {
  val context = LocalContext.current
  val isRemote = prefs.connectionMode == ConnectionMode.REMOTE
  val isConfigured = if (isRemote) prefs.mqttHost.isNotBlank() else prefs.espHost.isNotBlank()
  val isAr = prefs.language == AppLanguage.ARABIC
  val hubOnline = snapshot.hubOnline
  val clapOn = snapshot.clapOn == true

  val dotColor =
    when {
      !isConfigured -> palette.warn
      hubOnline -> palette.ok
      else -> palette.muted
    }

  val modeTag =
    when {
      !isConfigured -> if (isAr) "اضبط IP" else s.setIpBtn
      hubOnline -> if (isRemote) s.modeRemoteShort else s.modeLocalShort
      else -> s.connOffline
    }

  val tileHeight = if (isCompactHeight) 36.dp else 44.dp
  val btnHeight = if (isCompactHeight) 32.dp else 38.dp
  val vPad = if (isCompactHeight) 8.dp else 11.dp
  val hPad = if (isCompactHeight) 11.dp else 13.dp

  Box(
    modifier =
      GlanceModifier
        .fillMaxSize()
        .cornerRadius(22.dp)
        .background(palette.outline)
        .padding(1.dp),
  ) {
    Column(
      modifier =
        GlanceModifier
          .fillMaxSize()
          .cornerRadius(21.dp)
          .background(palette.bg)
          .padding(horizontal = hPad, vertical = vPad),
    ) {
      // Child 1: Header Row
      Row(
        modifier = GlanceModifier.fillMaxWidth().padding(bottom = if (isCompactHeight) 6.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>()),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              GlanceModifier
                .size(9.dp)
                .cornerRadius(99.dp)
                .background(dotColor),
          ) {}
          Spacer(GlanceModifier.width(7.dp))
          Text(
            text = s.smart.controlWidgetTitle,
            style =
              TextStyle(
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
              ),
            maxLines = 1,
          )
        }

        Row(
          modifier =
            GlanceModifier
              .cornerRadius(99.dp)
              .padding(horizontal = 6.dp, vertical = 2.dp)
              .clickable(
                actionStartService(
                  intent = WidgetActionService.refreshControlIntent(context),
                  isForegroundService = true,
                ),
              ),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = modeTag,
            style =
              TextStyle(
                color = if (hubOnline) palette.primary else palette.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
              ),
            maxLines = 1,
          )
          Spacer(GlanceModifier.width(5.dp))
          Image(
            provider = ImageProvider(R.drawable.ic_widget_refresh),
            contentDescription = s.refresh,
            colorFilter = ColorFilter.tint(if (hubOnline) palette.primary else palette.muted),
            modifier = GlanceModifier.size(14.dp),
          )
        }
      }

      // Child 2: 4 Room Device Tiles (Ceiling, Ring, TV, AC)
      Row(
        modifier =
          GlanceModifier
            .fillMaxWidth()
            .padding(bottom = if (isCompactHeight) 7.dp else 10.dp),
      ) {
        com.example.data.model.ControlDeviceKey.entries.forEachIndexed { idx, dev ->
          if (idx > 0) Spacer(GlanceModifier.width(6.dp))
          val live = snapshot.deviceStateFor(dev)
          val isOn =
            live?.isOn
              ?: (prefs.trackedDeviceStates[dev.key] == true)
          val activeGlow = hubOnline && isOn
          val label = dev.widgetTitle(s)

          Column(
            modifier =
              GlanceModifier
                .defaultWeight()
                .clickable(
                  actionStartService(
                    intent = WidgetActionService.toggleDeviceIntent(context, dev.key),
                    isForegroundService = true,
                  ),
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Box(
              modifier =
                GlanceModifier
                  .fillMaxWidth()
                  .height(tileHeight)
                  .cornerRadius(if (isCompactHeight) 11.dp else 14.dp)
                  .background(if (activeGlow) palette.primary else palette.outline)
                  .padding(1.dp),
            ) {
              Box(
                modifier =
                  GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(if (isCompactHeight) 10.dp else 13.dp)
                    .background(if (activeGlow) palette.primarySoft else palette.card),
                contentAlignment = Alignment.Center,
              ) {
                Image(
                  provider = ImageProvider(deviceIconRes(dev)),
                  contentDescription = label,
                  colorFilter = ColorFilter.tint(if (activeGlow) palette.primary else palette.muted),
                  modifier = GlanceModifier.size(if (isCompactHeight) 17.dp else 20.dp),
                )
              }
            }
            Spacer(GlanceModifier.height(if (isCompactHeight) 3.dp else 4.dp))
            Text(
              text = label,
              style =
                TextStyle(
                  color = if (activeGlow) palette.text else palette.muted,
                  fontSize = 10.sp,
                  fontWeight = if (activeGlow) FontWeight.Bold else FontWeight.Medium,
                  textAlign = TextAlign.Center,
                ),
              maxLines = 1,
            )
          }
        }
      }

      // Child 3: Bottom Row (Clap Toggle | Everything OFF)
      Row(
        modifier = GlanceModifier.fillMaxWidth().height(btnHeight),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val clapBorder = if (clapOn && !isRemote) palette.primary else palette.outline
        val clapBg = if (clapOn && !isRemote) palette.primarySoft else palette.card
        val clapFg = if (clapOn && !isRemote) palette.primary else palette.text

        Box(
          modifier =
            GlanceModifier
              .defaultWeight()
              .height(btnHeight)
              .cornerRadius(12.dp)
              .background(clapBorder)
              .padding(1.dp)
              .clickable(
                actionStartService(
                  intent = WidgetActionService.toggleClapIntent(context),
                  isForegroundService = true,
                ),
              ),
        ) {
          Row(
            modifier =
              GlanceModifier
                .fillMaxSize()
                .cornerRadius(11.dp)
                .background(clapBg)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Image(
              provider = ImageProvider(R.drawable.ic_clap_tile),
              contentDescription = s.v63.clapControlTitle,
              colorFilter = ColorFilter.tint(clapFg),
              modifier = GlanceModifier.size(14.dp),
            )
            Spacer(GlanceModifier.width(6.dp))
            Text(
              text = s.v63.clapControlTitle,
              style =
                TextStyle(
                  color = clapFg,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                ),
              maxLines = 1,
            )
          }
        }

        Spacer(GlanceModifier.width(8.dp))

        Box(
          modifier =
            GlanceModifier
              .defaultWeight()
              .height(btnHeight)
              .cornerRadius(12.dp)
              .background(palette.bad)
              .padding(1.dp)
              .clickable(
                actionStartService(
                  intent = WidgetActionService.everythingOffIntent(context),
                  isForegroundService = true,
                ),
              ),
        ) {
          Row(
            modifier =
              GlanceModifier
                .fillMaxSize()
                .cornerRadius(11.dp)
                .background(palette.badSoft)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Image(
              provider = ImageProvider(R.drawable.ic_widget_power_off),
              contentDescription = s.everythingOff,
              colorFilter = ColorFilter.tint(palette.badText),
              modifier = GlanceModifier.size(14.dp),
            )
            Spacer(GlanceModifier.width(6.dp))
            Text(
              text = s.everythingOff,
              style =
                TextStyle(
                  color = palette.badText,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                ),
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}
