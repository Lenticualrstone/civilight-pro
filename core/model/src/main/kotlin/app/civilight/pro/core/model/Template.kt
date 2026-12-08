package app.civilight.pro.core.model

import kotlinx.serialization.Serializable

/**
 * 페이지 템플릿(데이터 파일, 코드 아님). 새 문서를 만들 때 미리 까는 인포박스 행과 섹션.
 * 앱에 들어 있는 첫 예: 사건(`templates/event.template.json`, 시안 16).
 * - [kind]: 이 템플릿을 쓰는 분류 id.
 * - [infobox]: 미리 까는 인포박스 행(값은 비어 있음).
 * - [sections]: 미리 까는 섹션 제목과, 그 아래 빈 문단에 흐리게 보일 도움말.
 */
@Serializable
data class PageTemplate(
    val id: String,
    val kind: String,
    val infobox: List<TemplateField> = emptyList(),
    val sections: List<TemplateSection> = emptyList(),
)

@Serializable
data class TemplateField(val label: String)

@Serializable
data class TemplateSection(val heading: String, val hint: String = "")
