package io.github.garemat.fsuo

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.garemat.fsuo.data.GameData

/** The real game data that ships in this version of the app. */
fun realGameData(): GameData = GameData.parse(
    ApplicationProvider.getApplicationContext<Application>().assets.open("compendium.json").use { it.readBytes().decodeToString() },
)
