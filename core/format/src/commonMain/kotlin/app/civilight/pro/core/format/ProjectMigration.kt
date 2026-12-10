package app.civilight.pro.core.format

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.ProjectMeta

/**
 * 프로젝트 메타 옮기기. 읽을 때마다 돈다(이미 옮긴 것은 그대로).
 *
 * - 기본 분류 「사건」(2026-12-09, 시안 16): 분류 목록에 없으면 기본 분류들 바로 뒤에 넣는다.
 *   사용자가 「분류 추가」로 만든 「사건」 분류는 그대로 두고, 그 문서를 옮길지는 화면이 한 번 묻는다([needsEventMerge]).
 */
object ProjectMigration {

    fun migrate(meta: ProjectMeta): ProjectMeta {
        if (meta.categories.any { it.id == Category.Event }) return meta
        val event = Category.Defaults.first { it.id == Category.Event }
        val list = meta.categories.toMutableList()
        val lastBuiltin = list.indexOfLast { it.builtin }
        list.add(if (lastBuiltin >= 0) lastBuiltin + 1 else list.size, event)
        return meta.copy(categories = list)
    }

    /** 사용자 「사건」 분류(이름이 「사건」인 기본 아닌 분류). 없으면 null. */
    fun legacyEventCategory(meta: ProjectMeta): Category? =
        meta.categories.firstOrNull { !it.builtin && it.id != Category.Event && it.name.trim() == "사건" }

    /** 옮길지 물어야 하는지: 아직 묻지 않았고, 사용자 「사건」 분류에 문서가 있다. */
    fun needsEventMerge(meta: ProjectMeta, pageKinds: Collection<String>): Boolean {
        if (meta.eventMergeAsked == true) return false
        val legacy = legacyEventCategory(meta) ?: return false
        return legacy.id in pageKinds
    }
}
