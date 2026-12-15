package dev.voicejournal.transcription.engine

import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure Kotlin SentencePiece BPE tokenizer that parses a binary SentencePiece `ModelProto`
 * and performs greedy score-based BPE merges with `<0xXX>` UTF-8 byte fallback.
 */
class SentencePieceBpeTokenizer internal constructor(
    modelProto: ParsedModelProto
) {
    constructor(modelFile: File) : this(parseModelProtoForTest(modelFile.readBytes()))
    constructor(bytes: ByteArray) : this(parseModelProtoForTest(bytes))
    constructor(inputStream: InputStream) : this(parseModelProtoForTest(inputStream.readBytes()))

    data class TokenizationResult(
        val ids: IntArray,
        val endOffsets: IntArray
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is TokenizationResult) return false
            return ids.contentEquals(other.ids) && endOffsets.contentEquals(other.endOffsets)
        }

        override fun hashCode(): Int {
            var result = ids.contentHashCode()
            result = 31 * result + endOffsets.contentHashCode()
            return result
        }
    }

    internal data class PieceEntry(
        val id: Int,
        val piece: String,
        val score: Float,
        val type: Int
    )

    internal data class ParsedModelProto(
        val pieces: List<PieceEntry>,
        val unkId: Int,
        val bosId: Int,
        val eosId: Int
    )

    private data class BpeSymbol(
        val text: String,
        val endOffset: Int
    )

    val unkId: Int = modelProto.unkId
    val bosId: Int = modelProto.bosId
    val eosId: Int = modelProto.eosId

    private val pieceToId: Map<String, Int>
    private val mergeScores: Map<String, Float>

    init {
        val idMap = HashMap<String, Int>(modelProto.pieces.size * 2)
        val scoreMap = HashMap<String, Float>(modelProto.pieces.size * 2)
        for (entry in modelProto.pieces) {
            idMap.putIfAbsent(entry.piece, entry.id)
            // Only normal/user-defined pieces participate in BPE merges
            if (entry.type == TYPE_NORMAL || entry.type == TYPE_USER_DEFINED) {
                scoreMap.putIfAbsent(entry.piece, entry.score)
            }
        }
        pieceToId = idMap
        mergeScores = scoreMap
    }

    fun tokenize(text: String): TokenizationResult {
        if (text.isEmpty()) {
            return TokenizationResult(IntArray(0), IntArray(0))
        }

        val outIds = ArrayList<Int>(text.length)
        val outOffsets = ArrayList<Int>(text.length)

        var chunkIndex = 0
        var pos = 0
        val len = text.length

        while (pos < len) {
            while (pos < len && text[pos] == ' ') {
                pos++
            }
            if (pos >= len) break

            val chunkStart = pos
            while (pos < len && text[pos] != ' ') {
                pos++
            }
            val chunkEnd = pos

            tokenizeChunk(
                text = text,
                chunkStart = chunkStart,
                chunkEnd = chunkEnd,
                prependSpaceMarker = chunkIndex > 0,
                outIds = outIds,
                outOffsets = outOffsets
            )
            chunkIndex++
        }

        return TokenizationResult(outIds.toIntArray(), outOffsets.toIntArray())
    }

    private fun tokenizeChunk(
        text: String,
        chunkStart: Int,
        chunkEnd: Int,
        prependSpaceMarker: Boolean,
        outIds: MutableList<Int>,
        outOffsets: MutableList<Int>
    ) {
        val symbols = ArrayList<BpeSymbol>(chunkEnd - chunkStart + 1)
        if (prependSpaceMarker) {
            symbols.add(BpeSymbol(SPACE_MARKER.toString(), chunkStart))
        }

        var i = chunkStart
        while (i < chunkEnd) {
            val codePoint = text.codePointAt(i)
            val charCount = Character.charCount(codePoint)
            val nextIdx = i + charCount
            val chStr = text.substring(i, nextIdx)

            if (pieceToId.containsKey(chStr)) {
                symbols.add(BpeSymbol(chStr, nextIdx))
            } else {
                val utf8Bytes = chStr.toByteArray(Charsets.UTF_8)
                for (b in utf8Bytes) {
                    val hexPiece = byteToken(b)
                    symbols.add(BpeSymbol(hexPiece, nextIdx))
                }
            }
            i = nextIdx
        }

        while (symbols.size >= 2) {
            var bestIdx = -1
            var bestScore = Float.NEGATIVE_INFINITY

            for (idx in 0 until symbols.size - 1) {
                val candidate = symbols[idx].text + symbols[idx + 1].text
                val score = mergeScores[candidate]
                if (score != null && score > bestScore) {
                    bestScore = score
                    bestIdx = idx
                }
            }

            if (bestIdx < 0) break

            val merged = BpeSymbol(
                text = symbols[bestIdx].text + symbols[bestIdx + 1].text,
                endOffset = symbols[bestIdx + 1].endOffset
            )
            symbols[bestIdx] = merged
            symbols.removeAt(bestIdx + 1)
        }

        for (symbol in symbols) {
            val id = pieceToId[symbol.text] ?: unkId
            outIds.add(id)
            outOffsets.add(symbol.endOffset)
        }
    }

    companion object {
        private const val SPACE_MARKER = '\u2581' // '▁'

        private const val TYPE_NORMAL = 1
        private const val TYPE_USER_DEFINED = 4

        private const val DEFAULT_UNK_ID = 3
        private const val DEFAULT_BOS_ID = 2
        private const val DEFAULT_EOS_ID = 1

        private fun byteToken(b: Byte): String {
            val value = b.toInt() and 0xFF
            val hexChars = "0123456789ABCDEF"
            return "<0x${hexChars[value ushr 4]}${hexChars[value and 0x0F]}>"
        }

        internal fun parseModelProtoForTest(bytes: ByteArray): ParsedModelProto {
            val pieces = ArrayList<PieceEntry>()
            var unkId = DEFAULT_UNK_ID
            var bosId = DEFAULT_BOS_ID
            var eosId = DEFAULT_EOS_ID

            val reader = ProtoReader(bytes, 0, bytes.size)
            while (reader.hasRemaining()) {
                val tag = reader.readVarint32()
                val fieldNumber = tag ushr 3
                val wireType = tag and 0x07

                if (fieldNumber == 1 && wireType == WIRE_LENGTH_DELIMITED) {
                    val sub = reader.readLengthDelimitedSlice()
                    pieces.add(parseSentencePiece(sub, pieces.size))
                } else if (fieldNumber == 2 && wireType == WIRE_LENGTH_DELIMITED) {
                    val sub = reader.readLengthDelimitedSlice()
                    val ids = parseTrainerSpec(sub, unkId, bosId, eosId)
                    unkId = ids[0]
                    bosId = ids[1]
                    eosId = ids[2]
                } else {
                    reader.skipField(wireType)
                }
            }

            return ParsedModelProto(
                pieces = pieces,
                unkId = unkId,
                bosId = bosId,
                eosId = eosId
            )
        }

        private fun parseSentencePiece(reader: ProtoReader, id: Int): PieceEntry {
            var piece = ""
            var score = 0f
            var type = TYPE_NORMAL

            while (reader.hasRemaining()) {
                val tag = reader.readVarint32()
                val fieldNumber = tag ushr 3
                val wireType = tag and 0x07

                if (fieldNumber == 1 && wireType == WIRE_LENGTH_DELIMITED) {
                    piece = reader.readString()
                } else if (fieldNumber == 2 && wireType == WIRE_FIXED_32) {
                    score = reader.readFloat32()
                } else if (fieldNumber == 3 && wireType == WIRE_VARINT) {
                    type = reader.readVarint32()
                } else {
                    reader.skipField(wireType)
                }
            }
            return PieceEntry(id = id, piece = piece, score = score, type = type)
        }

        private fun parseTrainerSpec(
            reader: ProtoReader,
            defaultUnkId: Int,
            defaultBosId: Int,
            defaultEosId: Int
        ): IntArray {
            var unkId = defaultUnkId
            var bosId = defaultBosId
            var eosId = defaultEosId

            while (reader.hasRemaining()) {
                val tag = reader.readVarint32()
                val fieldNumber = tag ushr 3
                val wireType = tag and 0x07

                if (fieldNumber == 40 && wireType == WIRE_VARINT) {
                    unkId = reader.readVarint32()
                } else if (fieldNumber == 41 && wireType == WIRE_VARINT) {
                    bosId = reader.readVarint32()
                } else if (fieldNumber == 42 && wireType == WIRE_VARINT) {
                    eosId = reader.readVarint32()
                } else {
                    reader.skipField(wireType)
                }
            }
            return intArrayOf(unkId, bosId, eosId)
        }

        private const val WIRE_VARINT = 0
        private const val WIRE_FIXED_64 = 1
        private const val WIRE_LENGTH_DELIMITED = 2
        private const val WIRE_FIXED_32 = 5
    }

    private class ProtoReader(
        private val data: ByteArray,
        private var pos: Int,
        private val limit: Int
    ) {
        fun hasRemaining(): Boolean = pos < limit

        fun readVarint32(): Int = readVarint64().toInt()

        fun readVarint64(): Long {
            var result = 0L
            var shift = 0
            while (pos < limit) {
                val b = data[pos++].toInt() and 0xFF
                result = result or ((b.toLong() and 0x7FL) shl shift)
                if ((b and 0x80) == 0) {
                    return result
                }
                shift += 7
                if (shift >= 64) {
                    throw IllegalArgumentException("Malformed varint in SentencePiece ModelProto")
                }
            }
            throw IllegalArgumentException("Truncated varint in SentencePiece ModelProto")
        }

        fun readFloat32(): Float {
            if (pos + 4 > limit) {
                throw IllegalArgumentException("Truncated fixed32 in SentencePiece ModelProto")
            }
            val value = ByteBuffer.wrap(data, pos, 4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .float
            pos += 4
            return value
        }

        fun readLengthDelimitedSlice(): ProtoReader {
            val length = readVarint32()
            if (length < 0 || pos + length > limit) {
                throw IllegalArgumentException("Invalid length-delimited field ($length) in SentencePiece ModelProto")
            }
            val slice = ProtoReader(data, pos, pos + length)
            pos += length
            return slice
        }

        fun readString(): String {
            val length = readVarint32()
            if (length < 0 || pos + length > limit) {
                throw IllegalArgumentException("Invalid string field ($length) in SentencePiece ModelProto")
            }
            val str = String(data, pos, length, Charsets.UTF_8)
            pos += length
            return str
        }

        fun skipField(wireType: Int) {
            when (wireType) {
                WIRE_VARINT -> readVarint64()
                WIRE_FIXED_64 -> {
                    if (pos + 8 > limit) throw IllegalArgumentException("Truncated fixed64")
                    pos += 8
                }
                WIRE_LENGTH_DELIMITED -> {
                    val length = readVarint32()
                    if (length < 0 || pos + length > limit) throw IllegalArgumentException("Truncated bytes")
                    pos += length
                }
                WIRE_FIXED_32 -> {
                    if (pos + 4 > limit) throw IllegalArgumentException("Truncated fixed32")
                    pos += 4
                }
                else -> throw IllegalArgumentException("Unsupported protobuf wire type: $wireType")
            }
        }
    }
}
