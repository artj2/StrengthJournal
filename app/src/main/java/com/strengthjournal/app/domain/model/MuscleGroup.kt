package com.strengthjournal.app.domain.model

import androidx.annotation.StringRes
import com.strengthjournal.app.R

enum class MuscleGroup(@get:StringRes val labelRes: Int) {
    CHEST(R.string.muscle_chest),
    BACK(R.string.muscle_back),
    SHOULDERS(R.string.muscle_shoulders),
    BICEPS(R.string.muscle_biceps),
    TRICEPS(R.string.muscle_triceps),
    QUADS(R.string.muscle_quads),
    HAMSTRINGS(R.string.muscle_hamstrings),
    GLUTES(R.string.muscle_glutes),
    CALVES(R.string.muscle_calves),
    CORE(R.string.muscle_core),
    FULL_BODY(R.string.muscle_full_body),
    OTHER(R.string.muscle_other);

    companion object {
        fun encodeList(groups: List<MuscleGroup>): String {
            return groups.distinct().joinToString(",") { it.name }
        }

        fun decodeList(csv: String): List<MuscleGroup> {
            return csv.split(",")
                .mapNotNull { token ->
                    val trimmed = token.trim()
                    if (trimmed.isEmpty()) null
                    else runCatching { valueOf(trimmed) }.getOrNull()
                }
                .distinct()
        }
    }
}
