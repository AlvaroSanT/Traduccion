package com.translateme.alvaro.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.contains
import androidx.navigation3.runtime.get
import androidx.navigation3.runtime.metadata
import androidx.navigation3.scene.OverlayScene
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import com.translateme.alvaro.ui.components.AppLayout
import com.translateme.alvaro.ui.components.LocalAppLayout
import com.translateme.alvaro.ui.components.SCRIM_ALPHA
import com.translateme.alvaro.ui.navigation.CloseRequests
import com.translateme.alvaro.ui.navigation.LocalCloseRequests
import com.translateme.alvaro.ui.navigation.OnCloseRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.roundToInt

private val MaxWidth = 640.dp

/** En `SHORT`, para las dos columnas del formulario. */
private val ShortMaxWidth = 760.dp

/**
 * Fuera de `EXPANDED`, un sheet sobre la pantalla anterior para las entradas marcadas con [bottomSheet].
 *
 * El sheet nunca se cierra solo: lo pide con [OnCloseRequest] y se va cuando su clave sale de la pila. Si la pantalla
 * no lo gestiona, la quita él.
 */
class BottomSheetSceneStrategy<T : Any>(
    private val layout: AppLayout,
) : SceneStrategy<T> {
    override fun SceneStrategyScope<T>.calculateScene(entries: List<NavEntry<T>>): Scene<T>? {
        val entry = entries.last()
        if (layout == AppLayout.EXPANDED || SheetKey !in entry.metadata || entries.size == 1) return null
        return BottomSheetScene(entry, entries.dropLast(1), entry.metadata[SheetKey] == true, onBack)
    }

    companion object {
        /** Si se abre siempre del todo. */
        private object SheetKey : NavMetadataKey<Boolean>

        /** Con [skipPartiallyExpanded] no para a media altura: su contenido se ve entero desde el principio. */
        fun bottomSheet(skipPartiallyExpanded: Boolean = false): Map<String, Any> = metadata { put(SheetKey, skipPartiallyExpanded) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private class BottomSheetScene<T : Any>(
    private val entry: NavEntry<T>,
    override val previousEntries: List<NavEntry<T>>,
    skipPartiallyExpanded: Boolean,
    onBack: () -> Unit,
) : OverlayScene<T> {
    private val controller = SheetController(onBack)

    override val key: Any = entry.contentKey

    override val entries: List<NavEntry<T>> = listOf(entry)

    override val overlaidEntries: List<NavEntry<T>> = previousEntries

    override val content: @Composable () -> Unit = { SceneSheet(controller, skipPartiallyExpanded) { entry.Content() } }

    override suspend fun onRemove() = controller.hide()

    override fun equals(other: Any?): Boolean =
        other is BottomSheetScene<*> && entry == other.entry && previousEntries == other.previousEntries

    override fun hashCode(): Int = 31 * entry.hashCode() + previousEntries.hashCode()
}

/** Decide qué hace el sheet cuando algo intenta cerrarlo. */
@OptIn(ExperimentalMaterial3Api::class)
private class SheetController(
    private val onBack: () -> Unit,
) {
    val closeRequests = CloseRequests()
    var state: SheetState? = null
    var layout: AppLayout? = null

    private var isPressed = false
    private var pressOffset = 0

    /** Se ha soltado y vuelve a su sitio. */
    private var isSettling = false

    /** Ya se ha pedido cerrar por el gesto que lo ha movido. */
    private var isGestureHandled = false

    /** La clave ya no está en la pila: el sheet se va y no atiende a nada más. */
    var isRemoved by mutableStateOf(false)
        private set

    fun onPress(isPressed: Boolean) {
        if (this.isPressed == isPressed) return
        this.isPressed = isPressed
        val offset = state?.offset ?: return
        if (isPressed) pressOffset = offset else isSettling = offset != pressOffset
        isGestureHandled = false
    }

    fun requestClose() {
        if (!isRemoved && !closeRequests.send()) onBack()
    }

    /**
     * Material consulta aquí cada cambio, venga de deslizar, de tocar fuera o de TalkBack. Vetar `Hidden` es lo que
     * impide que el gesto cierre el sheet. También pregunta durante el arrastre y al abrirse: eso no es pedir que se cierre.
     */
    fun confirmValueChange(value: SheetValue): Boolean {
        if (isRemoved) return true
        if (value != SheetValue.Hidden) {
            isSettling = false
            isGestureHandled = false
            return true
        }
        if (!isPressed && !isGestureHandled && state?.currentValue != SheetValue.Hidden) {
            isGestureHandled = isSettling
            requestClose()
        }
        return false
    }

    suspend fun hide() {
        isRemoved = true
        // No se cierra: pasa a ser un panel.
        if (layout == AppLayout.EXPANDED) return
        try {
            state?.hide()
        } catch (_: CancellationException) {
            // Si un gesto corta la animación, el sheet se retira igual.
            currentCoroutineContext().ensureActive()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SceneSheet(
    controller: SheetController,
    skipPartiallyExpanded: Boolean,
    content: @Composable () -> Unit,
) {
    val layout = LocalAppLayout.current
    val isShort = layout == AppLayout.SHORT
    val isAlwaysExpanded = isShort || skipPartiallyExpanded
    // Con `key`, al girar el móvil no se restaura un estado a media altura que en `SHORT` no existe.
    val sheetState =
        key(isAlwaysExpanded) {
            rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues =
                    remember {
                        SheetValue.entries.toSet() -
                            setOfNotNull(SheetValue.PartiallyExpanded.takeIf { isAlwaysExpanded })
                    },
                confirmValueChange = remember(controller) { controller::confirmValueChange },
            )
        }
    SideEffect {
        controller.state = sheetState
        controller.layout = layout
    }
    // La ventana del sheet pondría el de la `Activity`.
    val lifecycleOwner = LocalLifecycleOwner.current

    ModalBottomSheet(
        // Solo llega después de ocultarse, y eso ya lo decide el controlador.
        onDismissRequest = {},
        modifier = Modifier.trackPress(controller, sheetState),
        sheetState = sheetState,
        sheetMaxWidth = if (isShort) ShortMaxWidth else MaxWidth,
        sheetGesturesEnabled = !controller.isRemoved,
        containerColor = MaterialTheme.colorScheme.surface,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA),
        dragHandle = if (isShort) null else ({ BottomSheetDefaults.DragHandle() }),
        // El de Material, con el sheet abierto del todo, solo lo baja a media altura.
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
    ) {
        BackHandler(onBack = controller::requestClose)
        // A media altura, el teclado taparía casi todo el contenido.
        val isKeyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        LaunchedEffect(sheetState, isKeyboardOpen) {
            if (isKeyboardOpen && !controller.isRemoved) sheetState.expand()
        }
        CompositionLocalProvider(
            LocalLifecycleOwner provides lifecycleOwner,
            LocalCloseRequests provides controller.closeRequests,
            content = content,
        )
    }
}

/**
 * Se entera antes que el sheet, así que al soltar ya no cuenta como pulsado. El sheet se desplaza por dentro de este
 * modificador: sin llevarlo a donde se dibuja, taparía el velo de arriba y no vería los toques en el sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
private fun Modifier.trackPress(
    controller: SheetController,
    state: SheetState,
) = offset { IntOffset(0, state.offset) }
    .pointerInput(controller) {
        awaitPointerEventScope {
            while (true) {
                controller.onPress(awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed })
            }
        }
    }.offset { IntOffset(0, -state.offset) }

/** Cero hasta que se mide el sheet. */
@OptIn(ExperimentalMaterial3Api::class)
private val SheetState.offset: Int
    get() = if (hasExpandedState) requireOffset().roundToInt() else 0
