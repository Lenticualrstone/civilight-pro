package app.civilight.pro.core.data

import java.io.File

/** 가져오려는 파일과 같은 프로젝트가 기기에 이미 있을 때 그쪽 모습. [id]로 숨긴 프로젝트인지 화면이 거른다. */
data class ExistingProject(
    val id: String,
    val title: String,
    val chapters: Int,
    val pages: Int,
    /** 마지막 편집. */
    val updatedAt: Long,
)

/**
 * 풀어서 온전한지 확인까지 마친 가져오기. 아직 서재에 넣지 않았다 — 화면이 물은 뒤
 * [ProjectRepository.commitImport]나 [ProjectRepository.discardImport]를 한 번 부른다. 앱을 다시 켜면 버려진다.
 */
class PendingImport internal constructor(
    val title: String,
    val chapters: Int,
    val pages: Int,
    val images: Int,
    /** 마지막 편집. */
    val updatedAt: Long,
    /** 앱보다 새 형식이라 읽기 전용으로 들어온다. */
    val readOnly: Boolean,
    /** 같은 프로젝트가 기기에 있으면 그것. 있으면 사본으로만 넣는다(덮어쓰기 없음). */
    val existing: ExistingProject?,
    internal val dir: File,
    internal val formatVersion: Int,
)

/**
 * 정보 파일(`project.json`)이 깨져 열 수 없는 프로젝트. 폴더는 그대로 있다.
 * [id]는 폴더 이름. 숨긴 프로젝트일 수도 있으니 화면이 설정의 `hiddenProjects`로 거른다.
 */
data class DamagedProject(
    val id: String,
    /** 깨진 파일에서 제목이 읽히면 그것. */
    val title: String?,
    /** 파일의 마지막 시각. */
    val at: Long,
)

/** 내보낸 파일에 저장하지 못한 글이 빠졌다. 파일은 끝까지 썼다 — 이미 저장된 것은 모두 들어 있다. */
class UnsavedException : java.io.IOException("저장 안 된 글이 빠짐 · 다시 저장한 뒤 내보내기")
