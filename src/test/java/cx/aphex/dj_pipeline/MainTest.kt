package cx.aphex.dj_pipeline

import ealvatag.audio.AudioFileIO
import ealvatag.tag.FieldKey
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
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

class KeyFromCamelotTest {
    @Test fun `minor codes follow mixed in key spelling round the wheel`() = assertEquals(
        listOf("Abm", "Ebm", "Bbm", "Fm", "Cm", "Gm", "Dm", "Am", "Em", "Bm", "F#m", "Dbm"),
        (1..12).map { keyFromCamelot("${it}A") },
    )

    @Test fun `major codes follow mixed in key spelling round the wheel`() = assertEquals(
        listOf("B", "F#", "Db", "Ab", "Eb", "Bb", "F", "C", "G", "D", "A", "E"),
        (1..12).map { keyFromCamelot("${it}B") },
    )

    @Test fun `zero padded code is accepted`() = assertEquals("Cm", keyFromCamelot("05A"))
    @Test fun `dual code gives both keys`() = assertEquals("Ab/Ebm", keyFromCamelot("4B/2A"))
    @Test fun `number past the end of the wheel has no key`() = assertNull(keyFromCamelot("13A"))
    @Test fun `zero has no key`() = assertNull(keyFromCamelot("0A"))
    @Test fun `double zero has no key`() = assertNull(keyFromCamelot("00A"))
    @Test fun `dual code with its second half off the wheel has no key`() = assertNull(keyFromCamelot("4B/13A"))
    @Test fun `dual code with its first half off the wheel has no key`() = assertNull(keyFromCamelot("0A/2A"))
    @Test fun `dual code with a missing half has no key`() = assertNull(keyFromCamelot("4B/"))
    @Test fun `letter other than A or B has no key`() = assertNull(keyFromCamelot("5C"))
    @Test fun `empty string has no key`() = assertNull(keyFromCamelot(""))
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

    @Test fun `missing key tag falls back to the key the camelot code stands for`() =
        assertEquals(Plan.Rewrite("05A - 140", "05A 140 E6 Cm", keyDerived = true), planComment(mik("05A - 140", key = null, grouping = "Energy 6")))

    @Test fun `blank key tag falls back to the camelot code too`() =
        assertEquals(Plan.Rewrite("3A - 128", "03A 128 E7 Bbm", keyDerived = true), planComment(mik("3A - 128", key = " ")))

    @Test fun `missing key tag on a dual camelot code gives both keys`() =
        assertEquals(Plan.Rewrite("4B/2A - 128", "04B/02A 128 E7 Ab/Ebm", keyDerived = true), planComment(mik("4B/2A - 128", key = null)))

    @Test fun `comment with a derived dual key counts as processed on the next run`() =
        assertEquals(Plan.AlreadyProcessed, planComment(TrackTags(listOf("04B/02A 128 E7 Ab/Ebm"), key = null, grouping = null)))

    @Test fun `missing key tag with a camelot code off the wheel needs attention and names the code`() {
        val plan = planComment(mik("13A - 128", key = null))
        assertTrue(plan is Plan.NeedsAttention && "wheel" in plan.reason && "13A" in plan.reason)
    }

    @Test fun `camelot code off the wheel needs attention even with a key tag`() {
        val plan = planComment(mik("13A - 128", key = "Am"))
        assertTrue(plan is Plan.NeedsAttention && "wheel" in plan.reason && "13A" in plan.reason)
    }

    @Test fun `camelot code zero needs attention even with a key tag`() {
        val plan = planComment(mik("0A - 128", key = "Am"))
        assertTrue(plan is Plan.NeedsAttention && "wheel" in plan.reason && "0A" in plan.reason)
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

class RewriteDescriptionTest {
    @Test fun `shows the old and new comment`() =
        assertEquals("\"3A - 128\" -> \"03A 128 E7 A#m\"", Plan.Rewrite("3A - 128", "03A 128 E7 A#m").describe())

    @Test fun `says when the key came from the camelot code`() =
        assertEquals(
            "\"05A - 140\" -> \"05A 140 E6 Cm\" (no Key tag, key taken from Camelot code)",
            Plan.Rewrite("05A - 140", "05A 140 E6 Cm", keyDerived = true).describe(),
        )
}

/** Runs the real read -> plan -> save path on small silent audio files, so an upgrade that breaks tag reading or writing fails here. */
class ProcessFileTest {
    @get:Rule val tmp = TemporaryFolder()

    /** Copies a silent fixture into the temp folder and tags it the way Mixed In Key leaves a track. */
    private fun track(fixture: String, comment: String, key: String?, grouping: String = "Energy 6"): File {
        val file = tmp.newFile(fixture)
        file.writeBytes(javaClass.getResourceAsStream("/fixtures/$fixture")!!.use { it.readBytes() })
        val audioFile = AudioFileIO.read(file)
        val tag = audioFile.tagOrSetNewDefault
        tag.setField(FieldKey.COMMENT, comment)
        tag.setField(FieldKey.GROUPING, grouping)
        if (key != null) tag.setField(FieldKey.KEY, key)
        audioFile.save()
        return file
    }

    private fun commentsOn(file: File): List<String> = AudioFileIO.read(file).tag.get().getAll(FieldKey.COMMENT)

    @Test fun `rewritten comment is saved to an mp3`() {
        val file = track("silence.mp3", comment = "5A - 140", key = "Cmin")
        assertEquals(Plan.Rewrite("5A - 140", "05A 140 E6 Cm"), processFile(file, dryRun = false))
        assertEquals(listOf("05A 140 E6 Cm"), commentsOn(file))
    }

    @Test fun `rewritten comment is saved to an aiff`() {
        val file = track("silence.aiff", comment = "5A - 140", key = "Cmin")
        assertEquals(Plan.Rewrite("5A - 140", "05A 140 E6 Cm"), processFile(file, dryRun = false))
        assertEquals(listOf("05A 140 E6 Cm"), commentsOn(file))
    }

    @Test fun `aiff with no key tag is saved with the key from its camelot code`() {
        val file = track("silence.aiff", comment = "05A - 140", key = null)
        assertEquals(Plan.Rewrite("05A - 140", "05A 140 E6 Cm", keyDerived = true), processFile(file, dryRun = false))
        assertEquals(listOf("05A 140 E6 Cm"), commentsOn(file))
    }

    @Test fun `saved track counts as processed on the next run`() {
        val file = track("silence.mp3", comment = "5A - 140", key = "Cm")
        processFile(file, dryRun = false)
        assertEquals(Plan.AlreadyProcessed, processFile(file, dryRun = false))
    }

    @Test fun `dry run reports the rewrite but leaves the file untouched`() {
        val file = track("silence.mp3", comment = "5A - 140", key = "Cm")
        val before = file.readBytes()
        assertEquals(Plan.Rewrite("5A - 140", "05A 140 E6 Cm"), processFile(file, dryRun = true))
        assertArrayEquals(before, file.readBytes())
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
