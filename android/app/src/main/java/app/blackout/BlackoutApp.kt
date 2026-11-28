package app.blackout

import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.auth.auth
import com.google.firebase.initialize

class BlackoutApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Firebase.initialize(this)
        // Debug provider (accepted by the hackathon). The token is printed to logcat on first run:
        // register it in Firebase console > App Check > Apps > Manage debug tokens. Never commit it.
        Firebase.appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
        // Anonymous: no sign-up form. Needs network once; the session then persists offline.
        if (Firebase.auth.currentUser == null) Firebase.auth.signInAnonymously()
        Config.init(this)
    }
}
