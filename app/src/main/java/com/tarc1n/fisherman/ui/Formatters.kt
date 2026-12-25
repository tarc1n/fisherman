package com.tarc1n.fisherman.ui

import java.util.Locale

internal fun formatCompactCount(value: Long): String = when {
    value >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
    value >= 1_000L -> String.format(Locale.US, "%dK", value / 1_000L)
    else -> value.toString()
}
