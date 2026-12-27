package app.civilight.pro.core.navigation; import app.civilight.pro.core.jvm.*

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation3.runtime.NavKey

/** 프로젝트 안 목적지(사이드 패널): 개요 · 원고 · 노드 · 위키 · 즐겨찾기. 독은 없다. */
enum class Destination(val label: String) {
    Overview("개요"),
    Manuscript("원고"),
    Nodes("노드"),
    Wiki("위키"),
    Favorites("즐겨찾기"),
}

/** 프로젝트 안 화면의 키. 앱 껍데기가 이것을 보고 사이드 패널을 두른다. */
interface ProjectKey : NavKey {
    val projectId: String
    val destination: Destination
}

/** 화면 이동. 앱 모듈이 구현하고, 기능 모듈은 이 인터페이스만 쓴다. */
interface Navigator {
    /** 새 화면을 위에 쌓는다. */
    fun go(key: NavKey)

    /** 뒤로. 맨 아래(홈)면 아무것도 안 한다. */
    fun back()

    /** 맨 위 화면을 바꾼다(쌓지 않음). */
    fun replace(key: NavKey)

    /**
     * 사이드바의 목적지로 간다. 그 프로젝트의 홈(프로젝트 밖이면 메인 홈) 위에 [key] 하나만 남긴다 —
     * 그래서 뒤로 가면 늘 홈이 나온다.
     */
    fun switchTo(key: NavKey)

    /** 서재로 간다: 홈(맨 아래) 위에 서재 하나만 남긴다. */
    fun toLibrary()

    /** 홈(앱 첫 화면, 맨 아래)으로 돌아간다. 사이드 패널의 다른 자리(즐겨찾기 · 조사 노트 · 가린 항목)는 이 위에 쌓는다. */
    fun toHome()

    /** 지금 맨 위 화면. */
    val current: NavKey
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("Navigator 없음") }
