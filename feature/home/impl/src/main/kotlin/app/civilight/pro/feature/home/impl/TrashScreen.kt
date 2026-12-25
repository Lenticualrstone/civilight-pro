package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.feature.home.api.TrashKey

/** 휴지통(그루터기). */
@Composable
fun TrashScreen(key: TrashKey) { Column { PageBar("휴지통") } }
