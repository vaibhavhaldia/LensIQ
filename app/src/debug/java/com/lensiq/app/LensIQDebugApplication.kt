package com.lensiq.app

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

class LensIQDebugApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        val firebaseApp = FirebaseApp.getInstance()

        FirebaseAppCheck.getInstance()
            .installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )

//        // Temporary diagnostic request
//        FirebaseAppCheck.getInstance()
//            .getAppCheckToken(true)
//            .addOnSuccessListener {
//                Log.i(
//                    "LensIQFirebase",
//                    "App Check token obtained successfully"
//                )
//            }
//            .addOnFailureListener { error ->
//                Log.e(
//                    "LensIQFirebase",
//                    "App Check token request failed",
//                    error
//                )
//            }


        Log.i(
            "LensIQFirebase",
            "Firebase project: ${firebaseApp.options.projectId}"
        )

        Log.i(
            "LensIQFirebase",
            "AI Logic SDK: ${GenerativeModel::class.java.simpleName}"
        )

        Log.i(
            "LensIQFirebase",
            "App Check debug provider installed"
        )
    }
}