package com.strengthjournal.app.data.remote

import android.util.Log
import com.garmin.fit.Decode
import com.garmin.fit.ExerciseCategory
import com.garmin.fit.ExerciseTitleMesg
import com.garmin.fit.ExerciseTitleMesgListener
import com.garmin.fit.MesgBroadcaster
import com.garmin.fit.SetMesg
import com.garmin.fit.SetMesgListener
import com.garmin.fit.SetType
import java.io.ByteArrayInputStream
import java.lang.reflect.Method
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

/**
 * Decodes Garmin strength training `.fit` (or zipped `.fit`) activity files using Garmin's
 * official FIT SDK (`com.garmin:fit`) to extract chronological sets, reps, weights, durations,
 * and full official Garmin exercise names (plus any custom `ExerciseTitleMesg` workout step names).
 */
object FitStrengthParser {

    private const val TAG = "FitStrengthParser"
    private const val INVALID_UINT16 = 65535
    private const val UNKNOWN_UINT16 = 65534

    private val lookupMethodCache = ConcurrentHashMap<String, Method?>()

    fun parseSetsFromActivityFile(rawBytes: ByteArray): List<RemoteExerciseSet> {
        val fitBytes = extractFitBytes(rawBytes) ?: return emptyList()
        if (fitBytes.size < 14) return emptyList()

        val rawSets = ArrayList<SetMesg>()
        val exerciseTitles = HashMap<Pair<Int, Int?>, String>()

        val decode = Decode()
        val broadcaster = MesgBroadcaster(decode)

        broadcaster.addListener(SetMesgListener { setMesg ->
            rawSets.add(setMesg)
        })

        broadcaster.addListener(ExerciseTitleMesgListener { titleMesg ->
            extractTitle(titleMesg)?.let { (key, name) ->
                exerciseTitles[key] = name
            }
        })

        try {
            ByteArrayInputStream(fitBytes).use { input ->
                decode.read(input, broadcaster, broadcaster)
            }
        } catch (e: Exception) {
            Log.w(TAG, "FIT decode interrupted after ${rawSets.size} sets: ${e.message}")
        }

        return rawSets.mapNotNull { set ->
            val setType = set.setType
            if (setType != null && setType == SetType.REST) {
                return@mapNotNull null
            }

            val categoryId = firstValidCategory(set)
            val subtypeId = firstValidSubtype(set)

            val categoryName = categoryId?.let { id ->
                ExerciseCategory.getStringFromValue(id)
                    ?.takeIf { it.isNotBlank() && !it.equals("INVALID", ignoreCase = true) && !it.equals("UNKNOWN", ignoreCase = true) }
            }

            val customTitle = categoryId?.let { cat ->
                exerciseTitles[cat to subtypeId] ?: exerciseTitles[cat to null]
            }
            val sdkExerciseName = if (categoryName != null && subtypeId != null) {
                resolveSdkExerciseName(categoryName, subtypeId)
            } else {
                null
            }

            val resolvedName = customTitle ?: sdkExerciseName
            val reps = set.repetitions?.takeIf { it > 0 && it != INVALID_UINT16 }
            val weightKg = set.weight?.toDouble()?.takeIf { !it.isNaN() && it > 0.0 }
            val weightGrams = weightKg?.times(1000.0)
            val durationSeconds = set.duration?.toDouble()?.takeIf { !it.isNaN() && it > 0.0 }

            RemoteExerciseSet(
                isRest = false,
                category = categoryName,
                name = resolvedName,
                reps = reps,
                weightGrams = weightGrams,
                durationSeconds = durationSeconds
            )
        }
    }

    private fun firstValidCategory(set: SetMesg): Int? {
        val count = set.numCategory
        for (i in 0 until count) {
            val value = set.getCategory(i)
            if (value != null && value != ExerciseCategory.INVALID && value != ExerciseCategory.UNKNOWN) {
                return value
            }
        }
        return null
    }

    private fun firstValidSubtype(set: SetMesg): Int? {
        val count = set.numCategorySubtype
        for (i in 0 until count) {
            val value = set.getCategorySubtype(i)
            if (value != null && value != INVALID_UINT16 && value != UNKNOWN_UINT16) {
                return value
            }
        }
        return null
    }

    private fun extractTitle(mesg: ExerciseTitleMesg): Pair<Pair<Int, Int?>, String>? {
        val cat = mesg.exerciseCategory?.takeIf { it != ExerciseCategory.INVALID } ?: return null
        val sub = mesg.exerciseName?.takeIf { it != INVALID_UINT16 && it != UNKNOWN_UINT16 }
        val stepName = if (mesg.numWktStepName > 0) {
            mesg.getWktStepName(0)?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            null
        } ?: return null
        return (cat to sub) to stepName
    }

    private fun resolveSdkExerciseName(categoryName: String, subtypeId: Int): String? {
        val method = lookupMethodCache.computeIfAbsent(categoryName) { cat ->
            val pascal = cat
                .split('_')
                .filter { it.isNotBlank() }
                .joinToString("") { token ->
                    token.lowercase(Locale.US).replaceFirstChar { ch -> ch.titlecase(Locale.US) }
                }
            val className = "com.garmin.fit.${pascal}ExerciseName"
            try {
                Class.forName(className).getMethod("getStringFromValue", Integer::class.java)
            } catch (_: Exception) {
                null
            }
        } ?: return null

        return try {
            val result = method.invoke(null, Integer.valueOf(subtypeId)) as? String
            result?.takeIf {
                it.isNotBlank() &&
                    !it.equals("INVALID", ignoreCase = true) &&
                    !it.equals("UNKNOWN", ignoreCase = true)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractFitBytes(rawBytes: ByteArray): ByteArray? {
        if (rawBytes.size >= 4 && rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte()) {
            ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith(".fit", ignoreCase = true)) {
                        return zis.readBytes()
                    }
                    entry = zis.nextEntry
                }
            }
            return null
        }
        return rawBytes
    }
}
