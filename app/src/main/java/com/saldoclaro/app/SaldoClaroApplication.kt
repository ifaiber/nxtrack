package com.saldoclaro.app

import android.app.Application

class SaldoClaroApplication : Application() {
    internal val container by lazy { AppContainer(this) }
}
