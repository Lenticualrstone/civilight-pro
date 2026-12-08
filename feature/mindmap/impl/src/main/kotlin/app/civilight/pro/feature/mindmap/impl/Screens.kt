package app.civilight.pro.feature.mindmap.impl

import androidx.compose.runtime.Composable
import app.civilight.pro.feature.mindmap.api.NodesKey

/** 노드(관계도) 화면. 본체는 [NodesContent] (`NodesScreen.kt`). */
@Composable fun NodesScreen(key: NodesKey) { NodesContent(key) }
