package com.translateme.alvaro.ui.components

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview

/** Para un componente compartido. Los tests hacen una captura de cada preview. */
@Preview(name = "Claro")
@Preview(name = "Oscuro", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Fuente 200", fontScale = 2f)
annotation class ComponentPreviews

/** Para una pantalla: además, un tamaño de ventana de cada `AppLayout`. La función se llama `XScreenPreview`. */
@ComponentPreviews
@Preview(name = "COMPACT", device = "spec:width=360dp,height=640dp,dpi=240")
@Preview(name = "SHORT", device = "spec:width=891dp,height=411dp,dpi=240")
@Preview(name = "MEDIUM", device = "spec:width=800dp,height=1280dp,dpi=240")
@Preview(name = "EXPANDED", device = "spec:width=1280dp,height=800dp,dpi=240")
annotation class ScreenPreviews
