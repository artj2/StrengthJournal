package com.strengthjournal.app.domain

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DownhillSkiing
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Rowing
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.strengthjournal.app.R
import com.strengthjournal.app.data.remote.ExerciseNameFormatter
import java.util.Locale
import kotlin.math.abs

data class ActivityVisualStyle(
    val canonicalTypeKey: String,
    val label: String,
    val color: Color,
    val icon: ImageVector,
    val usesSpeedInsteadOfPace: Boolean
)

object ActivityTypeVisuals {

    const val TYPE_STRENGTH = "strength"
    const val TYPE_RUNNING = "running"
    const val TYPE_HIKING = "hiking"
    const val TYPE_WALKING = "walking"
    const val TYPE_CYCLING = "cycling"
    const val TYPE_SWIMMING = "swimming"
    const val TYPE_ROWING = "rowing"
    const val TYPE_CLIMBING = "climbing"
    const val TYPE_YOGA = "yoga"
    const val TYPE_SKIING = "skiing"
    const val TYPE_RACQUET = "racquet"
    const val TYPE_CARDIO = "cardio"

    private val FALLBACK_PALETTE = listOf(
        Color(0xFFD97706),
        Color(0xFF0D9488),
        Color(0xFF7C3AED),
        Color(0xFFDB2777),
        Color(0xFF2563EB),
        Color(0xFF65A30D),
        Color(0xFFDC2626),
        Color(0xFF0891B2)
    )

    fun canonicalize(rawTypeKey: String): String {
        val key = rawTypeKey.trim().lowercase(Locale.US)
        if (key.isEmpty()) return "other"

        return when {
            key == "strength_training" || key.contains("strength") -> TYPE_STRENGTH
            key == "running" || key.contains("run") -> TYPE_RUNNING
            key.contains("hik") || key == "mountaineering" -> TYPE_HIKING
            key.contains("walk") -> TYPE_WALKING
            key.contains("cycl") || key.contains("bik") || key == "virtual_ride" -> TYPE_CYCLING
            key.contains("swim") -> TYPE_SWIMMING
            key.contains("row") || key.contains("kayak") || key.contains("paddle") || key.contains("canoe") -> TYPE_ROWING
            key.contains("climb") || key.contains("boulder") -> TYPE_CLIMBING
            key.contains("yoga") || key.contains("pilates") || key.contains("breath") || key.contains("stretch") -> TYPE_YOGA
            key.contains("ski") || key.contains("snowboard") -> TYPE_SKIING
            key.contains("tennis") || key.contains("squash") || key.contains("badminton") ||
                key.contains("padel") || key.contains("pickleball") -> TYPE_RACQUET
            key == "elliptical" || key == "stair_climbing" || key == "hiit" ||
                key.contains("cardio") || key == "fitness_equipment" -> TYPE_CARDIO
            else -> key
        }
    }

    fun resolve(context: Context, canonicalTypeKey: String, rawTypeKey: String = canonicalTypeKey): ActivityVisualStyle {
        return when (canonicalTypeKey) {
            TYPE_STRENGTH -> ActivityVisualStyle(
                canonicalTypeKey = TYPE_STRENGTH,
                label = context.getString(R.string.activity_type_strength),
                color = Color(0xFF2E9E5B),
                icon = Icons.Default.FitnessCenter,
                usesSpeedInsteadOfPace = false
            )
            TYPE_RUNNING -> ActivityVisualStyle(
                canonicalTypeKey = TYPE_RUNNING,
                label = context.getString(R.string.activity_type_running),
                color = Color(0xFFE85D2A),
                icon = Icons.AutoMirrored.Filled.DirectionsRun,
                usesSpeedInsteadOfPace = false
            )
            TYPE_HIKING -> ActivityVisualStyle(
                canonicalTypeKey = TYPE_HIKING,
                label = context.getString(R.string.activity_type_hiking),
                color = Color(0xFF2A9D8F),
                icon = Icons.Default.Terrain,
                usesSpeedInsteadOfPace = false
            )
            TYPE_WALKING -> ActivityVisualStyle(
                canonicalTypeKey = TYPE_WALKING,
                label = context.getString(R.string.activity_type_walking),
                color = Color(0xFF9B72CF),
                icon = Icons.AutoMirrored.Filled.DirectionsWalk,
                usesSpeedInsteadOfPace = false
            )
            TYPE_CYCLING -> ActivityVisualStyle(
                canonicalTypeKey = TYPE_CYCLING,
                label = context.getString(R.string.activity_type_cycling),
                color = Color(0xFF3B82F6),
                icon = Icons.AutoMirrored.Filled.DirectionsBike,
                usesSpeedInsteadOfPace = true
            )
            TYPE_SWIMMING -> ActivityVisualStyle(
                canonicalTypeKey = TYPE_SWIMMING,
                label = context.getString(R.string.activity_type_swimming),
                color = Color(0xFF06B6D4),
                icon = Icons.Default.Pool,
                usesSpeedInsteadOfPace = false
            )
            TYPE_ROWING -> ActivityVisualStyle(
                canonicalTypeKey = TYPE_ROWING,
                label = context.getString(R.string.activity_type_rowing),
                color = Color(0xFF6366F1),
                icon = Icons.Default.Rowing,
                usesSpeedInsteadOfPace = false
            )
            TYPE_CLIMBING -> ActivityVisualStyle(
                canonicalTypeKey = TYPE_CLIMBING,
                label = context.getString(R.string.activity_type_climbing),
                color = Color(0xFFD97706),
                icon = Icons.Default.Landscape,
                usesSpeedInsteadOfPace = false
            )
            TYPE_YOGA -> ActivityVisualStyle(
                canonicalTypeKey = TYPE_YOGA,
                label = context.getString(R.string.activity_type_yoga),
                color = Color(0xFFEC4899),
                icon = Icons.Default.SelfImprovement,
                usesSpeedInsteadOfPace = false
            )
            TYPE_SKIING -> ActivityVisualStyle(
                canonicalTypeKey = TYPE_SKIING,
                label = context.getString(R.string.activity_type_skiing),
                color = Color(0xFF0EA5E9),
                icon = Icons.Default.DownhillSkiing,
                usesSpeedInsteadOfPace = true
            )
            TYPE_RACQUET -> ActivityVisualStyle(
                canonicalTypeKey = TYPE_RACQUET,
                label = context.getString(R.string.activity_type_racquet),
                color = Color(0xFF84CC16),
                icon = Icons.Default.SportsTennis,
                usesSpeedInsteadOfPace = false
            )
            TYPE_CARDIO -> ActivityVisualStyle(
                canonicalTypeKey = TYPE_CARDIO,
                label = context.getString(R.string.activity_type_cardio),
                color = Color(0xFFF43F5E),
                icon = Icons.Default.Favorite,
                usesSpeedInsteadOfPace = false
            )
            else -> {
                val formatted = ExerciseNameFormatter.formatDisplayName(
                    category = null,
                    name = rawTypeKey,
                    fallbackName = context.getString(R.string.activity_type_other)
                )
                val colorIndex = abs(canonicalTypeKey.hashCode()) % FALLBACK_PALETTE.size
                ActivityVisualStyle(
                    canonicalTypeKey = canonicalTypeKey,
                    label = formatted,
                    color = FALLBACK_PALETTE[colorIndex],
                    icon = Icons.Default.Bolt,
                    usesSpeedInsteadOfPace = false
                )
            }
        }
    }
}
