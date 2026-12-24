package io.github.vedarathna.sociallink.time

import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Locale

actual fun uses24Hours(): Boolean = (DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault(Locale.Category.FORMAT)) as? SimpleDateFormat)?.toPattern()?.contains('a') != true
