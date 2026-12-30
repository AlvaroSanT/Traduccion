package com.translateme.alvaro.data.account

import android.app.Activity
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

private const val TAG = "PruebaVinculacion"

/** Prueba de concepto de US-90. Solo está en debug y enseña el resultado en pantalla y en Logcat. */
class LinkProbeActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val output = TextView(this).apply { setTextIsSelectable(true) }
        val start = Button(this).apply { text = title }
        val content =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                fitsSystemWindows = true
                addView(start)
                addView(output)
            }
        setContentView(ScrollView(this).apply { addView(content) })

        start.setOnClickListener {
            start.isEnabled = false
            output.text = ""
            scope.launch {
                LinkProbe(this@LinkProbeActivity, ::requestGoogleIdToken) { line ->
                    Log.i(TAG, line)
                    output.append(line + "\n\n")
                }.run()
                start.isEnabled = true
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** El mismo flujo de botón que usa el login. */
    private suspend fun requestGoogleIdToken(): String {
        val info = packageManager.getActivityInfo(ComponentName(this, javaClass), PackageManager.GET_META_DATA)
        val webClientId = checkNotNull(info.metaData.getString("webClientId"))
        val option = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val response = CredentialManager.create(this).getCredential(this, request)
        return GoogleIdTokenCredential.createFrom(response.credential.data).idToken
    }
}
