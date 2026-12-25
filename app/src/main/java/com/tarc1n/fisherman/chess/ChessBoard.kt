package com.tarc1n.fisherman.chess

import kotlin.math.abs

/**
 * Pure Kotlin chess board with complete legal move generation, FEN I/O,
 * SAN parsing/formatting, and UCI PV -> SAN conversion.
 */
class ChessBoard private constructor(
    private val squares: Array<Piece?>,
    var sideToMove: PieceColor,
    var castleWK: Boolean,
    var castleWQ: Boolean,
    var castleBK: Boolean,
    var castleBQ: Boolean,
    var enPassantSquare: Int,
    var halfMoveClock: Int,
    var fullMoveNumber: Int
) {
    fun pieceAt(sq: Int): Piece? = squares[sq]

    fun pieceAt(file: Int, rank: Int): Piece? =
        if (Square.isValid(file, rank)) squares[Square.of(file, rank)] else null

    fun boardSnapshot(): List<Piece?> = squares.toList()

    fun copy(): ChessBoard = ChessBoard(
        squares = squares.copyOf(),
        sideToMove = sideToMove,
        castleWK = castleWK,
        castleWQ = castleWQ,
        castleBK = castleBK,
        castleBQ = castleBQ,
        enPassantSquare = enPassantSquare,
        halfMoveClock = halfMoveClock,
        fullMoveNumber = fullMoveNumber
    )

    fun toFen(): String {
        val sb = StringBuilder(80)
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val piece = squares[Square.of(file, rank)]
                if (piece == null) {
                    empty++
                } else {
                    if (empty > 0) {
                        sb.append(empty)
                        empty = 0
                    }
                    sb.append(piece.toFenChar())
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        sb.append(' ').append(sideToMove.fenChar()).append(' ')
        val castling = buildString {
            if (castleWK) append('K')
            if (castleWQ) append('Q')
            if (castleBK) append('k')
            if (castleBQ) append('q')
        }
        sb.append(castling.ifEmpty { "-" }).append(' ')
        sb.append(if (enPassantSquare >= 0) Square.toAlgebraic(enPassantSquare) else "-")
        sb.append(' ').append(halfMoveClock)
        sb.append(' ').append(fullMoveNumber)
        return sb.toString()
    }

    fun findKing(color: PieceColor): Int {
        for (sq in 0..63) {
            val p = squares[sq]
            if (p != null && p.color == color && p.type == PieceType.KING) {
                return sq
            }
        }
        return -1
    }

    fun isSquareAttackedBy(targetSq: Int, attacker: PieceColor): Boolean {
        val tf = Square.file(targetSq)
        val tr = Square.rank(targetSq)

        // Pawn attacks
        val pawnRank = if (attacker == PieceColor.WHITE) tr - 1 else tr + 1
        if (pawnRank in 0..7) {
            if (tf - 1 >= 0) {
                val p = squares[Square.of(tf - 1, pawnRank)]
                if (p != null && p.color == attacker && p.type == PieceType.PAWN) return true
            }
            if (tf + 1 <= 7) {
                val p = squares[Square.of(tf + 1, pawnRank)]
                if (p != null && p.color == attacker && p.type == PieceType.PAWN) return true
            }
        }

        // Knight attacks
        for ((df, dr) in KNIGHT_OFFSETS) {
            val nf = tf + df
            val nr = tr + dr
            if (Square.isValid(nf, nr)) {
                val p = squares[Square.of(nf, nr)]
                if (p != null && p.color == attacker && p.type == PieceType.KNIGHT) return true
            }
        }

        // King attacks
        for ((df, dr) in KING_OFFSETS) {
            val nf = tf + df
            val nr = tr + dr
            if (Square.isValid(nf, nr)) {
                val p = squares[Square.of(nf, nr)]
                if (p != null && p.color == attacker && p.type == PieceType.KING) return true
            }
        }

        // Bishop / Queen diagonals
        for ((df, dr) in BISHOP_DIRS) {
            var nf = tf + df
            var nr = tr + dr
            while (Square.isValid(nf, nr)) {
                val p = squares[Square.of(nf, nr)]
                if (p != null) {
                    if (p.color == attacker && (p.type == PieceType.BISHOP || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                nf += df
                nr += dr
            }
        }

        // Rook / Queen orthogonals
        for ((df, dr) in ROOK_DIRS) {
            var nf = tf + df
            var nr = tr + dr
            while (Square.isValid(nf, nr)) {
                val p = squares[Square.of(nf, nr)]
                if (p != null) {
                    if (p.color == attacker && (p.type == PieceType.ROOK || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                nf += df
                nr += dr
            }
        }

        return false
    }

    fun isInCheck(color: PieceColor = sideToMove): Boolean {
        val kingSq = findKing(color)
        if (kingSq < 0) return false
        return isSquareAttackedBy(kingSq, color.opposite())
    }

    fun generateLegalMoves(): List<Move> {
        val pseudo = generatePseudoLegalMoves()
        val mover = sideToMove
        val legal = ArrayList<Move>(pseudo.size)
        for (move in pseudo) {
            val next = copy()
            next.applyMoveUnchecked(move)
            if (!next.isInCheck(mover)) {
                legal.add(move)
            }
        }
        return legal
    }

    fun isCheckmate(): Boolean = isInCheck(sideToMove) && generateLegalMoves().isEmpty()

    fun isStalemate(): Boolean = !isInCheck(sideToMove) && generateLegalMoves().isEmpty()

    private fun generatePseudoLegalMoves(): List<Move> {
        val moves = ArrayList<Move>(40)
        val color = sideToMove
        val opp = color.opposite()

        for (sq in 0..63) {
            val piece = squares[sq] ?: continue
            if (piece.color != color) continue
            val f = Square.file(sq)
            val r = Square.rank(sq)

            when (piece.type) {
                PieceType.PAWN -> generatePawnMoves(sq, f, r, color, opp, moves)
                PieceType.KNIGHT -> {
                    for ((df, dr) in KNIGHT_OFFSETS) {
                        val nf = f + df
                        val nr = r + dr
                        if (!Square.isValid(nf, nr)) continue
                        val to = Square.of(nf, nr)
                        val target = squares[to]
                        if (target == null) {
                            moves.add(Move(sq, to))
                        } else if (target.color == opp) {
                            moves.add(Move(sq, to, isCapture = true))
                        }
                    }
                }
                PieceType.BISHOP -> generateSlidingMoves(sq, f, r, opp, BISHOP_DIRS, moves)
                PieceType.ROOK -> generateSlidingMoves(sq, f, r, opp, ROOK_DIRS, moves)
                PieceType.QUEEN -> {
                    generateSlidingMoves(sq, f, r, opp, BISHOP_DIRS, moves)
                    generateSlidingMoves(sq, f, r, opp, ROOK_DIRS, moves)
                }
                PieceType.KING -> {
                    for ((df, dr) in KING_OFFSETS) {
                        val nf = f + df
                        val nr = r + dr
                        if (!Square.isValid(nf, nr)) continue
                        val to = Square.of(nf, nr)
                        val target = squares[to]
                        if (target == null) {
                            moves.add(Move(sq, to))
                        } else if (target.color == opp) {
                            moves.add(Move(sq, to, isCapture = true))
                        }
                    }
                    generateCastlingMoves(color, opp, moves)
                }
            }
        }
        return moves
    }

    private fun generatePawnMoves(
        sq: Int,
        f: Int,
        r: Int,
        color: PieceColor,
        opp: PieceColor,
        out: MutableList<Move>
    ) {
        val dir = if (color == PieceColor.WHITE) 1 else -1
        val startRank = if (color == PieceColor.WHITE) 1 else 6
        val promoRank = if (color == PieceColor.WHITE) 7 else 0
        val nextRank = r + dir
        if (nextRank !in 0..7) return

        // Single push
        val oneStep = Square.of(f, nextRank)
        if (squares[oneStep] == null) {
            if (nextRank == promoRank) {
                for (pt in PROMOTION_PIECES) {
                    out.add(Move(sq, oneStep, promotion = pt))
                }
            } else {
                out.add(Move(sq, oneStep))
                // Double push
                if (r == startRank) {
                    val twoStep = Square.of(f, r + dir * 2)
                    if (squares[twoStep] == null) {
                        out.add(Move(sq, twoStep))
                    }
                }
            }
        }

        // Captures & en passant
        for (df in intArrayOf(-1, 1)) {
            val nf = f + df
            if (nf !in 0..7) continue
            val to = Square.of(nf, nextRank)
            val target = squares[to]
            if (target != null && target.color == opp) {
                if (nextRank == promoRank) {
                    for (pt in PROMOTION_PIECES) {
                        out.add(Move(sq, to, promotion = pt, isCapture = true))
                    }
                } else {
                    out.add(Move(sq, to, isCapture = true))
                }
            } else if (to == enPassantSquare) {
                out.add(Move(sq, to, isEnPassant = true, isCapture = true))
            }
        }
    }

    private fun generateSlidingMoves(
        sq: Int,
        f: Int,
        r: Int,
        opp: PieceColor,
        dirs: Array<IntArray>,
        out: MutableList<Move>
    ) {
        for ((df, dr) in dirs) {
            var nf = f + df
            var nr = r + dr
            while (Square.isValid(nf, nr)) {
                val to = Square.of(nf, nr)
                val target = squares[to]
                if (target == null) {
                    out.add(Move(sq, to))
                } else {
                    if (target.color == opp) {
                        out.add(Move(sq, to, isCapture = true))
                    }
                    break
                }
                nf += df
                nr += dr
            }
        }
    }

    private fun generateCastlingMoves(
        color: PieceColor,
        opp: PieceColor,
        out: MutableList<Move>
    ) {
        if (color == PieceColor.WHITE) {
            val e1 = Square.of(4, 0)
            val kingOk = squares[e1] == Piece(PieceColor.WHITE, PieceType.KING)
            if (!kingOk || isSquareAttackedBy(e1, opp)) return
            if (castleWK) {
                val f1 = Square.of(5, 0)
                val g1 = Square.of(6, 0)
                val h1 = Square.of(7, 0)
                if (squares[f1] == null && squares[g1] == null &&
                    squares[h1] == Piece(PieceColor.WHITE, PieceType.ROOK) &&
                    !isSquareAttackedBy(f1, opp) && !isSquareAttackedBy(g1, opp)
                ) {
                    out.add(Move(e1, g1, isCastleKingside = true))
                }
            }
            if (castleWQ) {
                val d1 = Square.of(3, 0)
                val c1 = Square.of(2, 0)
                val b1 = Square.of(1, 0)
                val a1 = Square.of(0, 0)
                if (squares[d1] == null && squares[c1] == null && squares[b1] == null &&
                    squares[a1] == Piece(PieceColor.WHITE, PieceType.ROOK) &&
                    !isSquareAttackedBy(d1, opp) && !isSquareAttackedBy(c1, opp)
                ) {
                    out.add(Move(e1, c1, isCastleQueenside = true))
                }
            }
        } else {
            val e8 = Square.of(4, 7)
            val kingOk = squares[e8] == Piece(PieceColor.BLACK, PieceType.KING)
            if (!kingOk || isSquareAttackedBy(e8, opp)) return
            if (castleBK) {
                val f8 = Square.of(5, 7)
                val g8 = Square.of(6, 7)
                val h8 = Square.of(7, 7)
                if (squares[f8] == null && squares[g8] == null &&
                    squares[h8] == Piece(PieceColor.BLACK, PieceType.ROOK) &&
                    !isSquareAttackedBy(f8, opp) && !isSquareAttackedBy(g8, opp)
                ) {
                    out.add(Move(e8, g8, isCastleKingside = true))
                }
            }
            if (castleBQ) {
                val d8 = Square.of(3, 7)
                val c8 = Square.of(2, 7)
                val b8 = Square.of(1, 7)
                val a8 = Square.of(0, 7)
                if (squares[d8] == null && squares[c8] == null && squares[b8] == null &&
                    squares[a8] == Piece(PieceColor.BLACK, PieceType.ROOK) &&
                    !isSquareAttackedBy(d8, opp) && !isSquareAttackedBy(c8, opp)
                ) {
                    out.add(Move(e8, c8, isCastleQueenside = true))
                }
            }
        }
    }

    fun applyMove(move: Move): ChessBoard {
        val next = copy()
        next.applyMoveUnchecked(move)
        return next
    }

    fun applyMoveUnchecked(move: Move) {
        val piece = squares[move.from]
            ?: throw IllegalStateException("No piece on ${Square.toAlgebraic(move.from)}")
        val target = squares[move.to]

        // Reset en passant square
        enPassantSquare = -1

        // Halfmove clock
        if (piece.type == PieceType.PAWN || target != null || move.isEnPassant) {
            halfMoveClock = 0
        } else {
            halfMoveClock++
        }

        // Move piece
        squares[move.from] = null
        squares[move.to] = if (move.promotion != null) {
            Piece(piece.color, move.promotion)
        } else {
            piece
        }

        // En passant capture
        if (move.isEnPassant) {
            val capRank = if (piece.color == PieceColor.WHITE) {
                Square.rank(move.to) - 1
            } else {
                Square.rank(move.to) + 1
            }
            squares[Square.of(Square.file(move.to), capRank)] = null
        }

        // Double pawn push sets en passant square
        if (piece.type == PieceType.PAWN && abs(Square.rank(move.to) - Square.rank(move.from)) == 2) {
            val epRank = (Square.rank(move.from) + Square.rank(move.to)) / 2
            enPassantSquare = Square.of(Square.file(move.from), epRank)
        }

        // Castling rook move
        if (move.isCastleKingside) {
            val rank = if (piece.color == PieceColor.WHITE) 0 else 7
            val rookFrom = Square.of(7, rank)
            val rookTo = Square.of(5, rank)
            squares[rookTo] = squares[rookFrom]
            squares[rookFrom] = null
        } else if (move.isCastleQueenside) {
            val rank = if (piece.color == PieceColor.WHITE) 0 else 7
            val rookFrom = Square.of(0, rank)
            val rookTo = Square.of(3, rank)
            squares[rookTo] = squares[rookFrom]
            squares[rookFrom] = null
        }

        // Update castling rights
        if (piece.type == PieceType.KING) {
            if (piece.color == PieceColor.WHITE) {
                castleWK = false
                castleWQ = false
            } else {
                castleBK = false
                castleBQ = false
            }
        }
        when (move.from) {
            0 -> castleWQ = false
            7 -> castleWK = false
            56 -> castleBQ = false
            63 -> castleBK = false
        }
        when (move.to) {
            0 -> castleWQ = false
            7 -> castleWK = false
            56 -> castleBQ = false
            63 -> castleBK = false
        }

        if (sideToMove == PieceColor.BLACK) {
            fullMoveNumber++
        }
        sideToMove = sideToMove.opposite()
    }

    fun toSan(move: Move): String {
        if (move.isCastleKingside) {
            val next = applyMove(move)
            return "O-O" + checkSuffix(next)
        }
        if (move.isCastleQueenside) {
            val next = applyMove(move)
            return "O-O-O" + checkSuffix(next)
        }
        val piece = squares[move.from]
            ?: throw IllegalStateException("No piece on ${Square.toAlgebraic(move.from)}")
        val sb = StringBuilder()
        if (piece.type == PieceType.PAWN) {
            if (move.isCapture) {
                sb.append('a' + Square.file(move.from)).append('x')
            }
        } else {
            sb.append(piece.type.sanChar)
            val others = generateLegalMoves().filter {
                it.to == move.to && it.from != move.from && squares[it.from]?.type == piece.type
            }
            if (others.isNotEmpty()) {
                val sameFile = others.any { Square.file(it.from) == Square.file(move.from) }
                val sameRank = others.any { Square.rank(it.from) == Square.rank(move.from) }
                if (!sameFile) {
                    sb.append('a' + Square.file(move.from))
                } else if (!sameRank) {
                    sb.append('1' + Square.rank(move.from))
                } else {
                    sb.append(Square.toAlgebraic(move.from))
                }
            }
            if (move.isCapture) sb.append('x')
        }
        sb.append(Square.toAlgebraic(move.to))
        if (move.promotion != null) {
            sb.append('=').append(move.promotion.sanChar)
        }
        val next = applyMove(move)
        sb.append(checkSuffix(next))
        return sb.toString()
    }

    private fun checkSuffix(afterMove: ChessBoard): String = when {
        afterMove.isCheckmate() -> "#"
        afterMove.isInCheck() -> "+"
        else -> ""
    }

    fun parseSan(rawSan: String): Move {
        var san = rawSan.trim()
            .replace("0-0-0", "O-O-O")
            .replace("0-0", "O-O")
            .trimEnd('!', '?', '+', '#')
        if (san.isEmpty()) throw IllegalArgumentException("Empty SAN move")

        val legalMoves = generateLegalMoves()

        if (san == "O-O" || san == "o-o") {
            return legalMoves.firstOrNull { it.isCastleKingside }
                ?: throw IllegalArgumentException("Illegal castling move: $rawSan")
        }
        if (san == "O-O-O" || san == "o-o-o") {
            return legalMoves.firstOrNull { it.isCastleQueenside }
                ?: throw IllegalArgumentException("Illegal queenside castling move: $rawSan")
        }

        // Promotion
        var promotion: PieceType? = null
        val eqIdx = san.indexOf('=')
        if (eqIdx >= 0) {
            if (eqIdx + 1 >= san.length) throw IllegalArgumentException("Invalid promotion in $rawSan")
            promotion = PieceType.fromChar(san[eqIdx + 1])
                ?: throw IllegalArgumentException("Invalid promotion piece in $rawSan")
            san = san.substring(0, eqIdx)
        } else if (san.length >= 3 && san.last().uppercaseChar() in charArrayOf('Q', 'R', 'B', 'N') &&
            san[san.length - 2].isDigit()
        ) {
            // Handle e8Q style without '='
            promotion = PieceType.fromChar(san.last())
            san = san.dropLast(1)
        }

        // Strip capture markers
        san = san.replace("x", "").replace(":", "")

        // Determine piece type
        val pieceType: PieceType
        val rest: String
        if (san[0].isUpperCase() && san[0] in charArrayOf('K', 'Q', 'R', 'B', 'N')) {
            pieceType = PieceType.fromChar(san[0])!!
            rest = san.substring(1)
        } else {
            pieceType = PieceType.PAWN
            rest = san
        }

        if (rest.length < 2) throw IllegalArgumentException("Cannot parse destination in $rawSan")
        val destStr = rest.takeLast(2)
        val destSq = Square.fromAlgebraic(destStr)
            ?: throw IllegalArgumentException("Invalid destination square '$destStr' in $rawSan")
        val disambig = rest.dropLast(2)

        var fromFile: Int? = null
        var fromRank: Int? = null
        for (c in disambig) {
            when (c) {
                in 'a'..'h' -> fromFile = c - 'a'
                in '1'..'8' -> fromRank = c - '1'
            }
        }

        val candidates = legalMoves.filter { move ->
            val p = squares[move.from] ?: return@filter false
            p.type == pieceType &&
                move.to == destSq &&
                move.promotion == promotion &&
                (fromFile == null || Square.file(move.from) == fromFile) &&
                (fromRank == null || Square.rank(move.from) == fromRank)
        }

        return when (candidates.size) {
            1 -> candidates[0]
            0 -> throw IllegalArgumentException("No legal move matches SAN '$rawSan'")
            else -> throw IllegalArgumentException("Ambiguous SAN move '$rawSan'")
        }
    }

    fun parseUci(uci: String): Move? {
        val clean = uci.trim().lowercase()
        if (clean.length < 4) return null
        val from = Square.fromAlgebraic(clean.substring(0, 2)) ?: return null
        val to = Square.fromAlgebraic(clean.substring(2, 4)) ?: return null
        val promo = if (clean.length >= 5) PieceType.fromChar(clean[4]) else null
        return generateLegalMoves().firstOrNull {
            it.from == from && it.to == to && it.promotion == promo
        }
    }

    fun uciLineToSan(uciMoves: List<String>, maxPlies: Int = 5): List<String> {
        val board = copy()
        val result = ArrayList<String>(minOf(uciMoves.size, maxPlies))
        for (uci in uciMoves.take(maxPlies)) {
            val move = board.parseUci(uci) ?: break
            result.add(board.toSan(move))
            board.applyMoveUnchecked(move)
        }
        return result
    }

    companion object {
        const val STARTING_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        const val EMPTY_FEN = "8/8/8/8/8/8/8/8 w - - 0 1"

        private val KNIGHT_OFFSETS = arrayOf(
            intArrayOf(-2, -1), intArrayOf(-2, 1),
            intArrayOf(-1, -2), intArrayOf(-1, 2),
            intArrayOf(1, -2), intArrayOf(1, 2),
            intArrayOf(2, -1), intArrayOf(2, 1)
        )
        private val KING_OFFSETS = arrayOf(
            intArrayOf(-1, -1), intArrayOf(-1, 0), intArrayOf(-1, 1),
            intArrayOf(0, -1), intArrayOf(0, 1),
            intArrayOf(1, -1), intArrayOf(1, 0), intArrayOf(1, 1)
        )
        private val BISHOP_DIRS = arrayOf(
            intArrayOf(-1, -1), intArrayOf(-1, 1),
            intArrayOf(1, -1), intArrayOf(1, 1)
        )
        private val ROOK_DIRS = arrayOf(
            intArrayOf(-1, 0), intArrayOf(1, 0),
            intArrayOf(0, -1), intArrayOf(0, 1)
        )
        private val PROMOTION_PIECES = arrayOf(
            PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT
        )

        fun validatePosition(
            squares: List<Piece?>,
            sideToMove: PieceColor
        ): FenValidationResult {
            if (squares.size != 64) {
                return FenValidationResult(false, FenValidationError.INVALID_FORMAT)
            }
            var whiteKings = 0
            var blackKings = 0
            var whitePawns = 0
            var blackPawns = 0
            var whitePieces = 0
            var blackPieces = 0
            for (sq in 0..63) {
                val p = squares[sq] ?: continue
                val rank = Square.rank(sq)
                if (p.color == PieceColor.WHITE) whitePieces++ else blackPieces++
                if (p.type == PieceType.PAWN) {
                    if (rank == 0 || rank == 7) {
                        return FenValidationResult(false, FenValidationError.PAWN_ON_BACK_RANK)
                    }
                    if (p.color == PieceColor.WHITE) whitePawns++ else blackPawns++
                }
                if (p.type == PieceType.KING) {
                    if (p.color == PieceColor.WHITE) whiteKings++ else blackKings++
                }
            }
            when {
                whiteKings == 0 -> return FenValidationResult(false, FenValidationError.MISSING_WHITE_KING)
                whiteKings > 1 -> return FenValidationResult(false, FenValidationError.MULTIPLE_WHITE_KINGS)
                blackKings == 0 -> return FenValidationResult(false, FenValidationError.MISSING_BLACK_KING)
                blackKings > 1 -> return FenValidationResult(false, FenValidationError.MULTIPLE_BLACK_KINGS)
                whitePawns > 8 || blackPawns > 8 -> return FenValidationResult(false, FenValidationError.TOO_MANY_PAWNS)
                whitePieces > 16 || blackPieces > 16 -> return FenValidationResult(false, FenValidationError.TOO_MANY_PIECES)
            }
            val board = ChessBoard(
                squares = squares.toTypedArray(),
                sideToMove = sideToMove,
                castleWK = false,
                castleWQ = false,
                castleBK = false,
                castleBQ = false,
                enPassantSquare = -1,
                halfMoveClock = 0,
                fullMoveNumber = 1
            )
            if (board.isInCheck(sideToMove.opposite())) {
                return FenValidationResult(false, FenValidationError.OPPONENT_IN_CHECK)
            }
            return FenValidationResult(true, null)
        }

        fun buildFen(
            squares: List<Piece?>,
            sideToMove: PieceColor,
            castleWK: Boolean,
            castleWQ: Boolean,
            castleBK: Boolean,
            castleBQ: Boolean
        ): String {
            require(squares.size == 64) { "Board must have 64 squares" }
            val wkHome = squares[Square.of(4, 0)] == Piece(PieceColor.WHITE, PieceType.KING)
            val wrKingHome = squares[Square.of(7, 0)] == Piece(PieceColor.WHITE, PieceType.ROOK)
            val wrQueenHome = squares[Square.of(0, 0)] == Piece(PieceColor.WHITE, PieceType.ROOK)
            val bkHome = squares[Square.of(4, 7)] == Piece(PieceColor.BLACK, PieceType.KING)
            val brKingHome = squares[Square.of(7, 7)] == Piece(PieceColor.BLACK, PieceType.ROOK)
            val brQueenHome = squares[Square.of(0, 7)] == Piece(PieceColor.BLACK, PieceType.ROOK)

            val board = ChessBoard(
                squares = squares.toTypedArray(),
                sideToMove = sideToMove,
                castleWK = castleWK && wkHome && wrKingHome,
                castleWQ = castleWQ && wkHome && wrQueenHome,
                castleBK = castleBK && bkHome && brKingHome,
                castleBQ = castleBQ && bkHome && brQueenHome,
                enPassantSquare = -1,
                halfMoveClock = 0,
                fullMoveNumber = 1
            )
            return board.toFen()
        }

        fun parseFlexibleFen(raw: String): ChessBoard? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val normalized = if (trimmed.contains(' ')) trimmed else "$trimmed w - - 0 1"
            return runCatching { fromFen(normalized) }.getOrNull()
        }

        fun fromFen(fen: String): ChessBoard {
            val parts = fen.trim().split(Regex("\\s+"))
            require(parts.size >= 2) { "Invalid FEN: $fen" }

            val squares = arrayOfNulls<Piece>(64)
            val ranks = parts[0].split('/')
            require(ranks.size == 8) { "Invalid FEN board layout: $fen" }

            for (i in 0..7) {
                val rank = 7 - i
                var file = 0
                for (c in ranks[i]) {
                    if (c.isDigit()) {
                        file += c - '0'
                    } else {
                        require(file in 0..7) { "Invalid file overflow in FEN: $fen" }
                        squares[Square.of(file, rank)] = Piece.fromFenChar(c)
                            ?: throw IllegalArgumentException("Invalid piece char '$c' in FEN: $fen")
                        file++
                    }
                }
                require(file == 8) { "Rank $rank does not have 8 squares in FEN: $fen" }
            }

            val side = when (parts[1]) {
                "w" -> PieceColor.WHITE
                "b" -> PieceColor.BLACK
                else -> throw IllegalArgumentException("Invalid active color in FEN: $fen")
            }

            val castling = parts.getOrNull(2) ?: "-"
            val epStr = parts.getOrNull(3) ?: "-"
            val epSq = if (epStr == "-") -1 else (Square.fromAlgebraic(epStr) ?: -1)
            val halfMove = parts.getOrNull(4)?.toIntOrNull() ?: 0
            val fullMove = parts.getOrNull(5)?.toIntOrNull() ?: 1

            return ChessBoard(
                squares = squares,
                sideToMove = side,
                castleWK = 'K' in castling,
                castleWQ = 'Q' in castling,
                castleBK = 'k' in castling,
                castleBQ = 'q' in castling,
                enPassantSquare = epSq,
                halfMoveClock = halfMove,
                fullMoveNumber = fullMove
            )
        }
    }
}
