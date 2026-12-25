package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.feature.home.api.SearchKey

/** 검색(그루터기). */
@Composable
fun SearchScreen(key: SearchKey) { Column { PageBar("검색") } }
