package cx.aphex.dj_pipeline

import ealvatag.audio.AudioFileIO
import ealvatag.tag.FieldKey
import ealvatag.tag.NullTag
import java.io.File
import kotlin.system.exitProcess

/*
 * Rewrites the Mixed In Key comment ("3A - 128") into the DJ library format ("03A 128 E7 A#m")
 * on every mp3/aif/aiff under the given paths. The key comes from the Key tag, or from the
 * Camelot code when a track has no Key tag.
 *
 * Usage: MainKt [--dry-run] [--verbose] <file-or-directory>...
 *   --dry-run   report what would change without saving anything
 *   --verbose   also print a line for every already-processed track
 *
 * Exit code is 1 if any track needs attention (missing/unrecognised tags, unreadable file).
 */

val VALID_EXTENSIONS: Array<String> = arrayOf("mp3", "aif", "aiff")

fun String.isValidExtension(): Boolean = this.lowercase() in VALID_EXTENSIONS

/** Audio files we tag. Skips macOS "._" resource-fork files, which Dropbox sometimes leaves beside the real track. */
fun shouldProcess(file: File): Boolean =
    !file.name.startsWith("._") && file.extension.isValidExtension()

/** Still thrown by processdeemix.kt; this script reports missing fields through [Plan.NeedsAttention] instead. */
class MissingTagFieldException(fieldKey: FieldKey) : Exception("❌ ERROR: Missing tag field: [$fieldKey]")

data class Options(val verbose: Boolean, val dryRun: Boolean, val paths: List<String>)

fun parseArgs(args: Array<String>): Options = Options(
    verbose = "--verbose" in args,
    dryRun = "--dry-run" in args,
    paths = args.filterNot { it.startsWith("--") },
)

/** The tag values the pipeline cares about. [comments] holds every comment frame on the file, in tag order. */
data class TrackTags(val comments: List<String>, val key: String?, val grouping: String?)

sealed class Plan {
    /** [keyDerived] is true when the track had no Key tag and the key came from the Camelot code instead. */
    data class Rewrite(val oldComment: String, val newComment: String, val keyDerived: Boolean = false) : Plan() {
        fun describe(): String =
            "\"$oldComment\" -> \"$newComment\"" + if (keyDerived) " (no Key tag, key taken from Camelot code)" else ""
    }
    object AlreadyProcessed : Plan()
    data class NeedsAttention(val reason: String) : Plan()
}

/** Mixed In Key's comment: "3A - 128", "4B/2A - 127.98" */
private val MIK_COMMENT = Regex("""^(\d{1,2}[AB](?:/\d{1,2}[AB])?)\s*-\s*(\d+(?:\.\d+)?)$""")

/** Our processed comment: "03A 128 E7 A#m", "04B/02A 128 E7 Gm" */
private val PROCESSED_COMMENT = Regex("""^(\d{2}[AB](?:/\d{2}[AB])?) (\d+) E(\d+) (\S+)$""")

/** Mixed In Key's grouping: "Energy 7", possibly with a label after it: "Energy 6 - Armada Music Albums" */
private val ENERGY_GROUPING = Regex("""^\s*Energy\s*(\d+)""")

/** Decides what to do with a track from its tags alone. Pure, so it is unit-testable without audio files. */
fun planComment(tags: TrackTags): Plan {
    // A processed comment wins, even when sitting behind a "Purchased at Beatport" note.
    for (comment in tags.comments) {
        val match = PROCESSED_COMMENT.find(comment.trim()) ?: continue
        val (camelot, bpm, energy, key) = match.destructured
        val canonical = makeComment(camelot, normaliseKey(key), bpm.toDouble(), energy.toInt())
        return if (canonical == comment.trim()) Plan.AlreadyProcessed else Plan.Rewrite(comment, canonical)
    }

    val mikMatch = tags.comments.firstNotNullOfOrNull { MIK_COMMENT.find(it.trim()) }
        ?: return if (tags.comments.isEmpty()) {
            Plan.NeedsAttention("no comment tag (not analysed by Mixed In Key yet?)")
        } else {
            Plan.NeedsAttention("comment not in Mixed In Key format: " + tags.comments.joinToString(" | ") { "\"$it\"" })
        }
    val (camelotKey, bpmString) = mikMatch.destructured

    // Checked for every track, so a code like "13A" is never rewritten into a comment that then looks processed.
    val camelotKeyName = keyFromCamelot(camelotKey)
        ?: return Plan.NeedsAttention("Camelot code \"$camelotKey\" is not on the wheel")
    // A track can carry a Mixed In Key comment but no Key tag; the Camelot code names the same key.
    val keyTag = tags.key?.takeIf { it.isNotBlank() }
    val key = keyTag?.let(::normaliseKey) ?: camelotKeyName
    val grouping = tags.grouping
        ?: return Plan.NeedsAttention("missing Grouping tag")
    val energyLevel = ENERGY_GROUPING.find(grouping)?.groupValues?.get(1)?.toInt()
        ?: return Plan.NeedsAttention("Grouping tag not in \"Energy N\" format: \"$grouping\"")

    val newComment = makeComment(makeCamelotKeyDoubleDigit(camelotKey), key, bpmString.toDouble(), energyLevel)
    return Plan.Rewrite(mikMatch.value, newComment, keyDerived = keyTag == null)
}

// Makes a comment in the form: 03A 128 E7 A#m
private fun makeComment(camelotKey: String, key: String, bpm: Double, energyLevel: Int): String =
    "$camelotKey ${"%.0f".format(bpm)} E$energyLevel $key"

// Make camelot keys double digit, e.g. 1A -> 01A, 2B -> 02B, 11A -> 11A 4B/2A -> 04B/02A
fun makeCamelotKeyDoubleDigit(comment: String): String {
    val regex = """(\d+)(A|B)""".toRegex()
    return regex.replace(comment) {
        val (digits, rest) = it.destructured
        String.format("%02d", digits.toInt()) + rest
    }
}

private val CAMELOT_CODE = Regex("""(\d{1,2})([AB])""")

// Keys round the Camelot wheel from 1 to 12, spelled the way Mixed In Key writes them.
private val CAMELOT_MINOR_KEYS = listOf("Abm", "Ebm", "Bbm", "Fm", "Cm", "Gm", "Dm", "Am", "Em", "Bm", "F#m", "Dbm")
private val CAMELOT_MAJOR_KEYS = listOf("B", "F#", "Db", "Ab", "Eb", "Bb", "F", "C", "G", "D", "A", "E")

/** The key a Camelot code stands for: "5A" -> "Cm", "4B/2A" -> "Ab/Ebm". Null if a code is not on the wheel, e.g. "13A". */
fun keyFromCamelot(camelot: String): String? =
    camelot.split("/").map { code ->
        val (number, letter) = CAMELOT_CODE.matchEntire(code.trim())?.destructured ?: return null
        val wheel = if (letter == "A") CAMELOT_MINOR_KEYS else CAMELOT_MAJOR_KEYS
        wheel.getOrNull(number.toInt() - 1) ?: return null
    }.joinToString("/")

private val KEY_SPELLING = Regex("""^([A-Ga-g])\s*([#♯b♭]?)\s*(.*)$""")
private val MINOR_SUFFIXES = setOf("m", "min", "minor")
private val MAJOR_SUFFIXES = setOf("", "maj", "major")

/** Normalises key spelling to "Ab" for major and "Abm" for minor. Anything unrecognised is returned trimmed. */
fun normaliseKey(raw: String): String {
    val trimmed = raw.trim()
    val match = KEY_SPELLING.find(trimmed) ?: return trimmed
    val (letter, accidental, suffix) = match.destructured
    val root = letter.uppercase() + when (accidental) { "♯" -> "#"; "♭" -> "b"; else -> accidental }
    return when (suffix.trim().lowercase()) {
        in MINOR_SUFFIXES -> root + "m"
        in MAJOR_SUFFIXES -> root
        else -> trimmed
    }
}

data class Summary(val rewritten: Int, val alreadyProcessed: Int, val failures: List<Pair<File, String>>) {
    val exitCode: Int get() = if (failures.isEmpty()) 0 else 1

    fun report(): String = buildString {
        appendLine("$rewritten rewritten, $alreadyProcessed already processed, ${failures.size} need attention")
        failures.forEach { (file, reason) -> appendLine("❌ $file: $reason") }
    }
}

fun main(args: Array<String>) {
    val options = parseArgs(args)
    if (options.paths.isEmpty()) {
        System.err.println("usage: MainKt [--dry-run] [--verbose] <file-or-directory>...")
        exitProcess(2)
    }
    val summary = processPaths(options)
    print(summary.report())
    exitProcess(summary.exitCode)
}

fun processPaths(options: Options): Summary {
    var rewritten = 0
    var alreadyProcessed = 0
    val failures = mutableListOf<Pair<File, String>>()
    val prefix = if (options.dryRun) "[dry-run] " else ""

    options.paths.map(::File).filter { it.exists() }
        .flatMap { if (it.isDirectory) it.walkBottomUp().filter(File::isFile).toList() else listOf(it) }
        .filter(::shouldProcess)
        .forEach { file ->
            when (val plan = processFile(file, options.dryRun)) {
                is Plan.Rewrite -> { rewritten++; println("$prefix✅ $file: ${plan.describe()}") }
                is Plan.AlreadyProcessed -> { alreadyProcessed++; if (options.verbose) println("⏭ $file: already processed") }
                is Plan.NeedsAttention -> { failures += file to plan.reason; println("❌ $file: ${plan.reason}") }
            }
        }
    return Summary(rewritten, alreadyProcessed, failures)
}

/** Reads the tags, decides, and saves the new comment unless [dryRun]. Any exception becomes NeedsAttention so one bad file never stops the run. */
fun processFile(file: File, dryRun: Boolean): Plan = try {
    val audioFile = AudioFileIO.read(file)
    val tag = audioFile.tag.or(NullTag.INSTANCE)
    val tags = TrackTags(
        comments = tag.getAll(FieldKey.COMMENT),
        key = tag.getValue(FieldKey.KEY).orNull(),
        grouping = tag.getValue(FieldKey.GROUPING).orNull(),
    )
    val plan = planComment(tags)
    if (plan is Plan.Rewrite && !dryRun) {
        tag.setField(FieldKey.COMMENT, plan.newComment)
        audioFile.save()
    }
    plan
} catch (e: Exception) {
    Plan.NeedsAttention("${e.javaClass.simpleName}: ${e.message}")
}
