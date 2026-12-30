package com.soumen.inventorypro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.preferences.AppPreferences
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.shell.InventoryAppShell

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val database = AppDatabase.getInstance(applicationContext)
        val preferences = AppPreferences(applicationContext)
        val appState = ViewModelProvider(
            this,
            AppStateViewModel.Factory(database, preferences)
        )[AppStateViewModel::class.java]

        setContent {
            InventoryAppShell(appState = appState)
        }
    }
}
