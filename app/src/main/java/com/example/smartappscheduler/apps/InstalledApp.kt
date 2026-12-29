package com.example.smartappscheduler.apps

import android.graphics.Bitmap

data class InstalledApp(
    val label: String,
    val packageName: String,
    val icon: Bitmap? = null
)
