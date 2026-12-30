package app.civilight.pro.core.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key

/** Ctrl(⌘) + Z. Shift가 함께면 다시 실행이라 되돌리기로 받지 않는다. */
val KeyEvent.isUndo: Boolean get() = key == Key.Z && (isCtrlPressed || isMetaPressed) && !isShiftPressed
