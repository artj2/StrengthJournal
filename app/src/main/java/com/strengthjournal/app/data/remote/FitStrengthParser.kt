package com.strengthjournal.app.data.remote

import com.garmin.fit.Decode
import com.garmin.fit.ExerciseCategory
import com.garmin.fit.ExerciseTitleMesg
import com.garmin.fit.ExerciseTitleMesgListener
import com.garmin.fit.MesgBroadcaster
import com.garmin.fit.SetMesg
import com.garmin.fit.SetMesgListener
import com.garmin.fit.SetType
import com.strengthjournal.app.util.AppLog
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.lang.reflect.Method
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

sealed interface FitParseResult {
    data class Success(val sets: List<RemoteExerciseSet>) : FitParseResult
    data class Failure(val reason: String) : FitParseResult
}

/**
 * Decodes Garmin strength training `.fit` (or zipped `.fit`) activity files using Garmin's
 * official FIT SDK (`com.garmin:fit`) to extract chronological sets, reps, weights, durations,
 * and full official Garmin exercise names (plus any custom `ExerciseTitleMesg` workout step names).
 */
object FitStrengthParser {

    private const val TAG = "FitStrengthParser"
    private const val INVALID_UINT16 = 65535
    private const val UNKNOWN_UINT16 = 65534
    private const val MAX_DECOMPRESSED_FIT_BYTES = 20 * 1024 * 1024 // 20 MB cap

    private class MethodLookup(val method: Method?)

    private val lookupMethodCache = ConcurrentHashMap<String, MethodLookup>()

    fun parseSetsFromActivityFile(rawBytes: ByteArray): FitParseResult {
        if (rawBytes.isEmpty()) {
            return FitParseResult.Failure("Empty activity file")
        }

        val fitBytes = when (val extracted = extractFitBytes(rawBytes)) {
            is ExtractResult.Success -> extracted.bytes
            is ExtractResult.Failure -> return FitParseResult.Failure(extracted.reason)
        }

        if (!hasValidFitHeader(fitBytes)) {
            return FitParseResult.Failure("Invalid FIT file header")
        }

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

        val decodeOk: Boolean
        var decodeError: String? = null
        decodeOk = try {
            ByteArrayInputStream(fitBytes).use { input ->
                decode.read(input, broadcaster, broadcaster)
            }
        } catch (e: Exception) {
            decodeError = e.message ?: e::class.java.simpleName
            AppLog.w(TAG, "FIT decode interrupted after ${rawSets.size} sets: $decodeError")
            false
        }

        if (!decodeOk && rawSets.isEmpty()) {
            return FitParseResult.Failure(decodeError ?: "FIT decode failed")
        }

        val activeSets = rawSets.mapNotNull { set ->
            val setType = set.setType
            if (setType != null && setType == SetType.REST) {
                return@mapNotNull null
            }

            val categoryId = firstValidCategory(set)
            val subtypeId = firstValidSubtype(set)

            val categoryName = categoryId?.let { id ->
                ExerciseCategory.getStringFromValue(id)
                    ?.takeIf {
                        it.isNotBlank() &&
                            !it.equals("INVALID", ignoreCase = true) &&
                            !it.equals("UNKNOWN", ignoreCase = true)
                    }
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

        return FitParseResult.Success(activeSets)
    }

    private fun hasValidFitHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 14) return false
        val headerSize = bytes[0].toInt() and 0xFF
        if (headerSize < 12 || bytes.size < headerSize) return false
        return bytes[8].toInt().toChar() == '.' &&
            bytes[9].toInt().toChar() == 'F' &&
            bytes[10].toInt().toChar() == 'I' &&
            bytes[11].toInt().toChar() == 'T'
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
        val lookup = lookupMethodCache.computeIfAbsent(categoryName) { cat ->
            val pascal = cat
                .split('_')
                .filter { it.isNotBlank() }
                .joinToString("") { token ->
                    token.lowercase(Locale.US).replaceFirstChar { ch -> ch.titlecase(Locale.US) }
                }
            val className = "com.garmin.fit.${pascal}ExerciseName"
            val resolved = try {
                Class.forName(className).getMethod("getStringFromValue", Integer::class.java)
            } catch (_: Exception) {
                null
            }
            MethodLookup(resolved)
        }
        val method = lookup.method ?: return null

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

    private sealed interface ExtractResult {
        data class Success(val bytes: ByteArray) : ExtractResult
        data class Failure(val reason: String) : ExtractResult
    }

    private fun extractFitBytes(rawBytes: ByteArray): ExtractResult {
        val isZip = rawBytes.size >= 4 && rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte()
        if (!isZip) {
            return if (rawBytes.size > MAX_DECOMPRESSED_FIT_BYTES) {
                ExtractResult.Failure("FIT file exceeds size limit")
            } else {
                ExtractResult.Success(rawBytes)
            }
        }

        return try {
            ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith(".fit", ignoreCase = true)) {
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(8 * 1024)
                        var totalRead = 0
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            totalRead += read
                            if (totalRead > MAX_DECOMPRESSED_FIT_BYTES) {
                                return ExtractResult.Failure("Decompressed FIT exceeds 20 MB limit")
                            }
                            output.write(buffer, 0, read)
                        }
                        return ExtractResult.Success(output.toByteArray())
                    }
                    entry = zis.nextEntry
                }
            }
            ExtractResult.Failure("ZIP archive did not contain a .fit file")
        } catch (e: Exception) {
            AppLog.w(TAG, "Failed to extract FIT from ZIP: ${e.message}")
            ExtractResult.Failure(e.message ?: "ZIP extraction failed")
        }
    }
}
