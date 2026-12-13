package com.karrarabdali.languages

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.karrarabdali.languages.data.Platform

/// The app's only screen on Android: it shows `LanguageApp`, the same app the desktop shows.
class MainActivity : ComponentActivity() {
    private val askLocalNetwork = registerForActivityResult(ActivityResultContracts.RequestPermission()) { show() }
    /// The microphone, for the speaking lessons: asked the first time the learner records.
    private var answer: ((Boolean) -> Unit)? = null
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        answer?.invoke(granted)
        answer = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Platform.start(applicationContext)
        Platform.askPermission = { permission, done ->
            answer = done
            ask.launch(permission)
        }
        enableEdgeToEdge()
        // While we build, the course is on the Mac on the home network: Android 17 asks first.
        if (needsLocalNetwork()) askLocalNetwork.launch(LOCAL_NETWORK) else show()
    }

    private fun show() = setContent { LanguageApp() }

    /// True when this build asks for the local network (debug builds do) and it is not allowed yet.
    private fun needsLocalNetwork(): Boolean {
        if (Build.VERSION.SDK_INT < 37) return false
        val asked = packageManager.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        return LOCAL_NETWORK in asked && checkSelfPermission(LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED
    }

    private companion object {
        const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
    }
}
