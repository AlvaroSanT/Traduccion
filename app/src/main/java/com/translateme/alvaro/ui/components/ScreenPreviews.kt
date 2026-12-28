package com.translateme.alvaro.ui.components

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview

/** Claro, oscuro, fuente al 200 % y los cuatro [AppLayout]. */
@Preview(name = "COMPACT", device = "spec:width=411dp,height=891dp")
@Preview(name = "Oscuro", device = "spec:width=411dp,height=891dp", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Fuente al 200 %", device = "spec:width=411dp,height=891dp", fontScale = 2f)
@Preview(name = "SHORT", device = "spec:width=891dp,height=411dp")
@Preview(name = "SHORT, fuente al 200 %", device = "spec:width=891dp,height=411dp", fontScale = 2f)
@Preview(name = "MEDIUM", device = "spec:width=800dp,height=1280dp")
@Preview(name = "EXPANDED", device = "spec:width=1280dp,height=800dp")
annotation class ScreenPreviews
