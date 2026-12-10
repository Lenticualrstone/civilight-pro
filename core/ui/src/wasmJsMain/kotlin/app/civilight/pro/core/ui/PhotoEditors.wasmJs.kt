package app.civilight.pro.core.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.model.Portrait

// 웹 1차: 사진 자르기(안드로이드 android.graphics)가 아직 없다. 다음 단계에서 자르기를 공통 코드로 옮긴다.

@Composable
private fun NotYet(onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    title = { Text("웹에서는 아직 안 돼요") },
    text = { Text("사진 고르기 · 자르기는 다음 웹 버전에서 들어가요. 지금은 앱에서 바꿀 수 있어요.") },
)

@Composable
actual fun PortraitEditorSheet(
    current: Portrait?,
    fallbackName: String,
    store: ProjectStore,
    use: PortraitUse,
    onDismiss: () -> Unit,
    onSave: (Portrait?) -> Unit,
    defaultIcon: String,
    startWithIcon: Boolean?,
) = NotYet(onDismiss)

@Composable
actual fun ImageCropDialog(
    store: ProjectStore,
    outW: Int,
    outH: Int,
    recropPath: String?,
    maxEdge: Int,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
) = NotYet(onDismiss)
