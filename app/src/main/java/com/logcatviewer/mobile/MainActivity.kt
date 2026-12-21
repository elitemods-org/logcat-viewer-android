package com.logcatviewer.mobile

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.logcatviewer.mobile.ui.LogCatRoot
import com.logcatviewer.mobile.ui.LogcatViewModel
import com.logcatviewer.mobile.ui.theme.LogCatTheme

class MainActivity : ComponentActivity() {
    private val viewModel: LogcatViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent {
            LogCatTheme {
                LogCatRoot(viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onScreenActive(true)
    }

    override fun onPause() {
        viewModel.onScreenActive(false)
        super.onPause()
    }
}
