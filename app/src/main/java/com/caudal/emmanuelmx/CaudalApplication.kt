package com.caudal.emmanuelmx

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Custom application entry point that initializes the Hilt dependency injection graph.
 */
@HiltAndroidApp
class CaudalApplication : Application()
