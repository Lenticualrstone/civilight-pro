package app.civilight.pro.feature.settings.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.BackButton
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.SectionLabel
import app.civilight.pro.core.model.Terminology
import app.civilight.pro.core.model.VoiceTone
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.eulReul
import app.civilight.pro.core.ui.gwaWa
import app.civilight.pro.core.ui.iGa
import app.civilight.pro.core.ui.ro

/**
 * 설정 › 용어 · 말투(시안 18 「가」). 참고안 research/terminology-settings.md:
 * 여럿 중 하나는 하위 화면에서(Android 설정 패턴), 고르는 즉시 위 미리보기가 바뀜(Apple Books · Discord).
 * 저장 버튼 없음 — 테마 카드처럼 바로 적용. 화면 글자만 바뀌고 파일 · 저장 값은 그대로.
 */
@Composable
internal fun TermsContent() {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val settings by app.settings.settings.collectAsState()
    val copy = LocalAppCopy.current

    Scaffold(
        topBar = { CvTopBar("용어 · 말투", navigation = { BackButton { nav.back() } }) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        Column(
            Modifier
                .padding(inner)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .wrapContentWidth(Alignment.CenterHorizontally)
                    .widthIn(max = 640.dp)
                    .padding(bottom = 24.dp),
            ) {
                Preview(copy, Modifier.padding(horizontal = 16.dp).padding(top = 4.dp))

                SectionLabel("용어")
                Column(Modifier.selectableGroup().padding(horizontal = 8.dp)) {
                    Terminology.entries.forEach { t ->
                        val c = AppCopy(t, settings.voiceTone)
                        val sample = when (t) {
                            Terminology.DetectiveFull -> listOf(c.project, c.manuscript, c.wiki, c.archive)
                            else -> listOf(c.nodes, c.notes, c.hidden, c.time)
                        }.joinToString(" · ")
                        val sub = when (t) {
                            Terminology.Standard -> "누구나 아는 앱 말"
                            Terminology.Detective -> "공간 · 기록 이름만 탐정물처럼"
                            Terminology.DetectiveFull -> "프로젝트 · 원고 · 위키 이름까지"
                        }
                        Choice(c.terminologyName, sub, sample, settings.terminology == t) { app.settings.setTerminology(t) }
                    }
                }

                SectionLabel("말투")
                Column(Modifier.selectableGroup().padding(horizontal = 8.dp)) {
                    VoiceTone.entries.forEach { v ->
                        val c = AppCopy(settings.terminology, v)
                        val sub = if (v == VoiceTone.Assistant) "~해요 · 곁에서 돕는 말투" else "~할까? · ~해 보자 · 담백한 혼잣말"
                        Choice(c.toneName, sub, "「${emptyTitle(c)}」", settings.voiceTone == v) { app.settings.setVoiceTone(v) }
                    }
                }

                Text(
                    "버튼 이름(검색 · 삭제 · 편집 · 취소)은 어느 쪽이든 같아요. 바꿔도 프로젝트 파일과 저장된 이름은 그대로 — 화면 글자만 바뀌어요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                )
            }
        }
    }
}

private fun emptyTitle(c: AppCopy) = c.say("아직 모아 둔 ${c.memo.iGa()} 없어요", "${c.notes.iGa()} 아직 비어 있군.")

@Composable
private fun Choice(title: String, sub: String, sample: String, selected: Boolean, onSelect: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) Cv.colors.accentContainer else MaterialTheme.colorScheme.surface)
            .then(if (selected) Modifier.border(2.dp, Cv.colors.accent, shape) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(top = 2.dp).padding(horizontal = 4.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(sample, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** 차이가 큰 곳만: 서재 패널 이름 · 빈 화면 문장 · 삭제 확인 · 길 표시 · 알림 띠. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Preview(c: AppCopy, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    val ink2 = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = shape,
        border = BorderStroke(1.dp, Cv.colors.hairline),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column {
            // 서재 패널(반대 색 띠)
            Column(
                Modifier.fillMaxWidth().background(Cv.colors.band).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("서재 패널", style = MaterialTheme.typography.labelSmall, color = Cv.colors.markOnBand)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(c.library, c.favorites, c.notes, c.hidden).forEach {
                        Text(
                            it, style = MaterialTheme.typography.labelMedium, color = Cv.colors.onBand,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Cv.colors.bandSelection).padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            // 빈 화면
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(emptyTitle(c), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    c.say(
                        "${c.project.ro()} 넣기 전의 자료를 적어 두는 곳이에요. 아래 「${c.memo} 적기」를 누르거나 다른 앱에서 공유해 보세요.",
                        "${c.project.ro()} 넣기 전의 자료를 잠시 적어 두는 곳. 아래 「${c.memo} 적기」를 누르거나 다른 앱에서 넘겨 보자.",
                    ),
                    style = MaterialTheme.typography.bodySmall, color = ink2,
                )
            }
            Divider()
            // 삭제 확인
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(c.say("「유리등 항로」를 삭제할까요?", "「유리등 항로」를 삭제할까?"), style = MaterialTheme.typography.titleSmall)
                Text(
                    c.say(
                        "${c.project} 안의 ${c.manuscript.gwaWa()} ${c.wiki} 문서가 모두 영구 삭제돼요. 되돌릴 수 없어요.",
                        "${c.project} 안의 ${c.manuscript.gwaWa()} ${c.wiki} 문서가 모두 사라진다. 되돌릴 수 없다.",
                    ),
                    style = MaterialTheme.typography.bodySmall, color = ink2,
                )
                Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("취소", style = MaterialTheme.typography.labelLarge)
                    Text("삭제", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                }
            }
            Divider()
            // 길 표시 + 알림 띠
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${c.project} 개요 › ${c.wiki} › 사건 › ${c.timeline}", style = MaterialTheme.typography.labelSmall, color = ink2)
                Text(
                    c.say("${"「하늬」".eulReul()} ${c.archive}했어요", "${"「하늬」".eulReul()} ${c.archive}했다."),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun Divider() = androidx.compose.material3.HorizontalDivider(thickness = 1.dp, color = Cv.colors.hairline)
