package com.example.ui.util

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

tailrec fun Context.findFragmentActivity(): FragmentActivity? =
  when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
  }

object BiometricAuthHelper {

  private const val ALLOWED_AUTHENTICATORS =
    BiometricManager.Authenticators.BIOMETRIC_WEAK or
      BiometricManager.Authenticators.DEVICE_CREDENTIAL

  fun canAuthenticate(context: Context): Boolean =
    runCatching {
      val biometricManager = BiometricManager.from(context)
      biometricManager.canAuthenticate(ALLOWED_AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    }.getOrDefault(false)

  fun authenticate(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    onSuccess: () -> Unit,
    onFailure: (String) -> Unit = {},
  ) {
    runCatching {
      val executor = ContextCompat.getMainExecutor(activity)
      val prompt =
        BiometricPrompt(
          activity,
          executor,
          object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
              super.onAuthenticationSucceeded(result)
              onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
              super.onAuthenticationError(errorCode, errString)
              if (
                errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                  errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                  errorCode != BiometricPrompt.ERROR_CANCELED
              ) {
                onFailure(errString.toString())
              }
            }

            override fun onAuthenticationFailed() {
              super.onAuthenticationFailed()
              onFailure("Authentication failed")
            }
          },
        )

      val promptInfo =
        BiometricPrompt.PromptInfo.Builder()
          .setTitle(title)
          .setSubtitle(subtitle)
          .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
          .build()

      prompt.authenticate(promptInfo)
    }.onFailure { err ->
      onFailure(err.localizedMessage ?: "Biometric authentication unavailable")
    }
  }
}
