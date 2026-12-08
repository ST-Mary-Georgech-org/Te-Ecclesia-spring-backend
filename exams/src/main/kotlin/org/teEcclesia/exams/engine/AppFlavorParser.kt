package org.teEcclesia.exams.engine

import org.teEcclesia.exams.entity.enums.AppFlavor
import java.util.Locale

object AppFlavorParser {

    fun parse(headerValue: String?): AppFlavor {
        val normalized = headerValue?.trim()?.uppercase(Locale.ROOT) ?: return AppFlavor.ADULTS
        return AppFlavor.entries.firstOrNull { it.name == normalized } ?: AppFlavor.ADULTS
    }
}
