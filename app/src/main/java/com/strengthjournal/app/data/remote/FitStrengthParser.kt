package com.strengthjournal.app.data.remote

import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

/**
 * Lightweight, zero-dependency Garmin FIT binary parser focused on strength training messages:
 * - Global message 225 (`set`): duration, repetitions, weight, set_type, category, category_subtype
 * - Global message 264 (`exercise_title`): category, exercise_name (subtype), wkt_step_name
 */
object FitStrengthParser {

    private const val MESG_SET = 225
    private const val MESG_EXERCISE_TITLE = 264

    private data class FieldDef(
        val fieldDefNum: Int,
        val size: Int,
        val baseType: Int
    )

    private data class MesgDef(
        val globalMesgNum: Int,
        val isBigEndian: Boolean,
        val fields: List<FieldDef>,
        val devFieldTotalBytes: Int
    )

    fun parseSetsFromActivityFile(rawBytes: ByteArray): List<RemoteExerciseSet> {
        val fitBytes = extractFitBytes(rawBytes) ?: return emptyList()
        if (fitBytes.size < 14) return emptyList()

        val headerSize = fitBytes[0].toInt() and 0xFF
        if (headerSize < 12 || fitBytes.size < headerSize) return emptyList()

        // Verify ".FIT" signature at bytes 8..11
        if (fitBytes[8].toInt().toChar() != '.' ||
            fitBytes[9].toInt().toChar() != 'F' ||
            fitBytes[10].toInt().toChar() != 'I' ||
            fitBytes[11].toInt().toChar() != 'T'
        ) {
            return emptyList()
        }

        val dataSize = ByteBuffer.wrap(fitBytes, 4, 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .int
            .toLong() and 0xFFFFFFFFL
        val endOffset = minOf(fitBytes.size, (headerSize + dataSize).toInt())

        val definitions = HashMap<Int, MesgDef>()
        val exerciseTitles = HashMap<Pair<Int, Int?>, String>()
        val rawSets = ArrayList<RawFitSet>()

        var pos = headerSize
        while (pos < endOffset) {
            val recordHeader = fitBytes[pos].toInt() and 0xFF
            pos++

            val isCompressedTimestamp = (recordHeader and 0x80) != 0
            if (isCompressedTimestamp) {
                val localMesgType = (recordHeader shr 5) and 0x03
                val def = definitions[localMesgType] ?: break
                pos = readDataRecord(fitBytes, pos, endOffset, def, exerciseTitles, rawSets)
                continue
            }

            val isDefinition = (recordHeader and 0x40) != 0
            val hasDevFields = (recordHeader and 0x20) != 0
            val localMesgType = recordHeader and 0x0F

            if (isDefinition) {
                if (pos + 5 > endOffset) break
                pos++ // reserved
                val arch = fitBytes[pos++].toInt() and 0xFF
                val isBigEndian = arch != 0
                val globalMesgNum = readUInt16(fitBytes, pos, isBigEndian)
                pos += 2
                val numFields = fitBytes[pos++].toInt() and 0xFF
                if (pos + numFields * 3 > endOffset) break

                val fields = ArrayList<FieldDef>(numFields)
                repeat(numFields) {
                    val fNum = fitBytes[pos++].toInt() and 0xFF
                    val fSize = fitBytes[pos++].toInt() and 0xFF
                    val fType = fitBytes[pos++].toInt() and 0xFF
                    fields.add(FieldDef(fNum, fSize, fType))
                }

                var devBytes = 0
                if (hasDevFields) {
                    if (pos >= endOffset) break
                    val numDevFields = fitBytes[pos++].toInt() and 0xFF
                    if (pos + numDevFields * 3 > endOffset) break
                    repeat(numDevFields) {
                        pos++ // field number
                        devBytes += fitBytes[pos++].toInt() and 0xFF
                        pos++ // dev data index
                    }
                }

                definitions[localMesgType] = MesgDef(globalMesgNum, isBigEndian, fields, devBytes)
            } else {
                val def = definitions[localMesgType] ?: break
                pos = readDataRecord(fitBytes, pos, endOffset, def, exerciseTitles, rawSets)
            }
        }

        return rawSets.mapNotNull { set ->
            if (set.setType == 0) return@mapNotNull null // 0 = rest
            val title = set.category?.let { cat ->
                exerciseTitles[cat to set.subtype] ?: exerciseTitles[cat to null]
            }
            val categoryStr = set.category?.let { fitCategoryName(it) }
            val nameStr = title ?: set.subtype?.let { "EXERCISE_${set.category ?: 0}_$it" }
            RemoteExerciseSet(
                isRest = false,
                category = categoryStr,
                name = nameStr,
                reps = set.reps,
                weightGrams = set.weightGrams,
                durationSeconds = set.durationSeconds
            )
        }
    }

    private data class RawFitSet(
        val setType: Int,
        val category: Int?,
        val subtype: Int?,
        val reps: Int?,
        val weightGrams: Double?,
        val durationSeconds: Double?
    )

    private fun readDataRecord(
        bytes: ByteArray,
        startPos: Int,
        endOffset: Int,
        def: MesgDef,
        exerciseTitles: MutableMap<Pair<Int, Int?>, String>,
        rawSets: MutableList<RawFitSet>
    ): Int {
        var pos = startPos
        val recordSize = def.fields.sumOf { it.size } + def.devFieldTotalBytes
        if (pos + recordSize > endOffset) return endOffset

        when (def.globalMesgNum) {
            MESG_SET -> {
                var durationSec: Double? = null
                var reps: Int? = null
                var weightGrams: Double? = null
                var setType = 1
                var category: Int? = null
                var subtype: Int? = null

                for (field in def.fields) {
                    when (field.fieldDefNum) {
                        0 -> { // duration (uint32, scale 1000)
                            if (field.size >= 4) {
                                val raw = readUInt32(bytes, pos, def.isBigEndian)
                                if (raw != 0xFFFFFFFFL && raw > 0L) {
                                    durationSec = raw / 1000.0
                                }
                            }
                        }
                        3 -> { // repetitions (uint16)
                            if (field.size >= 2) {
                                val raw = readUInt16(bytes, pos, def.isBigEndian)
                                if (raw != 0xFFFF && raw > 0) {
                                    reps = raw
                                }
                            }
                        }
                        4 -> { // weight (uint16, scale 16 -> kg)
                            if (field.size >= 2) {
                                val raw = readUInt16(bytes, pos, def.isBigEndian)
                                if (raw != 0xFFFF && raw > 0) {
                                    weightGrams = (raw / 16.0) * 1000.0
                                }
                            }
                        }
                        5 -> { // set_type (uint8: 0 = rest, 1 = active)
                            if (field.size >= 1) {
                                val raw = bytes[pos].toInt() and 0xFF
                                if (raw != 0xFF) setType = raw
                            }
                        }
                        7 -> { // category (uint16 array - take first valid)
                            if (field.size >= 2) {
                                val raw = readUInt16(bytes, pos, def.isBigEndian)
                                if (raw != 0xFFFF) category = raw
                            }
                        }
                        8 -> { // category_subtype (uint16 array - take first valid)
                            if (field.size >= 2) {
                                val raw = readUInt16(bytes, pos, def.isBigEndian)
                                if (raw != 0xFFFF) subtype = raw
                            }
                        }
                    }
                    pos += field.size
                }
                pos += def.devFieldTotalBytes
                rawSets.add(RawFitSet(setType, category, subtype, reps, weightGrams, durationSec))
            }

            MESG_EXERCISE_TITLE -> {
                var category: Int? = null
                var subtype: Int? = null
                var stepName: String? = null

                for (field in def.fields) {
                    when (field.fieldDefNum) {
                        0 -> if (field.size >= 2) {
                            val raw = readUInt16(bytes, pos, def.isBigEndian)
                            if (raw != 0xFFFF) category = raw
                        }
                        1 -> if (field.size >= 2) {
                            val raw = readUInt16(bytes, pos, def.isBigEndian)
                            if (raw != 0xFFFF) subtype = raw
                        }
                        2 -> {
                            val text = readNullTerminatedUtf8(bytes, pos, field.size)
                            if (text.isNotBlank()) stepName = text
                        }
                    }
                    pos += field.size
                }
                pos += def.devFieldTotalBytes
                if (category != null && stepName != null) {
                    exerciseTitles[category to subtype] = stepName
                }
            }

            else -> {
                pos += recordSize
            }
        }
        return pos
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

    private fun readUInt16(bytes: ByteArray, offset: Int, isBigEndian: Boolean): Int {
        val b0 = bytes[offset].toInt() and 0xFF
        val b1 = bytes[offset + 1].toInt() and 0xFF
        return if (isBigEndian) (b0 shl 8) or b1 else (b1 shl 8) or b0
    }

    private fun readUInt32(bytes: ByteArray, offset: Int, isBigEndian: Boolean): Long {
        val b0 = (bytes[offset].toLong() and 0xFF)
        val b1 = (bytes[offset + 1].toLong() and 0xFF)
        val b2 = (bytes[offset + 2].toLong() and 0xFF)
        val b3 = (bytes[offset + 3].toLong() and 0xFF)
        return if (isBigEndian) {
            (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
        } else {
            (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
        }
    }

    private fun readNullTerminatedUtf8(bytes: ByteArray, offset: Int, maxLength: Int): String {
        var len = 0
        while (len < maxLength && bytes[offset + len] != 0.toByte()) {
            len++
        }
        return String(bytes, offset, len, StandardCharsets.UTF_8).trim()
    }

    private fun fitCategoryName(categoryId: Int): String = when (categoryId) {
        0 -> "BENCH_PRESS"
        1 -> "CALF_RAISE"
        2 -> "CARDIO"
        3 -> "CARRY"
        4 -> "CHOP"
        5 -> "CORE"
        6 -> "CRUNCH"
        7 -> "CURL"
        8 -> "DEADLIFT"
        9 -> "FLYE"
        10 -> "HIP_RAISE"
        11 -> "HIP_STABILITY"
        12 -> "HIP_SWING"
        13 -> "HYPEREXTENSION"
        14 -> "LATERAL_RAISE"
        15 -> "LEG_CURL"
        16 -> "LEG_RAISE"
        17 -> "LUNGE"
        18 -> "OLYMPIC_LIFT"
        19 -> "PLANK"
        20 -> "PLYO"
        21 -> "PULL_UP"
        22 -> "PUSH_UP"
        23 -> "ROW"
        24 -> "SHOULDER_PRESS"
        25 -> "SHOULDER_STABILITY"
        26 -> "SHRUG"
        27 -> "SIT_UP"
        28 -> "SQUAT"
        29 -> "TOTAL_BODY"
        30 -> "TRICEPS_EXTENSION"
        31 -> "WARM_UP"
        32 -> "RUN"
        else -> "EXERCISE_CATEGORY_$categoryId"
    }
}
