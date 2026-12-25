package com.tarc1n.fisherman.ui.components

import androidx.annotation.DrawableRes
import com.tarc1n.fisherman.R
import com.tarc1n.fisherman.chess.Piece
import com.tarc1n.fisherman.chess.PieceColor
import com.tarc1n.fisherman.chess.PieceType

@DrawableRes
fun Piece.drawableRes(): Int = when (color) {
    PieceColor.WHITE -> when (type) {
        PieceType.PAWN -> R.drawable.ic_piece_wp
        PieceType.KNIGHT -> R.drawable.ic_piece_wn
        PieceType.BISHOP -> R.drawable.ic_piece_wb
        PieceType.ROOK -> R.drawable.ic_piece_wr
        PieceType.QUEEN -> R.drawable.ic_piece_wq
        PieceType.KING -> R.drawable.ic_piece_wk
    }
    PieceColor.BLACK -> when (type) {
        PieceType.PAWN -> R.drawable.ic_piece_bp
        PieceType.KNIGHT -> R.drawable.ic_piece_bn
        PieceType.BISHOP -> R.drawable.ic_piece_bb
        PieceType.ROOK -> R.drawable.ic_piece_br
        PieceType.QUEEN -> R.drawable.ic_piece_bq
        PieceType.KING -> R.drawable.ic_piece_bk
    }
}
