package app.civilight.pro.feature.wiki.impl

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey

@Composable fun WikiScreen(key: WikiKey) { Text("위키") }
@Composable fun PageScreen(key: PageKey) { Text("문서 ${key.pageId}") }
