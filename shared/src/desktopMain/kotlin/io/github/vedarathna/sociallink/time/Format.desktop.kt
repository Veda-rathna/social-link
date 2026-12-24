package io.github.vedarathna.sociallink.time

import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Locale

/** The program puts the system's own setting here. Until then the language decides. */
var hours24: () -> Boolean = { (DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault(Locale.Category.FORMAT)) as? SimpleDateFormat)?.toPattern()?.contains('a') != true }

actual fun uses24Hours(): Boolean = hours24()
