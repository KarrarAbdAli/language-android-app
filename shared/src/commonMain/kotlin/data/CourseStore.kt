package com.karrarabdali.languages.data

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.karrarabdali.languages.design.TextColours
import com.karrarabdali.languages.models.*
import com.russhwolf.settings.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/// The course store of the screen tree, as `.environment(store)` in the iOS app.
val LocalCourseStore = compositionLocalOf<CourseStore> { error("No CourseStore") }

/// The course the app shows, loaded from the server and kept while the app runs, and the learner's
/// choices (level, base language).
class CourseStore {
    sealed interface Phase {
        data object Loading : Phase
        data object Ready : Phase
        data class Failed(val message: String) : Phase
    }

    private val settings = Settings()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var phase by mutableStateOf<Phase>(Phase.Loading)
        private set
    var catalog by mutableStateOf<Catalog?>(null)
        private set
    var course by mutableStateOf<Course?>(null)
        private set
    var roles by mutableStateOf<Roles?>(null)
        private set
    var manifest by mutableStateOf<Manifest?>(null)
        private set

    private var langValue by mutableStateOf(settings.getString("lang", "en"))

    /// The learner's base language: every translation is shown in it, with English as the fallback.
    var lang: String
        get() = langValue
        set(value) {
            val old = langValue
            langValue = value
            settings.putString("lang", value)
            if (value != old) scope.launch { loadInterface() }
        }

    private var levelValue by mutableStateOf(Level.from(settings.getStringOrNull("level")) ?: Level.A1)

    var level: Level
        get() = levelValue
        set(value) {
            levelValue = value
            settings.putString("level", value.rawValue)
        }

    /// The course being learned ("pl", "en"), chosen on the first launch and in Settings.
    var code by mutableStateOf(settings.getString("course", "pl"))
        private set
    /// The accent, for a course with more than one (English: en-GB or en-US). Null for the others.
    var accent by mutableStateOf<String?>(null)
        private set
    private var chosenValue by mutableStateOf(settings.getBoolean("onboarded", false))
    /// The learner has picked their languages (the first-launch screen is done).
    var chosen: Boolean
        get() = chosenValue
        set(value) { chosenValue = value; settings.putBoolean("onboarded", value) }
    private val api = API()
    private var assetBase = Server.root
    private val units = Cache<CourseUnit>()
    private val wordLists = Cache<WordList>()
    private val lessons = Cache<Lesson>()
    private val exams = Cache<Exam>()
    private var lexiconValue: Lexicon? = null
    private var examBankValue: ExamBank? = null
    private var rulesValue: CourseRules? = null
    private var grammarValue: GrammarData? = null

    val currentLevel: CourseLevel? get() = course?.levels?.firstOrNull { it.id == level }
    val voice: String get() = accent ?: course?.voice ?: "pl-PL"
    val readyLanguages: List<BaseLanguage> get() = catalog?.baseLanguages?.filter { it.ready } ?: emptyList()
    /// With the American accent, English words that differ show the American word first.
    val american: Boolean get() = accent == "en-US"

    /// The base languages a course is ready for.
    fun languages(course: String): List<BaseLanguage> {
        val bases = catalog?.courses?.firstOrNull { it.code == course }?.bases
        return readyLanguages.filter { bases?.contains(it.code) ?: true }
    }

    /// A course's accents, from its course.json (null when it has one voice).
    suspend fun accents(course: String): List<String>? =
        if (course == code) this.course?.accents else runCatching { api.course(course).accents }.getOrNull()

    /// Saves the learner's choices and loads what changed: a new course or accent loads the course again,
    /// a new base language only the interface text.
    fun choose(course: String, lang: String, accent: String?) {
        chosen = true
        if (accent != null) settings.putString("accent.$course", accent)
        val reload = course != code || (accent != null && accent != this.accent)
        if (course != code) {
            code = course
            settings.putString("course", course)
        }
        if (lang != this.lang) this.lang = lang
        if (reload) reload()
    }

    /// The base language's own name, as in "English" or "Українська".
    val langName: String get() = catalog?.baseLanguages?.firstOrNull { it.code == lang }?.native ?: "English"

    /// The language being learned, named in the base language: "Polish", "Польська". Interface
    /// text gets it through the `{lang}` slot of `T`.
    val courseName: String
        get() = course?.name?.invoke(lang) ?: catalog?.courses?.firstOrNull { it.code == code }?.name?.invoke(lang) ?: code

    /// The level's name in the base language: Beginner, Elementary ...
    fun levelName(level: Level): String =
        catalog?.levels?.firstOrNull { it.id == level }?.name?.invoke(lang) ?: level.rawValue

    /// Loads the manifest, the catalog, the roles and the course, all at once.
    suspend fun load() {
        phase = Phase.Loading
        units.clear(); wordLists.clear(); lessons.clear(); exams.clear()
        lexiconValue = null; rulesValue = null; textColoursValue = null; examBankValue = null; grammarValue = null
        val code = code
        try {
            coroutineScope {
                val manifest = async { api.manifest() }
                val catalog = async { api.catalog() }
                val roles = async { api.roles() }
                val course = async { api.course(code) }
                this@CourseStore.manifest = manifest.await()
                this@CourseStore.catalog = catalog.await()
                this@CourseStore.roles = roles.await()
                this@CourseStore.course = course.await()
            }
            val accents = this.course?.accents
            accent = if (accents == null) null
            else settings.getStringOrNull("accent.$code")?.takeIf { it in accents } ?: this.course?.voice
            // a base language the course is not ready for falls back to the first it is ready for
            val ok = languages(code)
            if (ok.isNotEmpty() && ok.none { it.code == lang }) lang = ok.first().code
            // the learner's own choice stays saved when this course has nothing at that level yet
            val wanted = Level.from(settings.getStringOrNull("level")) ?: Level.A1
            levelValue = this.course?.openLevel(wanted) ?: wanted
            assetBase = resolveUrl(api.manifestURL, manifest!!.assetBase)
            loadInterface()
            // the recordings are a bonus: without them every line uses the device's voice
            val audio = runCatching { api.audio(code) }.getOrNull()
            Speaker.recordings = audio?.let { Recordings(it, asset("assets/audio/$code/")) } ?: Recordings()
            phase = Phase.Ready
            // the word timings follow: until they are in, a recording lights up as a whole
            if (audio != null) {
                runCatching { api.timing(code) }.getOrNull()?.let {
                    Speaker.recordings = Speaker.recordings.copy(timing = it.words)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            phase = Phase.Failed(e.message ?: e.toString())
        }
    }

    /// Loads the course again in the store's own time, so leaving the screen that asked does not
    /// stop it (`Task { await store.load() }` in the iOS app).
    fun reload() {
        scope.launch { load() }
    }

    /// Loads the interface text for the base language, with English under it for anything missing,
    /// as the website does. Without it the app shows its English.
    suspend fun loadInterface() {
        val lang = lang
        val (en, here) = coroutineScope {
            val english = async { runCatching { api.ui("en") }.getOrNull() }
            val local = async { if (lang == "en") null else runCatching { api.ui(lang) }.getOrNull() }
            english.await() to local.await()
        }
        if (lang != this.lang) return
        Interface.use(english = en ?: emptyMap(), local = here ?: emptyMap(), lang = lang)
        course?.let { Interface.course(it.code, it.name, it.nameIn) }
    }

    /// The full address of a picture or recording named in a course file (`assets/...`).
    fun asset(path: String): String = assetBase + path.removePrefix("/")

    suspend fun unit(id: String): CourseUnit {
        val code = code
        val american = american
        return units.value(id) {
            val unit = api.unit(code, id)
            if (american && unit is SceneUnit) unit.american() else unit
        }
    }

    suspend fun scene(id: String): SceneUnit? = unit(id) as? SceneUnit

    fun cachedUnit(id: String): CourseUnit? = units.cached(id)

    suspend fun wordList(id: String): WordList {
        val code = code
        val american = american
        return wordLists.value(id) { api.wordList(code, id).let { if (american) it.american() else it } }
    }

    suspend fun lesson(id: String): Lesson = lessons.value(id) { api.lesson(code, id) }

    suspend fun exam(id: String): Exam = exams.value(id) { api.exam(code, id) }

    /// Every exam of the course, with the official papers after ours.
    suspend fun examBank(): ExamBank = examBankValue ?: api.examBank(code).also { examBankValue = it }

    suspend fun lexicon(): Lexicon = lexiconValue ?: api.lexicon(code).also { lexiconValue = it }

    suspend fun rules(): CourseRules = rulesValue ?: api.rules(code).also { rulesValue = it }

    /// The data the scene grammar labs use: the things to count at the market.
    suspend fun grammarData(): GrammarData = grammarValue ?: api.grammarData(code).also { grammarValue = it }

    fun role(key: String): Role? = roles?.roles?.get(key)

    private var textColoursValue: TextColours? = null

    /// What colours the learner's own text, as on the website: every scene word by its gender, the
    /// lexicon's tags (v for verbs, pl for plurals, m f n), and the forms with a coloured ending.
    /// Keys are lowercase.
    suspend fun textColours(): TextColours {
        textColoursValue?.let { return it }
        val out = mutableMapOf<String, String>()
        var ends: Map<String, List<FormEnding>> = emptyMap()
        val ids = (course?.levels ?: emptyList()).flatMap { level -> level.vocabulary.filter { it.open }.map { it.id } }
        for (id in ids) {
            val scene = runCatching { scene(id) }.getOrNull() ?: continue
            for (item in scene.items) item.g?.let {
                val word = Markup.plain(item.w).lowercase()
                out[word] = it.rawValue
                if (Arabic.has(word)) out[Arabic.bare(word)] = it.rawValue
            }
        }
        runCatching { lexicon() }.getOrNull()?.let { lexicon ->
            for ((word, tag) in lexicon.tags) out[word.lowercase()] = tag
            ends = lexicon.ends ?: emptyMap()
        }
        return TextColours(out, ends).also { textColoursValue = it }
    }
}

/// Files loaded once and kept; two screens asking at the same time share one download.
class Cache<Value> {
    private val values = mutableMapOf<String, Value>()
    private val running = mutableMapOf<String, CompletableDeferred<Value>>()

    fun cached(id: String): Value? = values[id]

    suspend fun value(id: String, load: suspend () -> Value): Value {
        values[id]?.let { return it }
        running[id]?.let { return it.await() }
        val task = CompletableDeferred<Value>()
        running[id] = task
        try {
            val value = load()
            values[id] = value
            task.complete(value)
            return value
        } catch (e: Exception) {
            task.completeExceptionally(e)
            throw e
        } finally {
            running.remove(id)
        }
    }

    fun clear() {
        values.clear()
        running.clear()
    }
}
