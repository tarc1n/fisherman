package com.tarc1n.fisherman.chess

import com.tarc1n.fisherman.data.AnalyzedMove
import kotlin.math.abs

data class TrackedPiece(
    val id: Int,
    val piece: Piece,
    val square: Int
)

data class CapturedPieceEvent(
    val ply: Int,
    val piece: Piece,
    val square: Int,
    val capturedBy: PieceColor
)

data class PlySnapshot(
    val pieces: List<TrackedPiece>,
    val capture: CapturedPieceEvent?,
    val capturedByWhite: List<PieceType>,
    val capturedByBlack: List<PieceType>,
    val whiteMaterialAdvantage: Int
)

/**
 * Tracks stable piece identities across every ply of a game so the chessboard
 * can smoothly glide moving pieces, castling rooks, and promotions by ID.
 */
object PieceTracker {

    fun pieceValue(type: PieceType): Int = when (type) {
        PieceType.PAWN -> 1
        PieceType.KNIGHT -> 3
        PieceType.BISHOP -> 3
        PieceType.ROOK -> 5
        PieceType.QUEEN -> 9
        PieceType.KING -> 0
    }

    private fun captureSortOrder(type: PieceType): Int = when (type) {
        PieceType.QUEEN -> 0
        PieceType.ROOK -> 1
        PieceType.BISHOP -> 2
        PieceType.KNIGHT -> 3
        PieceType.PAWN -> 4
        PieceType.KING -> 5
    }

    private fun materialAdvantage(pieces: List<TrackedPiece>): Int {
        var white = 0
        var black = 0
        for (tp in pieces) {
            val v = pieceValue(tp.piece.type)
            if (tp.piece.color == PieceColor.WHITE) white += v else black += v
        }
        return white - black
    }

    private val STARTING_ARMY_COUNTS = listOf(
        PieceType.QUEEN to 1,
        PieceType.ROOK to 2,
        PieceType.BISHOP to 2,
        PieceType.KNIGHT to 2,
        PieceType.PAWN to 8
    )

    fun initialSnapshot(initialFen: String): PlySnapshot {
        val pieces = fromFen(initialFen)
        val whiteCounts = HashMap<PieceType, Int>()
        val blackCounts = HashMap<PieceType, Int>()
        for (tp in pieces) {
            val map = if (tp.piece.color == PieceColor.WHITE) whiteCounts else blackCounts
            map[tp.piece.type] = (map[tp.piece.type] ?: 0) + 1
        }
        val missingBlack = ArrayList<PieceType>()
        val missingWhite = ArrayList<PieceType>()
        for ((type, expected) in STARTING_ARMY_COUNTS) {
            val bMissing = (expected - (blackCounts[type] ?: 0)).coerceAtLeast(0)
            repeat(bMissing) { missingBlack.add(type) }
            val wMissing = (expected - (whiteCounts[type] ?: 0)).coerceAtLeast(0)
            repeat(wMissing) { missingWhite.add(type) }
        }
        return PlySnapshot(
            pieces = pieces,
            capture = null,
            capturedByWhite = missingBlack.sortedBy(::captureSortOrder),
            capturedByBlack = missingWhite.sortedBy(::captureSortOrder),
            whiteMaterialAdvantage = materialAdvantage(pieces)
        )
    }

    fun advanceSnapshot(previous: PlySnapshot, move: AnalyzedMove): PlySnapshot {
        val promoType = if (move.uci.length >= 5) PieceType.fromChar(move.uci[4]) else null
        return advanceSnapshot(
            previous = previous,
            from = move.from,
            to = move.to,
            promotion = promoType,
            ply = move.ply,
            isWhiteMove = move.isWhiteMove
        )
    }

    fun advanceSnapshot(
        previous: PlySnapshot,
        from: Int,
        to: Int,
        promotion: PieceType?,
        ply: Int,
        isWhiteMove: Boolean
    ): PlySnapshot {
        val current = previous.pieces
        val active = ArrayList<TrackedPiece>(current.size)
        val moving = current.firstOrNull { it.square == from }
            ?: return previous.copy(capture = null)

        // Determine en passant capture square if a pawn moves diagonally onto an empty square
        val destOccupied = current.any { it.id != moving.id && it.square == to }
        val enPassantSq = if (!destOccupied &&
            moving.piece.type == PieceType.PAWN &&
            Square.file(from) != Square.file(to)
        ) {
            Square.of(Square.file(to), Square.rank(from))
        } else {
            -1
        }

        // Promotion keeps the same piece ID and upgrades its PieceType
        val updatedMoving = if (promotion != null) {
            moving.copy(piece = moving.piece.copy(type = promotion), square = to)
        } else {
            moving.copy(square = to)
        }

        // Castling rook shift (if king moves 2 files horizontally)
        var rookFrom = -1
        var rookTo = -1
        if (moving.piece.type == PieceType.KING &&
            abs(Square.file(to) - Square.file(from)) == 2
        ) {
            val rank = Square.rank(from)
            val isKingside = Square.file(to) > Square.file(from)
            rookFrom = Square.of(if (isKingside) 7 else 0, rank)
            rookTo = Square.of(if (isKingside) 5 else 3, rank)
        }

        var capturedTp: TrackedPiece? = null
        for (tp in current) {
            when {
                tp.id == moving.id -> active.add(updatedMoving)
                tp.square == to || tp.square == enPassantSq -> capturedTp = tp
                tp.square == rookFrom -> active.add(tp.copy(square = rookTo))
                else -> active.add(tp)
            }
        }

        val event = capturedTp?.let {
            val capturedBy = if (isWhiteMove) PieceColor.WHITE else PieceColor.BLACK
            CapturedPieceEvent(
                ply = ply,
                piece = it.piece,
                square = it.square,
                capturedBy = capturedBy
            )
        }

        val capturedByWhite = if (event != null && event.capturedBy == PieceColor.WHITE) {
            (previous.capturedByWhite + event.piece.type).sortedBy(::captureSortOrder)
        } else {
            previous.capturedByWhite
        }
        val capturedByBlack = if (event != null && event.capturedBy == PieceColor.BLACK) {
            (previous.capturedByBlack + event.piece.type).sortedBy(::captureSortOrder)
        } else {
            previous.capturedByBlack
        }

        return PlySnapshot(
            pieces = active,
            capture = event,
            capturedByWhite = capturedByWhite,
            capturedByBlack = capturedByBlack,
            whiteMaterialAdvantage = materialAdvantage(active)
        )
    }

    /**
     * Advances a single ply snapshot in O(1) relative to the game length (max 32 pieces).
     */
    fun advance(current: List<TrackedPiece>, move: AnalyzedMove): List<TrackedPiece> {
        val active = ArrayList<TrackedPiece>(current.size)
        val moving = current.firstOrNull { it.square == move.from } ?: return current

        // Determine en passant capture square if a pawn moves diagonally onto an empty square
        val destOccupied = current.any { it.id != moving.id && it.square == move.to }
        val enPassantSq = if (!destOccupied &&
            moving.piece.type == PieceType.PAWN &&
            Square.file(move.from) != Square.file(move.to)
        ) {
            Square.of(Square.file(move.to), Square.rank(move.from))
        } else {
            -1
        }

        // Promotion keeps the same piece ID and upgrades its PieceType
        val promoType = if (move.uci.length >= 5) PieceType.fromChar(move.uci[4]) else null
        val updatedMoving = if (promoType != null) {
            moving.copy(piece = moving.piece.copy(type = promoType), square = move.to)
        } else {
            moving.copy(square = move.to)
        }

        // Castling rook shift (if king moves 2 files horizontally)
        var rookFrom = -1
        var rookTo = -1
        if (moving.piece.type == PieceType.KING &&
            abs(Square.file(move.to) - Square.file(move.from)) == 2
        ) {
            val rank = Square.rank(move.from)
            val isKingside = Square.file(move.to) > Square.file(move.from)
            rookFrom = Square.of(if (isKingside) 7 else 0, rank)
            rookTo = Square.of(if (isKingside) 5 else 3, rank)
        }

        for (tp in current) {
            when {
                tp.id == moving.id -> active.add(updatedMoving)
                tp.square == move.to || tp.square == enPassantSq -> continue
                tp.square == rookFrom -> active.add(tp.copy(square = rookTo))
                else -> active.add(tp)
            }
        }
        return active
    }

    fun buildTimeline(
        initialFen: String,
        moves: List<AnalyzedMove>
    ): List<List<TrackedPiece>> {
        var current = fromFen(initialFen)
        val timeline = ArrayList<List<TrackedPiece>>(moves.size + 1)
        timeline.add(current)

        for (move in moves) {
            current = advance(current, move)
            timeline.add(current)
        }

        return timeline
    }

    fun fromFen(fen: String): List<TrackedPiece> {
        val board = ChessBoard.fromFen(fen)
        val snapshot = board.boardSnapshot()
        var id = 0
        val out = ArrayList<TrackedPiece>(32)
        for (sq in 0..63) {
            val piece = snapshot[sq] ?: continue
            out.add(TrackedPiece(id = id++, piece = piece, square = sq))
        }
        return out
    }
}
