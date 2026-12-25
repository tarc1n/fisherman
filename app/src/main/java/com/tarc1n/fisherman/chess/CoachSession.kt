package com.tarc1n.fisherman.chess

/**
 * Node in the immutable variation tree used by Manual Coach Mode.
 * Supports exploring sidelines without discarding the main line.
 */
data class CoachNode(
    val id: Int,
    val parentId: Int?,
    val moveSan: String?,
    val moveUci: String?,
    val fromSquare: Int?,
    val toSquare: Int?,
    val fen: String,
    val ply: Int,
    val isMainLine: Boolean,
    val snapshot: PlySnapshot,
    val childrenIds: List<Int> = emptyList()
)

data class CoachHistoryState(
    val rootId: Int = 0,
    val currentNodeId: Int = 0,
    val nodes: Map<Int, CoachNode>,
    val mainLineIds: List<Int>,
    val nextId: Int = 1
) {
    val currentNode: CoachNode
        get() = nodes.getValue(currentNodeId)

    val isOnSideline: Boolean
        get() = !currentNode.isMainLine

    val canUndo: Boolean
        get() = currentNode.parentId != null

    val canRedo: Boolean
        get() = currentNode.childrenIds.isNotEmpty()

    fun activeDisplayLine(): List<CoachNode> {
        // Walk back from current node to root.
        val prefix = ArrayList<CoachNode>()
        var cursor: CoachNode? = currentNode
        while (cursor != null) {
            prefix.add(cursor)
            cursor = cursor.parentId?.let { nodes[it] }
        }
        prefix.reverse()

        // Extend forward from current node preferring main-line continuation when on main line.
        val result = ArrayList<CoachNode>(prefix)
        var tail = currentNode
        while (tail.childrenIds.isNotEmpty()) {
            val nextId = if (tail.isMainLine) {
                tail.childrenIds.firstOrNull { nodes[it]?.isMainLine == true } ?: tail.childrenIds.first()
            } else {
                tail.childrenIds.first()
            }
            val next = nodes[nextId] ?: break
            result.add(next)
            tail = next
        }
        return result
    }

    fun moveHistorySanToCurrent(): List<String> {
        val moves = ArrayList<String>()
        var cursor: CoachNode? = currentNode
        while (cursor != null) {
            cursor.moveSan?.let { moves.add(it) }
            cursor = cursor.parentId?.let { nodes[it] }
        }
        moves.reverse()
        return moves
    }

    fun playMove(move: Move): CoachHistoryState {
        val curr = currentNode
        val uci = move.toUci()
        val existingChildId = curr.childrenIds.firstOrNull { nodes[it]?.moveUci == uci }
        if (existingChildId != null) {
            return copy(currentNodeId = existingChildId)
        }

        val board = ChessBoard.fromFen(curr.fen)
        val isWhiteMove = board.sideToMove == PieceColor.WHITE
        val san = board.toSan(move)
        val nextFen = board.applyMove(move).toFen()
        val nextSnapshot = PieceTracker.advanceSnapshot(
            previous = curr.snapshot,
            from = move.from,
            to = move.to,
            promotion = move.promotion,
            ply = curr.ply + 1,
            isWhiteMove = isWhiteMove
        )
        val newId = nextId
        val extendsMainLine = curr.isMainLine && curr.id == mainLineIds.last()
        val newNode = CoachNode(
            id = newId,
            parentId = curr.id,
            moveSan = san,
            moveUci = uci,
            fromSquare = move.from,
            toSquare = move.to,
            fen = nextFen,
            ply = curr.ply + 1,
            isMainLine = extendsMainLine,
            snapshot = nextSnapshot
        )
        val updatedParent = curr.copy(childrenIds = curr.childrenIds + newId)
        val updatedNodes = nodes.toMutableMap().apply {
            put(curr.id, updatedParent)
            put(newId, newNode)
        }
        val updatedMainLine = if (extendsMainLine) mainLineIds + newId else mainLineIds
        return CoachHistoryState(
            rootId = rootId,
            currentNodeId = newId,
            nodes = updatedNodes,
            mainLineIds = updatedMainLine,
            nextId = newId + 1
        )
    }

    fun stepBack(): CoachHistoryState {
        val parent = currentNode.parentId ?: return this
        return copy(currentNodeId = parent)
    }

    fun stepForward(): CoachHistoryState {
        val curr = currentNode
        if (curr.childrenIds.isEmpty()) return this
        val nextId = if (curr.isMainLine) {
            curr.childrenIds.firstOrNull { nodes[it]?.isMainLine == true } ?: curr.childrenIds.first()
        } else {
            curr.childrenIds.first()
        }
        return copy(currentNodeId = nextId)
    }

    fun jumpToNode(nodeId: Int): CoachHistoryState =
        if (nodes.containsKey(nodeId)) copy(currentNodeId = nodeId) else this

    fun returnToMainLine(): CoachHistoryState {
        var cursor: CoachNode = currentNode
        while (!cursor.isMainLine) {
            val parentId = cursor.parentId ?: break
            cursor = nodes[parentId] ?: break
        }
        return copy(currentNodeId = cursor.id)
    }

    fun resetToRoot(): CoachHistoryState = copy(currentNodeId = rootId)

    fun ancestorIds(nodeId: Int = currentNodeId): Set<Int> {
        val ancestors = HashSet<Int>()
        var cursor: CoachNode? = nodes[nodeId]
        while (cursor != null) {
            ancestors.add(cursor.id)
            cursor = cursor.parentId?.let { nodes[it] }
        }
        return ancestors
    }

    fun forwardPathBetween(
        fromNodeId: Int,
        toNodeId: Int,
        maxDepth: Int = 4
    ): List<CoachNode>? {
        if (fromNodeId == toNodeId || maxDepth <= 0) return null
        val path = ArrayList<CoachNode>(maxDepth)
        var cursor: CoachNode? = nodes[toNodeId]
        var steps = 0
        while (cursor != null && cursor.id != fromNodeId && steps < maxDepth) {
            path.add(cursor)
            cursor = cursor.parentId?.let { nodes[it] }
            steps++
        }
        if (cursor?.id != fromNodeId || path.isEmpty()) return null
        path.reverse()
        return path
    }

    companion object {
        fun create(initialFen: String): CoachHistoryState {
            val root = CoachNode(
                id = 0,
                parentId = null,
                moveSan = null,
                moveUci = null,
                fromSquare = null,
                toSquare = null,
                fen = initialFen,
                ply = 0,
                isMainLine = true,
                snapshot = PieceTracker.initialSnapshot(initialFen)
            )
            return CoachHistoryState(
                rootId = 0,
                currentNodeId = 0,
                nodes = mapOf(0 to root),
                mainLineIds = listOf(0),
                nextId = 1
            )
        }
    }
}
