package com.homeflixlab.bribebank

import android.app.Application
import com.homeflixlab.bribebank.core.data.family.FamilySync
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class BribeBankApplication : Application() {

    @Inject lateinit var familySync: FamilySync

    override fun onCreate() {
        super.onCreate()
        // Keeps family data fresh (realtime events while visible) for the app's lifetime.
        familySync.start()
    }
}
