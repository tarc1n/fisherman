package com.tarc1n.fisherman.chess

/**
 * Parses PGN text into validated per-ply game history with headers, FENs, SAN, and UCI.
 * Handles headers, {...} comments, ; line comments, nested (...) variations, NAGs, move numbers,
 * and game result tokens.
 */
object PgnParser {
    private val HEADER_REGEX = Regex("""^\s*\[(\w+)\s+"((?:\\.|[^"\\])*)"\s*]\s*$""")
    private val RESULT_TOKENS = setOf("1-0", "0-1", "1/2-1/2", "*")
    private val MOVE_NUM_REGEX = Regex("""^\d+\.+$""")
    private val MOVE_NUM_PREFIX_REGEX = Regex("""^\d+\.+""")
    private val NAG_REGEX = Regex("""^\$\d+$""")

    fun parse(rawPgn: String): ParsedPgn {
        val text = rawPgn.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (text.isEmpty()) {
            throw IllegalArgumentException("PGN is empty. Paste a game in PGN format to analyze.")
        }

        val headers = linkedMapOf<String, String>()
        val bodyBuilder = StringBuilder()

        for (line in text.lineSequence()) {
            val headerMatch = HEADER_REGEX.matchEntire(line)
            if (headerMatch != null && bodyBuilder.isBlank()) {
                val key = headerMatch.groupValues[1]
                val value = headerMatch.groupValues[2].replace("\\\"", "\"")
                headers[key] = value
            } else {
                bodyBuilder.append(line).append('\n')
            }
        }

        val initialFen = headers["FEN"]?.takeIf { it.isNotBlank() } ?: ChessBoard.STARTING_FEN
        val board = ChessBoard.fromFen(initialFen)
        val cleanedBody = stripAnnotations(bodyBuilder.toString())

        var detectedResult = headers["Result"]?.takeIf { it in RESULT_TOKENS } ?: "*"
        val tokens = cleanedBody.split(Regex("\\s+")).filter { it.isNotBlank() }
        val plies = ArrayList<PlayedPly>(tokens.size)
        var plyIndex = 1

        for (rawToken in tokens) {
            if (rawToken in RESULT_TOKENS) {
                detectedResult = rawToken
                break
            }
            if (rawToken.matches(MOVE_NUM_REGEX) || rawToken.matches(NAG_REGEX)) {
                continue
            }
            // Strip leading move number attached directly like "1.e4" or "12...Nf6"
            val token = rawToken.replaceFirst(MOVE_NUM_PREFIX_REGEX, "")
                .trimEnd('!', '?')
            if (token.isEmpty() || token in RESULT_TOKENS) {
                if (token in RESULT_TOKENS) {
                    detectedResult = token
                    break
                }
                continue
            }

            val fenBefore = board.toFen()
            val moveNumber = board.fullMoveNumber
            val isWhite = board.sideToMove == PieceColor.WHITE
            val move = try {
                board.parseSan(token)
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException(
                    "Invalid move '$token' at move $moveNumber${if (isWhite) "." else "..."}: ${e.message}"
                )
            }
            val canonicalSan = board.toSan(move)
            board.applyMoveUnchecked(move)
            val fenAfter = board.toFen()
            val isCheckmate = board.isCheckmate()
            val isCheck = isCheckmate || board.isInCheck()

            plies.add(
                PlayedPly(
                    ply = plyIndex,
                    moveNumber = moveNumber,
                    isWhiteMove = isWhite,
                    san = canonicalSan,
                    uci = move.toUci(),
                    from = move.from,
                    to = move.to,
                    fenBefore = fenBefore,
                    fenAfter = fenAfter,
                    isCapture = move.isCapture,
                    isCheck = isCheck,
                    isCheckmate = isCheckmate,
                    isCastle = move.isCastleKingside || move.isCastleQueenside,
                    isPromotion = move.promotion != null
                )
            )
            plyIndex++
        }

        if (plies.isEmpty()) {
            throw IllegalArgumentException("No valid chess moves found in PGN.")
        }

        return ParsedPgn(
            headers = headers,
            initialFen = initialFen,
            result = detectedResult,
            plies = plies
        )
    }

    private fun stripAnnotations(body: String): String {
        val out = StringBuilder(body.length)
        var i = 0
        var braceDepth = 0
        var parenDepth = 0
        var inLineComment = false

        while (i < body.length) {
            val c = body[i]
            when {
                inLineComment -> {
                    if (c == '\n') {
                        inLineComment = false
                        out.append(' ')
                    }
                }
                braceDepth > 0 -> {
                    if (c == '}') braceDepth--
                }
                parenDepth > 0 -> {
                    if (c == '(') parenDepth++
                    else if (c == ')') parenDepth--
                    else if (c == '{') braceDepth++
                }
                c == ';' -> inLineComment = true
                c == '{' -> braceDepth++
                c == '(' -> parenDepth++
                else -> out.append(c)
            }
            i++
        }
        return out.toString()
    }
}
