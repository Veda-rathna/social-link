package io.github.vedarathna.sociallink.device

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import io.github.vedarathna.sociallink.platform.DeviceLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** The fingerprint, face, or else the PIN or pattern of the phone. Android can ask for all of them in one window since version 10. */
internal fun screenLock(context: Context): DeviceLock? {
    if (Build.VERSION.SDK_INT < 29 || context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure != true) return null
    return DeviceLock { title ->
        suspendCancellableCoroutine { done ->
            val stop = CancellationSignal()
            done.invokeOnCancellation { stop.cancel() }
            val window = BiometricPrompt.Builder(context).setTitle(title)
            if (Build.VERSION.SDK_INT >= 30) window.setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            else @Suppress("DEPRECATION") window.setDeviceCredentialAllowed(true)
            runCatching {
                window.build().authenticate(stop, context.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) { if (done.isActive) done.resume(true) }
                    override fun onAuthenticationError(code: Int, text: CharSequence?) { if (done.isActive) done.resume(false) }
                })
            }.onFailure { if (done.isActive) done.resume(false) }
        }
    }
}
