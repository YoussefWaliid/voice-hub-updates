package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AppLanguage
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily

@Composable
fun VoiceHubSplashOverlay(
  language: AppLanguage,
  modifier: Modifier = Modifier,
) {
  var entered by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { entered = true }

  val logoScale by
    animateFloatAsState(
      targetValue = if (entered) 1f else 0.88f,
      animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
      label = "splash_logo_scale",
    )

  val infinite = rememberInfiniteTransition(label = "splash_waves")
  val waveProgress by
    infinite.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(1150, easing = LinearEasing), RepeatMode.Restart),
      label = "splash_wave_progress",
    )
  val eqPhase by
    infinite.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(550, easing = FastOutSlowInEasing), RepeatMode.Reverse),
      label = "splash_eq_phase",
    )

  val isArabic = language == AppLanguage.ARABIC
  val subtitleText = if (isArabic) "تحكم منزلي ذكي · ESP32" else "ESP32 SMART VOICE HUB"
  val statusText = if (isArabic) "جاري التشغيل..." else "STARTING HUB..."

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(
              Color(0xFF0B1220),
              Color(0xFF0B1220),
              Color(0xFF0F172A),
            ),
          ),
        )
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .testTag("splash_overlay"),
  ) {
    // Atmospheric radial glow + expanding acoustic rings
    Canvas(modifier = Modifier.fillMaxSize()) {
      val center = Offset(size.width / 2f, size.height * 0.44f)
      val maxGlowRadius = size.minDimension * 0.56f

      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(
              Color(0x363B82F6),
              Color(0x1622D3EE),
              Color.Transparent,
            ),
            center = center,
            radius = maxGlowRadius,
          ),
        radius = maxGlowRadius,
        center = center,
      )

      for (i in 0..1) {
        val phase = (waveProgress + i * 0.5f) % 1f
        val ringRadius = 50.dp.toPx() + phase * 80.dp.toPx()
        val ringAlpha = (1f - phase) * 0.35f
        drawCircle(
          color = Color(0xFF38BDF8).copy(alpha = ringAlpha),
          radius = ringRadius,
          center = center,
          style = Stroke(width = 1.8.dp.toPx()),
        )
      }
    }

    // Single Regular App Logo + Typography (no double splash logo)
    Column(
      modifier =
        Modifier
          .align(Alignment.Center)
          .padding(bottom = 44.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Surface(
        shape = RoundedCornerShape(26.dp),
        color = Color(0xFF0B1220),
        border = BorderStroke(1.5.dp, Color(0x663B82F6)),
        shadowElevation = 14.dp,
        modifier =
          Modifier
            .size(96.dp)
            .graphicsLayer {
              scaleX = logoScale
              scaleY = logoScale
            },
      ) {
        Image(
          painter = painterResource(id = R.drawable.voice_hub_icon_1794686444914),
          contentDescription = "Voice Hub",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)),
        )
      }

      Spacer(Modifier.height(18.dp))

      Text(
        text = "Voice Hub",
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 29.sp,
        letterSpacing = (-0.5).sp,
        color = Color(0xFFF8FAFC),
      )

      Spacer(Modifier.height(6.dp))

      Surface(
        shape = CircleShape,
        color = Color(0xFF1B2740),
        border = BorderStroke(1.dp, Color(0x383B82F6)),
      ) {
        Text(
          text = subtitleText,
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.Medium,
          fontSize = 11.5.sp,
          letterSpacing = if (isArabic) 0.sp else 1.2.sp,
          color = Color(0xFF93C5FD),
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
      }
    }

    // Bottom Micro-Equalizer Loader
    Column(
      modifier =
        Modifier
          .align(Alignment.BottomCenter)
          .navigationBarsPadding()
          .padding(bottom = 28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val barFractions = listOf(0.45f, 0.9f, 0.65f, 1f, 0.5f)
        barFractions.forEachIndexed { idx, base ->
          val animatedH =
            if (idx % 2 == 0) 6.dp + (10.dp * base * eqPhase)
            else 6.dp + (10.dp * base * (1f - eqPhase))
          Box(
            modifier =
              Modifier
                .width(3.dp)
                .height(animatedH)
                .clip(CircleShape)
                .background(
                  if (idx == 2) Color(0xFF22D3EE) else Color(0xFF3B82F6),
                ),
          )
        }
      }
      Text(
        text = statusText,
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 10.5.sp,
        letterSpacing = 1.sp,
        color = Color(0xFF64748B),
      )
    }
  }
}
