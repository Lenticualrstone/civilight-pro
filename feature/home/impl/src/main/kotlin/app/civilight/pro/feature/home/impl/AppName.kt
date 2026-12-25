package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.brand.BookMark
import app.civilight.pro.core.brand.introName
import app.civilight.pro.core.designsystem.Cv

/** 앱 이름: 표식 44와 글. 높이 104, 아래로 8 비켜 놓는다. */
@Composable
internal fun AppName(modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().heightIn(min = 104.dp).padding(bottom = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
) {
    BookMark(Modifier.size(44.dp))
    Text("Civilight", Modifier.introName().semantics { heading() }, style = Cv.type.title.copy(fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.03).em), color = Cv.colors.on, maxLines = 1)
}
