package io.github.vedarathna.sociallink.time

import android.text.format.DateFormat
import io.github.vedarathna.sociallink.platform.AppContext

actual fun uses24Hours(): Boolean = DateFormat.is24HourFormat(AppContext.value)
