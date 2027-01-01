@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class)

package io.github.vedarathna.sociallink.platform

import kotlin.native.setUnhandledExceptionHook
import kotlin.native.terminateWithUnhandledException

internal actual fun onCrash(save: (Throwable) -> Unit) { setUnhandledExceptionHook { save(it); terminateWithUnhandledException(it) } }
