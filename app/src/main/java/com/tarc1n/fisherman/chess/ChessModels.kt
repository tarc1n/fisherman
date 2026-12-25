package com.tarc1n.fisherman.chess

enum class PieceColor {
    WHITE,
    BLACK;

    fun opposite(): PieceColor = if (this == WHITE) BLACK else WHITE

    fun fenChar(): Char = if (this == WHITE) 'w' else 'b'
}

enum class PieceType(val fenLower: Char, val sanChar: Char) {
    PAWN('p', 'P'),
    KNIGHT('n', 'N'),
    BISHOP('b', 'B'),
    ROOK('r', 'R'),
    QUEEN('q', 'Q'),
    KING('k', 'K');

    companion object {
        fun fromChar(c: Char): PieceType? = when (c.lowercaseChar()) {
            'p' -> PAWN
            'n' -> KNIGHT
            'b' -> BISHOP
            'r' -> ROOK
            'q' -> QUEEN
            'k' -> KING
            else -> null
        }
    }
}

data class Piece(val color: PieceColor, val type: PieceType) {
    fun toFenChar(): Char =
        if (color == PieceColor.WHITE) type.fenLower.uppercaseChar() else type.fenLower

    companion object {
        fun fromFenChar(c: Char): Piece? {
            val type = PieceType.fromChar(c) ?: return null
            val color = if (c.isUpperCase()) PieceColor.WHITE else PieceColor.BLACK
            return Piece(color, type)
        }
    }
}

/**
 * Square index 0..63 where a1=0, b1=1, ..., h1=7, a8=56, ..., h8=63.
 */
object Square {
    fun of(file: Int, rank: Int): Int = rank * 8 + file
    fun file(sq: Int): Int = sq and 7
    fun rank(sq: Int): Int = sq ushr 3
    fun isValid(file: Int, rank: Int): Boolean = file in 0..7 && rank in 0..7

    fun toAlgebraic(sq: Int): String {
        val f = ('a' + file(sq))
        val r = ('1' + rank(sq))
        return "$f$r"
    }

    fun fromAlgebraic(str: String): Int? {
        if (str.length != 2) return null
        val f = str[0] - 'a'
        val r = str[1] - '1'
        return if (isValid(f, r)) of(f, r) else null
    }
}

data class Move(
    val from: Int,
    val to: Int,
    val promotion: PieceType? = null,
    val isCastleKingside: Boolean = false,
    val isCastleQueenside: Boolean = false,
    val isEnPassant: Boolean = false,
    val isCapture: Boolean = false
) {
    fun toUci(): String {
        val promo = promotion?.fenLower?.toString() ?: ""
        return Square.toAlgebraic(from) + Square.toAlgebraic(to) + promo
    }
}

data class PlayedPly(
    val ply: Int,
    val moveNumber: Int,
    val isWhiteMove: Boolean,
    val san: String,
    val uci: String,
    val from: Int,
    val to: Int,
    val fenBefore: String,
    val fenAfter: String,
    val isCapture: Boolean,
    val isCheck: Boolean,
    val isCheckmate: Boolean,
    val isCastle: Boolean,
    val isPromotion: Boolean
)

data class ParsedPgn(
    val headers: Map<String, String>,
    val initialFen: String,
    val result: String,
    val plies: List<PlayedPly>
)

enum class FenValidationError {
    MISSING_WHITE_KING,
    MISSING_BLACK_KING,
    MULTIPLE_WHITE_KINGS,
    MULTIPLE_BLACK_KINGS,
    PAWN_ON_BACK_RANK,
    TOO_MANY_PAWNS,
    TOO_MANY_PIECES,
    OPPONENT_IN_CHECK,
    INVALID_FORMAT
}

data class FenValidationResult(
    val isValid: Boolean,
    val error: FenValidationError? = null
)
