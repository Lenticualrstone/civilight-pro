package app.civilight.pro.feature.home.impl

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavKey
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.ui.KindChapter
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.PageKey

/**
 * 홈의 새 문서 시트: 공용 시트(core:ui, 시안 15 · 1부)에 「장」을 더하고, 만든 것을 화면 키로 바꿔 넘긴다.
 * - 개요에서([fixedKind] = null): 긴 캡슐로 고른다.
 * - 분류 페이지에서: 그 분류로 바로(캡슐 없음).
 */
@Composable
internal fun NewDocSheet(
    store: ProjectStore,
    fixedKind: String?,
    onDismiss: () -> Unit,
    onCreated: (NavKey) -> Unit,
    onAddCategory: (() -> Unit)? = null,
) {
    app.civilight.pro.core.ui.NewDocSheet(
        store = store,
        fixedKind = fixedKind,
        allowChapter = true,
        onDismiss = onDismiss,
        onCreated = { kind, id -> onCreated(if (kind == KindChapter) ChapterKey(store.projectId, id) else PageKey(store.projectId, id)) },
        onAddCategory = onAddCategory,
    )
}

internal fun koreanCollator(): java.text.Collator = java.text.Collator.getInstance(java.util.Locale.KOREAN)
