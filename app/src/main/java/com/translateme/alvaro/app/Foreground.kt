package com.translateme.alvaro.app

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

/** Ejecuta [block] cada vez que se vuelve a primer plano, y lo cancela al salir. */
fun LifecycleOwner.launchInForeground(block: suspend () -> Unit) {
    lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { block() } }
}
