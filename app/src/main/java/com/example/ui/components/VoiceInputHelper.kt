package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.ui.theme.LocalAppStrings
import com.example.ui.util.findFragmentActivity

private enum class InlineSpeechPhase {
  IDLE,
  LISTENING,
  PROCESSING,
}

@Composable
fun rememberVoiceCommandTrigger(
  hapticsEnabled: Boolean,
  voiceLanguageTag: String = "ar-EG",
  onSpokenCommand: (String) -> Unit,
): () -> Unit {
  val context = LocalContext.current
  val s = LocalAppStrings.current
  val haptics = LocalHapticFeedback.current

  var speechPhase by remember { mutableStateOf(InlineSpeechPhase.IDLE) }
  var partialText by remember { mutableStateOf("") }
  var rmsLevel by remember { mutableFloatStateOf(0f) }
  var activeRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
  var showPermissionSettingsDialog by remember { mutableStateOf(false) }
  var lastActivityLaunchMs by remember { mutableLongStateOf(0L) }
  var isDisposed by remember { mutableStateOf(false) }
  val mainHandler = remember { Handler(Looper.getMainLooper()) }

  val releaseRecognizer: () -> Unit = {
    runCatching {
      activeRecognizer?.cancel()
      activeRecognizer?.destroy()
    }
    activeRecognizer = null
    speechPhase = InlineSpeechPhase.IDLE
    partialText = ""
    rmsLevel = 0f
  }

  DisposableEffect(Unit) {
    isDisposed = false
    onDispose {
      isDisposed = true
      mainHandler.removeCallbacksAndMessages(null)
      releaseRecognizer()
    }
  }

  fun nextFallbackLanguage(current: String?): String? =
    when (current) {
      "ar-EG" -> "ar-SA"
      "ar-SA" -> "ar"
      else -> null
    }

  fun startInlineSpeech(
    allowExplicitServiceRetry: Boolean = true,
    allowOnDeviceRetry: Boolean = true,
    languageTagOverride: String? = voiceLanguageTag.ifBlank { "ar-EG" },
  ) {
    val appContext = context.applicationContext
    val recognizer =
      createBestSpeechRecognizer(
        appContext = appContext,
        preferExplicitComponent = !allowExplicitServiceRetry && allowOnDeviceRetry,
        preferOnDevice = !allowOnDeviceRetry,
      )
    if (recognizer == null) {
      speechPhase = InlineSpeechPhase.IDLE
      Toast.makeText(context, s.smart.micNotAvailable, Toast.LENGTH_LONG).show()
      return
    }

    runCatching {
      activeRecognizer?.destroy()
      activeRecognizer = recognizer
      partialText = ""
      rmsLevel = 0f
      speechPhase = InlineSpeechPhase.LISTENING

      recognizer.setRecognitionListener(
        object : RecognitionListener {
          override fun onReadyForSpeech(params: Bundle?) {
            speechPhase = InlineSpeechPhase.LISTENING
          }

          override fun onBeginningOfSpeech() {
            speechPhase = InlineSpeechPhase.LISTENING
          }

          override fun onRmsChanged(rmsdB: Float) {
            rmsLevel = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
          }

          override fun onBufferReceived(buffer: ByteArray?) {}

          override fun onEndOfSpeech() {
            if (speechPhase == InlineSpeechPhase.LISTENING) {
              speechPhase = InlineSpeechPhase.PROCESSING
            }
          }

          override fun onError(error: Int) {
            runCatching { recognizer.destroy() }
            if (activeRecognizer === recognizer) activeRecognizer = null

            val isLanguageError =
              error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
            val nextLang = if (isLanguageError) nextFallbackLanguage(languageTagOverride) else null
            if (isLanguageError && (nextLang != null || languageTagOverride != null)) {
              mainHandler.post {
                if (!isDisposed) {
                  startInlineSpeech(
                    allowExplicitServiceRetry = allowExplicitServiceRetry,
                    allowOnDeviceRetry = allowOnDeviceRetry,
                    languageTagOverride = nextLang,
                  )
                }
              }
              return
            }

            val recoverableClientError =
              error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED ||
                error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY

            if (allowExplicitServiceRetry && recoverableClientError &&
              findRecognitionServiceComponent(appContext) != null
            ) {
              mainHandler.post {
                if (!isDisposed) {
                  startInlineSpeech(
                    allowExplicitServiceRetry = false,
                    allowOnDeviceRetry = allowOnDeviceRetry,
                    languageTagOverride = languageTagOverride,
                  )
                }
              }
              return
            }

            val shouldRetryOnDevice =
              allowOnDeviceRetry &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext) &&
                recoverableClientError

            if (shouldRetryOnDevice) {
              mainHandler.post {
                if (!isDisposed) {
                  startInlineSpeech(
                    allowExplicitServiceRetry = false,
                    allowOnDeviceRetry = false,
                    languageTagOverride = languageTagOverride,
                  )
                }
              }
              return
            }

            speechPhase = InlineSpeechPhase.IDLE
            partialText = ""
            rmsLevel = 0f

            val errMsg =
              when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                -> s.smart.micNoMatch
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                -> s.smart.micNetworkError
                SpeechRecognizer.ERROR_AUDIO -> s.smart.micAudioError
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> s.smart.micPermissionRequired
                else -> s.smart.micNotAvailable
              }
            Toast.makeText(context, errMsg, Toast.LENGTH_SHORT).show()
          }

          override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val spokenText = matches?.firstOrNull()?.trim().orEmpty()
            runCatching { recognizer.destroy() }
            if (activeRecognizer === recognizer) activeRecognizer = null
            speechPhase = InlineSpeechPhase.IDLE
            partialText = ""
            rmsLevel = 0f

            if (spokenText.isNotBlank()) {
              performHaptic(haptics, hapticsEnabled)
              onSpokenCommand(spokenText)
            } else {
              Toast.makeText(context, s.smart.micNoMatch, Toast.LENGTH_SHORT).show()
            }
          }

          override fun onPartialResults(partialResults: Bundle?) {
            val partial =
              partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
            if (!partial.isNullOrBlank()) {
              partialText = partial
            }
          }

          override fun onEvent(eventType: Int, params: Bundle?) {}
        },
      )

      val intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
          putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          if (!languageTagOverride.isNullOrBlank()) {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTagOverride)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTagOverride)
          }
          putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
          putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
          putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
      recognizer.startListening(intent)
    }.onFailure {
      releaseRecognizer()
      Toast.makeText(context, s.smart.micNotAvailable, Toast.LENGTH_LONG).show()
    }
  }

  val speechLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
      when (result.resultCode) {
        Activity.RESULT_OK -> {
          val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
          val spokenText = matches?.firstOrNull()?.trim().orEmpty()
          if (spokenText.isNotBlank()) {
            performHaptic(haptics, hapticsEnabled)
            onSpokenCommand(spokenText)
          } else {
            Toast.makeText(context, s.smart.micNoMatch, Toast.LENGTH_SHORT).show()
          }
        }
        Activity.RESULT_CANCELED -> {
          val elapsed = System.currentTimeMillis() - lastActivityLaunchMs
          if (elapsed in 0L..650L) {
            // External speech activity aborted immediately; fall back to inline SpeechRecognizer.
            startInlineSpeech()
          }
        }
        else -> {
          val elapsed = System.currentTimeMillis() - lastActivityLaunchMs
          if (result.resultCode == RecognizerIntent.RESULT_NO_MATCH && elapsed > 650L) {
            Toast.makeText(context, s.smart.micNoMatch, Toast.LENGTH_SHORT).show()
          } else {
            // Audio/client/server error or instant abort from external recognizer -> try inline SpeechRecognizer.
            startInlineSpeech()
          }
        }
      }
    }

  val launchSpeechInput: () -> Unit = {
    val activeLang = voiceLanguageTag.ifBlank { "ar-EG" }
    val promptLabel =
      if (activeLang.startsWith("ar")) "تحدث الآن بأمر للـ ESP32..." else s.smart.micPromptText
    val intent =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeLang)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, activeLang)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        putExtra(RecognizerIntent.EXTRA_PROMPT, promptLabel)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
      }
    val canResolveActivity =
      runCatching { intent.resolveActivity(context.packageManager) != null }.getOrDefault(false)
    if (canResolveActivity) {
      lastActivityLaunchMs = System.currentTimeMillis()
      val launched = runCatching { speechLauncher.launch(intent) }.isSuccess
      if (!launched) {
        startInlineSpeech()
      }
    } else {
      startInlineSpeech()
    }
  }

  val permissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
      if (isGranted) {
        launchSpeechInput()
      } else {
        val activity = context.findFragmentActivity()
        val canAskAgain =
          activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(
              activity,
              Manifest.permission.RECORD_AUDIO,
            )
        if (canAskAgain) {
          Toast.makeText(context, s.smart.micPermissionRequired, Toast.LENGTH_SHORT).show()
        } else {
          showPermissionSettingsDialog = true
        }
      }
    }

  if (speechPhase != InlineSpeechPhase.IDLE) {
    val pulseScale by animateFloatAsState(
      targetValue = 1f + (rmsLevel * 0.28f),
      animationSpec = tween(durationMillis = 120),
      label = "mic_rms_pulse",
    )
    AlertDialog(
      onDismissRequest = { releaseRecognizer() },
      icon = {
        Box(
          modifier =
            Modifier
              .size(60.dp)
              .scale(if (speechPhase == InlineSpeechPhase.LISTENING) pulseScale else 1f)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
          contentAlignment = Alignment.Center,
        ) {
          if (speechPhase == InlineSpeechPhase.PROCESSING) {
            CircularProgressIndicator(
              modifier = Modifier.size(26.dp),
              strokeWidth = 2.5.dp,
            )
          } else {
            Icon(
              Icons.Rounded.Mic,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(30.dp),
            )
          }
        }
      },
      title = {
        Text(
          text =
            if (speechPhase == InlineSpeechPhase.PROCESSING) s.smart.micProcessing
            else s.smart.micListening,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
        )
      },
      text = {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val idlePrompt =
            if (voiceLanguageTag.startsWith("ar", ignoreCase = true)) {
              "تحدث الآن بالعربية بأمر للـ ESP32..."
            } else {
              s.smart.micPromptText
            }
          Text(
            text = partialText.ifBlank { idlePrompt },
            style = MaterialTheme.typography.bodyMedium,
            color =
              if (partialText.isNotBlank()) MaterialTheme.colorScheme.onSurface
              else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }
      },
      confirmButton = {
        if (speechPhase == InlineSpeechPhase.LISTENING) {
          Button(
            onClick = {
              runCatching { activeRecognizer?.stopListening() }
              speechPhase = InlineSpeechPhase.PROCESSING
            },
          ) {
            Text(s.doneBtn)
          }
        }
      },
      dismissButton = {
        TextButton(onClick = { releaseRecognizer() }) {
          Text(s.cancel)
        }
      },
    )
  }

  if (showPermissionSettingsDialog) {
    AlertDialog(
      onDismissRequest = { showPermissionSettingsDialog = false },
      icon = {
        Icon(
          Icons.Rounded.Settings,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
      },
      title = { Text(s.smart.micBtnContentDesc, style = MaterialTheme.typography.titleMedium) },
      text = { Text(s.smart.micPermissionBlockedMsg, style = MaterialTheme.typography.bodyMedium) },
      confirmButton = {
        Button(
          onClick = {
            showPermissionSettingsDialog = false
            runCatching {
              context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                  data = Uri.fromParts("package", context.packageName, null)
                  addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
              )
            }
          },
        ) {
          Text(s.smart.micOpenSettingsBtn)
        }
      },
      dismissButton = {
        TextButton(onClick = { showPermissionSettingsDialog = false }) {
          Text(s.cancel)
        }
      },
    )
  }

  return {
    performHaptic(haptics, hapticsEnabled)
    if (speechPhase != InlineSpeechPhase.IDLE) {
      runCatching { activeRecognizer?.stopListening() }
      speechPhase = InlineSpeechPhase.PROCESSING
    } else {
      val hasPermission =
        ContextCompat.checkSelfPermission(
          context,
          Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

      if (hasPermission) {
        launchSpeechInput()
      } else {
        val launched =
          runCatching {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
          }.isSuccess
        if (!launched) {
          showPermissionSettingsDialog = true
        }
      }
    }
  }
}

private fun createBestSpeechRecognizer(
  appContext: Context,
  preferExplicitComponent: Boolean = false,
  preferOnDevice: Boolean = false,
): SpeechRecognizer? {
  if (preferOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    if (SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)) {
      return runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext) }.getOrNull()
    }
  }

  if (preferExplicitComponent) {
    val explicitComponent = findRecognitionServiceComponent(appContext)
    if (explicitComponent != null) {
      val explicitRecognizer =
        runCatching {
          SpeechRecognizer.createSpeechRecognizer(appContext, explicitComponent)
        }.getOrNull()
      if (explicitRecognizer != null) return explicitRecognizer
    }
  }

  if (SpeechRecognizer.isRecognitionAvailable(appContext)) {
    val defaultRecognizer = runCatching { SpeechRecognizer.createSpeechRecognizer(appContext) }.getOrNull()
    if (defaultRecognizer != null) return defaultRecognizer
  }

  if (!preferExplicitComponent) {
    val explicitComponent = findRecognitionServiceComponent(appContext)
    if (explicitComponent != null) {
      val explicitRecognizer =
        runCatching {
          SpeechRecognizer.createSpeechRecognizer(appContext, explicitComponent)
        }.getOrNull()
      if (explicitRecognizer != null) return explicitRecognizer
    }
  }

  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
    SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
  ) {
    return runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext) }.getOrNull()
  }

  return null
}

private fun findRecognitionServiceComponent(context: Context): ComponentName? =
  runCatching {
    val services =
      context.packageManager.queryIntentServices(
        Intent(RecognitionService.SERVICE_INTERFACE),
        0,
      )
    val preferred =
      services.firstOrNull {
        val pkg = it.serviceInfo?.packageName.orEmpty()
        pkg == "com.google.android.tts" ||
          pkg == "com.google.android.googlequicksearchbox" ||
          pkg == "com.google.android.as"
      } ?: services.firstOrNull()
    preferred?.serviceInfo?.let { ComponentName(it.packageName, it.name) }
  }.getOrNull()
