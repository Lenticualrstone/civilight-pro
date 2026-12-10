package app.civilight.pro.feature.home.impl

import app.civilight.pro.core.data.IoDispatcher
import app.civilight.pro.core.ui.CvAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.model.HourglassPresets
import app.civilight.pro.core.model.HourglassSet
import app.civilight.pro.core.model.PhotoColors
import app.civilight.pro.core.model.Portrait
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.ui.LocalAppCopy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.civilight.pro.core.effects.EffectQuality as StageQuality
import app.civilight.pro.core.effects.hourglass.HourglassColors as StageColors
import app.civilight.pro.core.model.EffectQuality as QualitySetting
import app.civilight.pro.core.model.HourglassColors as HourglassSetting

/*
 * 모래시계 색 — 저장 값(core:model)과 무대(core:effects) 사이의 변환을 한 곳에.
 * 두 모듈에 같은 이름(HourglassColors · EffectQuality)이 있어 이 파일 밖에서는 별칭으로만 쓴다.
 */

/**
 * 표지 색 키(core:model `PortraitColor`) → 모래시계 원천 색(사진이 없을 때 ① · ③ · ④가 쓰는 색).
 * 무대는 라이트 · 다크와 무관하게 늘 먹이라 테마 따라 갈리는 표지 톤(core:ui `PortraitPalette`) 대신 한 값에 맞춘다:
 * 그 톤의 「라이트 글자색」(가장 짙고 색조가 뚜렷한 값). 프리셋이 밝기를 맞춰(norm) 쓰므로 색조 · 채도만 남는다.
 * 먹(ink) · 없음 · 모르는 키 = 청백 #8FB2F2(무대 처음 값 「중립 은 바탕에 청백 빛」과 같은 빛).
 */
internal fun coverColor(key: String?): Long = when (key) {
    "violet" -> 0xFF4A4262
    "plum" -> 0xFF573B4B
    "rose" -> 0xFF64403B
    "amber" -> 0xFF5A4827
    "olive" -> 0xFF484E31
    "teal" -> 0xFF2F4E49
    "slate" -> 0xFF3C4552
    else -> 0xFF8FB2F2
}

/** 이 프로젝트의 실제 네 색(프리셋 + 직접 고른 칸). [photo]는 저장 전 화면에서만 뽑아 둔 값(있으면 그것을 씀). */
internal fun ProjectMeta.hourglassSet(photo: PhotoColors? = null): HourglassSet {
    val colors = hourglass.let { h -> if (photo != null && h?.photo == null) (h ?: HourglassSetting()).copy(photo = photo) else h }
    return HourglassPresets.resolve(colors, coverColor(cover?.color))
}

internal fun HourglassSet.toStage(): StageColors =
    StageColors(Color(metal.toInt()), Color(glass.toInt()), Color(liquid.toInt()), Color(light.toInt()))

internal fun QualitySetting.toStage(): StageQuality = when (this) {
    QualitySetting.High -> StageQuality.High
    QualitySetting.Medium -> StageQuality.Medium
    QualitySetting.Low -> StageQuality.Low
}

/** 사진 바이트 → 대표색. 안드로이드: androidx palette. 웹: 아직 없음(null — 프리셋 색을 씀). 메인 스레드에서 부르지 않는다. */
internal expect fun photoColors(bytes: ByteArray): PhotoColors?

/** 표지 사진 파일 → 모래시계 바탕 색(IO). 사진이 없거나 못 읽으면 null. */
internal suspend fun extractCoverPhoto(store: ProjectStore, cover: Portrait?): PhotoColors? {
    val path = cover?.image ?: cover?.shelf ?: return null
    return withContext(IoDispatcher) { runCatching { store.imageBytes(path)?.let(::photoColors) }.getOrNull() }
}

/**
 * 0.3 프로젝트(사진 표지는 있는데 뽑아 둔 색이 없음)를 처음 열거나 홈에 띄울 때 한 번 뽑아 채운다. 「고친 때」는 그대로.
 */
internal suspend fun ensureHourglassPhoto(app: AppContainer, meta: ProjectMeta) {
    if (meta.cover?.image == null && meta.cover?.shelf == null) return
    if (meta.hourglass?.photo != null) return
    val store = app.projects.open(meta.id)
    store.awaitLoaded()
    val m = store.meta.value ?: return
    if (m.hourglass?.photo != null) return
    val photo = extractCoverPhoto(store, m.cover) ?: return
    store.fillHourglassPhoto(photo)
}

/**
 * 표지 저장 + 모래시계 사진 색(시안 홈 「사진 바꿀 때 — 물어보기」).
 * - 사진을 처음 고르면(뽑아 둔 색이 없음) 묻지 않고 채운다.
 * - 이미 뽑아 둔 색이 있는데 다른 사진으로 바꾸면 「모래시계 색도 새 사진에 맞출까요?」 — 「그대로 두기」는 옛 색을 남기고, 「맞추기」는 새 색으로.
 *   직접 바꾼 칸이 있으면 「직접 바꾼 칸은 그대로예요.」를 덧붙인다(맞추기도 직접 칸은 건드리지 않음).
 * - 아이콘 표지로 바꾸거나 사진을 지우면 뽑아 둔 색은 그대로 둔다.
 * 돌려주는 함수를 표지 고르기의 저장에 넘긴다. 묻는 창은 이 함수를 부른 자리에 그려진다.
 */
@Composable
internal fun rememberCoverSaver(store: ProjectStore): (Portrait?) -> Unit {
    val scope = rememberCoroutineScope()
    val copy = LocalAppCopy.current
    var ask by remember { mutableStateOf<Pair<PhotoColors, Boolean>?>(null) }

    ask?.let { (photo, edited) ->
        CvAlertDialog(
            onDismissRequest = { ask = null },
            title = { Text(copy.say("모래시계 색도 새 사진에 맞출까요?", "모래시계 색도 새 사진에 맞출까?")) },
            text = {
                Text(
                    copy.say("고른 색 조합으로 새 사진의 색을 다시 칠해요.", "고른 색 조합으로 새 사진의 색을 다시 칠한다.") +
                        if (edited) " " + copy.say("직접 바꾼 칸은 그대로예요.", "직접 바꾼 칸은 그대로다.") else "",
                )
            },
            dismissButton = { TextButton(onClick = { ask = null }) { Text("그대로 두기") } },
            confirmButton = {
                Button(onClick = {
                    ask = null
                    scope.launch { store.updateMeta { m -> m.copy(hourglass = (m.hourglass ?: HourglassSetting()).copy(photo = photo)) } }
                }) { Text("맞추기") }
            },
        )
    }

    return { next ->
        scope.launch {
            val before = store.meta.value
            store.updateMeta { it.copy(cover = next) }
            val oldPath = before?.cover?.image
            val newPath = next?.image ?: return@launch
            if (newPath == oldPath && before?.hourglass?.photo != null) return@launch
            val photo = extractCoverPhoto(store, next) ?: return@launch
            val h = store.meta.value?.hourglass
            if (h?.photo == null) store.updateMeta { m -> m.copy(hourglass = (m.hourglass ?: HourglassSetting()).copy(photo = photo)) }
            else if (h.photo != photo) ask = photo to h.customized
        }
    }
}
