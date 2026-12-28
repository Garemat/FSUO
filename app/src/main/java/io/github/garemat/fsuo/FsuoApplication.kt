package io.github.garemat.fsuo

import android.app.Application
import io.github.garemat.fsuo.data.GameData
import io.github.garemat.fsuo.data.SavedData

class FsuoApplication : Application() {
    val gameData: GameData by lazy {
        GameData.parse(assets.open("compendium.json").use { it.readBytes().decodeToString() })
    }
    val savedData: SavedData by lazy { SavedData(filesDir) }
}
