package com.hoozhenhong.junshi.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.hoozhenhong.junshi.data.Prefs

class MainActivity : ComponentActivity() {

    companion object { const val EXTRA_ROUTE = "route" }

    private var route by mutableStateOf("home")
    private var onboarded by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onboarded = Prefs(this).onboarded
        intent?.getStringExtra(EXTRA_ROUTE)?.let { route = it }
        setContent {
            JunshiTheme {
                if (!onboarded) {
                    OnboardingScreen(onFinish = { Prefs(this).onboarded = true; onboarded = true; route = "home" })
                } else {
                    AppShell(route) { route = it }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_ROUTE)?.let { route = it }
    }
}

private val TABS = listOf(
    Triple("home", "首页", Icons.Default.Home),
    Triple("ask", "问军师", Icons.Default.Face),
    Triple("review", "回顾", Icons.Default.DateRange),
    Triple("settings", "设置", Icons.Default.Settings),
)

@Composable
private fun AppShell(route: String, go: (String) -> Unit) {
    val isTab = TABS.any { it.first == route }
    BackHandler(enabled = !isTab) { go(if (route == "styles" || route == "voice") "settings" else "home") }
    Scaffold(
        containerColor = C.Bg,
        bottomBar = {
            if (isTab) NavigationBar(containerColor = Color.White) {
                TABS.forEach { (r, label, icon) ->
                    NavigationBarItem(
                        selected = route == r, onClick = { go(r) },
                        icon = { Icon(icon, contentDescription = label) }, label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = C.Teal, selectedTextColor = C.Teal, indicatorColor = C.TealSoft),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when (route) {
                "home" -> HomeScreen(go)
                "ask" -> AskScreen()
                "review" -> ReviewScreen()
                "settings" -> SettingsScreen(go)
                "styles" -> StylesScreen(onBack = { go("settings") })
                "voice" -> VoiceScreen(onBack = { go("settings") })
                "edit" -> EditScreen(autoGenerate = false, onBack = { go("home") })
                "edit_new" -> EditScreen(autoGenerate = true, onBack = { go("home") })
                else -> HomeScreen(go)
            }
        }
    }
}
