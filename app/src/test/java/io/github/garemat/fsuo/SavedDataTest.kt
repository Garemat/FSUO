package io.github.garemat.fsuo

import io.github.garemat.fsuo.data.SavedData
import io.github.garemat.fsuo.game.BattleRules
import io.github.garemat.fsuo.game.RosterRules
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SavedDataTest {
    @get:Rule val folder = TemporaryFolder()
    private val data = realGameData()
    private val saved by lazy { SavedData(folder.root) }

    @Test fun `rosters and battles survive a restart`() {
        val roster = RosterRules(data).newRoster("Mine", "mec")
        val battle = BattleRules(data).start(roster)
        saved.saveRosters(listOf(roster))
        saved.saveBattle(battle)
        assertEquals(listOf(roster), SavedData(folder.root).loadRosters())
        assertEquals(battle, SavedData(folder.root).loadBattle())
        saved.saveBattle(null)
        assertNull(saved.loadBattle())
    }

    @Test fun `a damaged file is kept aside and does not crash`() {
        File(folder.root, "rosters.json").writeText("not json")
        assertTrue(saved.loadRosters().isEmpty())
        assertEquals("not json", File(folder.root, "rosters.json.damaged").readText())
    }

    @Test fun `exported rosters can be imported and other text is refused`() {
        val roster = RosterRules(data).newRoster("Mine", "france")
        assertEquals(roster, saved.decodeRoster(saved.encodeRoster(roster)))
        assertNull(saved.decodeRoster("hello"))
        assertNull(saved.decodeRoster("{}"))
    }
}
