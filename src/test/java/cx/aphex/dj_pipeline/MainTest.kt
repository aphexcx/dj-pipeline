package cx.aphex.dj_pipeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NormaliseKeyTest {
    @Test fun `min suffix becomes m`() = assertEquals("Gm", normaliseKey("Gmin"))
    @Test fun `min suffix on flat key becomes m`() = assertEquals("Ebm", normaliseKey("Ebmin"))
    @Test fun `minor word becomes m`() = assertEquals("Am", normaliseKey("A minor"))
    @Test fun `m suffix is kept`() = assertEquals("F#m", normaliseKey("F#m"))
    @Test fun `flat minor is kept`() = assertEquals("Abm", normaliseKey("Abm"))
    @Test fun `major has no suffix`() = assertEquals("Db", normaliseKey("Db"))
    @Test fun `maj suffix is dropped`() = assertEquals("Db", normaliseKey("Dbmaj"))
    @Test fun `major word is dropped`() = assertEquals("C", normaliseKey("C major"))
    @Test fun `natural major is kept`() = assertEquals("G", normaliseKey("G"))
    @Test fun `surrounding whitespace is trimmed`() = assertEquals("Bm", normaliseKey(" Bm "))
    @Test fun `unrecognised key is left alone`() = assertEquals("weird", normaliseKey("weird"))
}

class CamelotTest {
    @Test fun `single digit gets zero padded`() = assertEquals("01A", makeCamelotKeyDoubleDigit("1A"))
    @Test fun `double digit is unchanged`() = assertEquals("11A", makeCamelotKeyDoubleDigit("11A"))
    @Test fun `both halves of a dual key are padded`() = assertEquals("04B/02A", makeCamelotKeyDoubleDigit("4B/2A"))
}

class PlanCommentTest {
    private fun mik(comment: String, key: String? = "A#m", grouping: String? = "Energy 7") =
        TrackTags(comments = listOf(comment), key = key, grouping = grouping)

    @Test fun `mixed in key comment is rewritten to the processed format`() =
        assertEquals(Plan.Rewrite("3A - 128", "03A 128 E7 A#m"), planComment(mik("3A - 128")))

    @Test fun `key spelling is normalised in the new comment`() =
        assertEquals(Plan.Rewrite("7A - 138", "07A 138 E6 Gm"), planComment(mik("7A - 138", key = "Gmin", grouping = "Energy 6")))

    @Test fun `bpm is rounded to a whole number`() =
        assertEquals(Plan.Rewrite("7A - 127.6", "07A 128 E7 A#m"), planComment(mik("7A - 127.6")))

    @Test fun `energy is read from grouping with a trailing label`() =
        assertEquals(Plan.Rewrite("7A - 138", "07A 138 E6 A#m"), planComment(mik("7A - 138", grouping = "Energy 6 - Armada Music Albums")))

    @Test fun `dual camelot keys are padded`() =
        assertEquals(Plan.Rewrite("4B/2A - 128", "04B/02A 128 E7 A#m"), planComment(mik("4B/2A - 128")))

    @Test fun `processed comment needs no key or grouping tag`() =
        assertEquals(Plan.AlreadyProcessed, planComment(TrackTags(listOf("01A 145 E8 Abm"), key = null, grouping = null)))

    @Test fun `processed comment with old key spelling is renormalised`() =
        assertEquals(Plan.Rewrite("07A 138 E6 Gmin", "07A 138 E6 Gm"), planComment(TrackTags(listOf("07A 138 E6 Gmin"), null, null)))

    @Test fun `processed comment is found behind a beatport note`() =
        assertEquals(Plan.AlreadyProcessed, planComment(TrackTags(listOf("Purchased at Beatport", "09A 134 E7 Em"), null, null)))

    @Test fun `mixed in key comment is found behind a beatport note`() =
        assertEquals(Plan.Rewrite("9A - 134", "09A 134 E7 A#m"), planComment(mik("9A - 134").copy(comments = listOf("Purchased at Beatport", "9A - 134"))))

    @Test fun `no comment at all needs attention`() {
        val plan = planComment(TrackTags(comments = emptyList(), key = "Am", grouping = "Energy 5"))
        assertTrue(plan is Plan.NeedsAttention && "comment" in plan.reason.lowercase())
    }

    @Test fun `unrecognised comment needs attention and quotes it`() {
        val plan = planComment(mik("Purchased at Beatport"))
        assertTrue(plan is Plan.NeedsAttention && "Purchased at Beatport" in plan.reason)
    }

    @Test fun `missing key tag needs attention`() {
        val plan = planComment(mik("3A - 128", key = null))
        assertTrue(plan is Plan.NeedsAttention && "key" in plan.reason.lowercase())
    }

    @Test fun `missing grouping tag needs attention`() {
        val plan = planComment(mik("3A - 128", grouping = null))
        assertTrue(plan is Plan.NeedsAttention && "grouping" in plan.reason.lowercase())
    }

    @Test fun `grouping without an energy number needs attention`() {
        val plan = planComment(mik("3A - 128", grouping = "Armada Music Albums"))
        assertTrue(plan is Plan.NeedsAttention && "grouping" in plan.reason.lowercase())
    }
}

class ShouldProcessTest {
    @Test fun `lowercase mp3 is processed`() = assertTrue(shouldProcess(File("track.mp3")))
    @Test fun `uppercase extension is processed`() = assertTrue(shouldProcess(File("track.AIF")))
    @Test fun `aiff is processed`() = assertTrue(shouldProcess(File("track.aiff")))
    @Test fun `wav is not processed`() = assertFalse(shouldProcess(File("track.wav")))
    @Test fun `ableton analysis file is not processed`() = assertFalse(shouldProcess(File("track.aif.asd")))
    @Test fun `macos resource fork file is not processed`() = assertFalse(shouldProcess(File("._track.aif")))
}

class ParseArgsTest {
    @Test fun `flags are separated from paths`() =
        assertEquals(Options(verbose = true, dryRun = true, paths = listOf("a", "b")), parseArgs(arrayOf("--verbose", "--dry-run", "a", "b")))

    @Test fun `flags default to off`() =
        assertEquals(Options(verbose = false, dryRun = false, paths = listOf("a")), parseArgs(arrayOf("a")))
}

class SummaryTest {
    @Test fun `exit code is zero with no failures`() =
        assertEquals(0, Summary(rewritten = 3, alreadyProcessed = 10, failures = emptyList()).exitCode)

    @Test fun `exit code is one with failures`() =
        assertEquals(1, Summary(rewritten = 0, alreadyProcessed = 10, failures = listOf(File("x.mp3") to "no comment")).exitCode)

    @Test fun `report lists counts and each failure`() {
        val text = Summary(rewritten = 2, alreadyProcessed = 5, failures = listOf(File("/d/x.mp3") to "no comment")).report()
        assertTrue(text.contains("2 rewritten"))
        assertTrue(text.contains("5 already processed"))
        assertTrue(text.contains("1 need attention"))
        assertTrue(text.contains("/d/x.mp3") && text.contains("no comment"))
    }
}
