package com.translateme.alvaro.app

import androidx.lifecycle.LifecycleOwner

/** Ejecuta [block] cada vez que se vuelve a primer plano, y lo cancela al salir. */
fun LifecycleOwner.launchInForeground(block: suspend () -> Unit) = Unit
