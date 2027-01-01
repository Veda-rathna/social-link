@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.vedarathna.sociallink.ios

import io.github.vedarathna.sociallink.platform.DeviceLock
import kotlinx.coroutines.CompletableDeferred
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthentication

/** Face ID or Touch ID, or else the iPhone's own code. Null when the iPhone has none. */
internal fun screenLock(): DeviceLock? {
    if (!LAContext().canEvaluatePolicy(LAPolicyDeviceOwnerAuthentication, null)) return null
    return DeviceLock { title ->
        val answer = CompletableDeferred<Boolean>()
        LAContext().evaluatePolicy(LAPolicyDeviceOwnerAuthentication, title) { ok, _ -> answer.complete(ok) }
        answer.await()
    }
}
