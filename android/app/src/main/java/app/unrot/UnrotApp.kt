package app.unrot

import android.app.Application
import app.unrot.data.Store

class UnrotApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
    }
}
