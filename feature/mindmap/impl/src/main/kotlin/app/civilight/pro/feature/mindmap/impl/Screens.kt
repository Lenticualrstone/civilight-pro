package app.civilight.pro.feature.mindmap.impl

import androidx.compose.runtime.Composable
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.mindmap.api.NoteMapKey

/** 노드(관계도) 화면. 본체는 [NodesContent] (`NodesScreen.kt`). */
@Composable fun NodesScreen(key: NodesKey) { NodesContent(key) }

/** 조사 노트의 노드 노트(시안 17): 같은 캔버스, 위키 관계와 맞추지 않음 · 문서 노드 = 메모 카드. */
@Composable fun NoteMapScreen(key: NoteMapKey) { NodesContent(ProjectRepository.NOTES_ID, focusPageId = null, mapId = key.mapId) }
