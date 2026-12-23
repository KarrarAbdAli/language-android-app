package com.karrarabdali.languages.lessons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.karrarabdali.languages.data.T
import com.karrarabdali.languages.data.TL
import com.karrarabdali.languages.models.*

// The grammar labs of the courses whose scene words come with an article, as on the website's scene page:
// a, an or no word (English), el or la (Spanish), le or la (French); and هٰذَا or هٰذِهِ (this) in Arabic. The iOS
// app has the same file.

// MARK: a, an or no word

/// English: the article comes with each scene word (`a`): a before a consonant sound, an before a vowel
/// sound, none for more than one or for things you cannot count.
object ArticleLab {
    fun line(item: SceneItem): String = when {
        item.plural == true -> "They're ${item.w}."
        item.a.isNullOrEmpty() -> "It's ${item.w}."
        else -> "It's ${item.a} ${item.w}."
    }

    fun questions(scene: SceneUnit): List<Question> {
        val items = scene.items.filter { it.a != "the" }
        fun some(n: Int, keep: (SceneItem) -> Boolean) = items.filter(keep).shuffled().take(n)
        val first = some(3) { it.plural != true && it.a == "a" } + some(3) { it.plural != true && it.a == "an" } +
            some(2) { it.plural == true || it.a.isNullOrEmpty() }
        val picked = (first + items.shuffled()).distinct().take(8).shuffled()
        return picked.map { item ->
            val a = if (item.plural == true) "" else item.a.orEmpty()
            ChoiceQuestion(
                t = item.t, options = listOf("a", "an", "–"), a = if (a == "a") 0 else if (a == "an") 1 else 2,
                s = "${if (item.plural == true) "They're" else "It's"} ___ ${item.w}.", pic = Pic.SceneWord(scene.id, item.w),
                why = TL(
                    if (a == "a") "{w} a before a consonant sound." else if (a == "an") "{w} an before a vowel sound."
                    else "{w} No word before more than one thing, or a thing you cannot count.",
                ) { mapOf("w" to line(item)) },
            )
        }
    }
}

@Composable
fun ArticleLab(scene: SceneUnit, practice: () -> Unit) {
    fun pick(n: Int, keep: (SceneItem) -> Boolean) = scene.items.filter(keep).take(n).map(ArticleLab::line)
    val one = pick(2) { it.plural != true && it.a == "a" }
    val vowel = pick(2) { it.plural != true && it.a == "an" }
    val none = (pick(2) { it.plural == true } + pick(2) { it.plural != true && it.a == "" }).take(3)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RuleCard(1, T("What is it? It's a..."),
            T("Use a before a consonant sound: a cup, a tree. Use an before a vowel sound: an apple, an egg."),
            one.ifEmpty { listOf("It's a cup.") } + vowel.ifEmpty { listOf("It's an apple.") }, scene = scene)
        RuleCard(2, T("No a or an"),
            T("More than one thing takes no a or an: They're apples. Nor do things you cannot count, like bread, milk or rain."),
            none.ifEmpty { listOf("They're apples.", "It's bread.") }, scene = scene)
        LabBox(T("Point and say it"), T("Tap a close-up from the picture to hear it. Then choose a, an or no word."),
            T("Start: 8 pictures"), practice) {
            PictureWordGrid(scene.items) { item -> PictureWord(scene.img, item, ArticleLab.line(item), null) }
        }
    }
}

// MARK: el or la

/// Spanish: el or la. The ending is a good guess (-o el, -a and -ción la); the words that break the rule are
/// learnt with their article. A feminine word that starts with a stressed a takes el (el agua): it is left out.
object ElLaLab {
    /// "el vaso" -> "vaso"
    fun bare(item: SceneItem): String = item.w.replace(Regex("^(el|la)\\s"), "")

    fun words(scene: SceneUnit): List<SceneItem> = scene.items.filter { item ->
        item.plural != true && " / " !in item.w &&
            ((item.g == Gender.M && item.w.startsWith("el ")) || (item.g == Gender.F && item.w.startsWith("la ")))
    }

    fun examples(scene: SceneUnit, g: Gender, keep: (String) -> Boolean): List<String> {
        val all = words(scene).filter { it.g == g }
        return all.filter { keep(bare(it)) }.ifEmpty { all }.take(3).map { it.w }
    }

    fun why(item: SceneItem): Localized {
        val b = bare(item).substringBefore(" ")
        val w = { _: String -> mapOf("w" to item.w) }
        return when {
            item.g == Gender.F && listOf("ción", "sión", "dad", "tad").any(b::endsWith) -> TL("Words that end in -ción, -sión or -dad take la.")
            item.g == Gender.F && b.endsWith("a") -> TL("Most words that end in -a take la.")
            item.g == Gender.M && b.endsWith("o") -> TL("Most words that end in -o take el.")
            item.g == Gender.M && b.endsWith("a") -> TL("Careful: {w} ends in -a but takes el.", slots = w)
            item.g == Gender.F && b.endsWith("o") -> TL("Careful: {w} ends in -o but takes la.", slots = w)
            else -> TL("Learn it with its article: {w}.", slots = w)
        }
    }

    fun questions(scene: SceneUnit): List<Question> = words(scene).shuffled().take(10).map { item ->
        ChoiceQuestion(
            t = TL("{w} means {tr}. Which article goes in front?") { mapOf("w" to bare(item), "tr" to item.t(it)) },
            options = listOf("el", "la"), a = if (item.g == Gender.F) 1 else 0,
            s = "___ ${bare(item)}", pic = Pic.SceneWord(scene.id, item.w), why = why(item),
        )
    }
}

@Composable
fun ElLaLab(scene: SceneUnit, practice: () -> Unit) {
    val odd = ElLaLab.words(scene).filter { item ->
        val b = ElLaLab.bare(item)
        (item.g == Gender.M && !b.endsWith("o")) || (item.g == Gender.F && !b.endsWith("a"))
    }.take(3).map { it.w }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RuleCard(1, T("el: men, boys and most words that end in -o"), T("el padre, el hijo, el vaso. In the plural, el becomes los: los vasos."),
            ElLaLab.examples(scene, Gender.M) { it.endsWith("o") }, gender = "m", scene = scene)
        RuleCard(2, T("la: women, girls and most words that end in -a"),
            T("la madre, la hija, la mesa. Words in -ción and -dad take la too. In the plural, la becomes las: las mesas."),
            ElLaLab.examples(scene, Gender.F) { it.endsWith("a") }, gender = "f", scene = scene)
        RuleCard(3, T("The rest: learn the word with its article"),
            T("el café, la leche, el día, la mano. And el agua: a feminine word that starts with a stressed a takes el."),
            odd.ifEmpty { listOf("el café", "la leche") }, scene = scene)
        LabBox(T("Every word in the picture, by gender"),
            T("Blue for el, orange for la. Tap to hear each one, and learn the article with the word."),
            T("Sort them: 10 words"), practice) {
            PictureWordGrid(ElLaLab.words(scene)) { item -> PictureWord(scene.img, item, item.w, item.g?.rawValue) }
        }
    }
}

// MARK: le or la

/// French: le or la. The ending is a good guess (-age, -eau, -ment le; -tion, -té, -ette la); before a vowel both
/// become l', which hides the gender, so those words are asked with un or une.
object LeLaLab {
    /// "le sac" -> "sac", "l'eau" -> "eau"
    fun bare(item: SceneItem): String = item.w.replace(Regex("^(le |la |l['’])"), "")

    /// The word starts with a vowel: its article is l'.
    fun short(item: SceneItem): Boolean = item.w.startsWith("l'") || item.w.startsWith("l’")

    private fun un(item: SceneItem): String = "${if (item.g == Gender.F) "une" else "un"} ${bare(item)}"

    fun words(scene: SceneUnit): List<SceneItem> =
        scene.items.filter { (it.g == Gender.M || it.g == Gender.F) && it.plural != true && " / " !in it.w }

    fun examples(scene: SceneUnit, g: Gender, keep: (String) -> Boolean): List<String> {
        val all = words(scene).filter { it.g == g && !short(it) }
        return all.filter { keep(bare(it).substringBefore(" ")) }.ifEmpty { all }.take(3).map { it.w }
    }

    fun why(item: SceneItem): Localized {
        val b = bare(item).substringBefore(" ")
        val w = { _: String -> mapOf("w" to item.w) }
        return when {
            item.g == Gender.F && listOf("tion", "sion", "té", "ette", "ance", "ence", "ure", "ade", "ée").any(b::endsWith) ->
                TL("Words that end in -tion, -té, -ette or -ure take la.")
            item.g == Gender.M && listOf("age", "eau", "ment", "isme", "oir").any(b::endsWith) ->
                TL("Words that end in -age, -eau, -ment or -oir take le.")
            short(item) -> TL("Before a vowel le and la both become l'. Learn it with un or une: {w}.") { mapOf("w" to un(item)) }
            item.g == Gender.F && b.endsWith("e") -> TL("Most words that end in -e take la.")
            item.g == Gender.M && b.endsWith("e") -> TL("Careful: {w} ends in -e but takes le.", slots = w)
            item.g == Gender.M -> TL("Most words that end in a consonant take le.")
            else -> TL("Learn it with its article: {w}.", slots = w)
        }
    }

    fun questions(scene: SceneUnit): List<Question> = words(scene).shuffled().take(10).map { item ->
        ChoiceQuestion(
            t = TL("{w} means {tr}. Which article goes in front?") { mapOf("w" to bare(item), "tr" to item.t(it)) },
            options = if (short(item)) listOf("un", "une") else listOf("le", "la"), a = if (item.g == Gender.F) 1 else 0,
            s = "___ ${bare(item)}", pic = Pic.SceneWord(scene.id, item.w), why = why(item),
        )
    }
}

@Composable
fun LeLaLab(scene: SceneUnit, practice: () -> Unit) {
    val vowel = LeLaLab.words(scene).filter(LeLaLab::short).take(2).map { it.w }
    val more = scene.items.filter { it.plural == true }.take(if (vowel.isEmpty()) 2 else 1).map { it.w }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RuleCard(1, T("le: men, boys and most words that end in a consonant"),
            T("le père, le fils, le sac. Words in -age, -eau and -ment take le too: le fromage, le bureau."),
            LeLaLab.examples(scene, Gender.M) { !it.endsWith("e") }, gender = "m", scene = scene)
        RuleCard(2, T("la: women, girls and most words that end in -e"),
            T("la mère, la fille, la table. Words in -tion, -té and -ette take la too."),
            LeLaLab.examples(scene, Gender.F) { it.endsWith("e") }, gender = "f", scene = scene)
        RuleCard(3, T("l' before a vowel, les for more than one"),
            T("Before a vowel or a silent h, le and la become l': l'ami, l'eau, l'homme. In the plural every word takes les."),
            (vowel + more).ifEmpty { listOf("l'eau", "les tables") }, scene = scene)
        LabBox(T("Every word in the picture, by gender"),
            T("Blue for le, orange for la. Tap to hear each one, and learn the article with the word."),
            T("Sort them: 10 words"), practice) {
            PictureWordGrid(LeLaLab.words(scene)) { item -> PictureWord(scene.img, item, item.w, item.g?.rawValue) }
        }
    }
}

// MARK: هٰذَا or هٰذِهِ

/// Arabic: which "this" goes in front. A word is feminine when it ends in ة, with a few to learn; things in the
/// plural take the feminine word as well.
object HadhaLab {
    const val TA = "ة"

    fun words(scene: SceneUnit): List<SceneItem> =
        scene.items.filter { (it.g == Gender.M || it.g == Gender.F) && it.plural != true }

    fun endsInTa(item: SceneItem): Boolean = Arabic.bare(item.w).substringBefore(" ").endsWith(TA)

    fun dem(art: Map<String, String>?, g: Gender?): String = if (g == Gender.F) art?.get("f") ?: "هٰذِهِ" else art?.get("m") ?: "هٰذَا"

    fun line(item: SceneItem, art: Map<String, String>?): String = "${dem(art, if (item.plural == true) Gender.F else item.g)} ${item.w}"

    fun examples(scene: SceneUnit, art: Map<String, String>?, g: Gender, keep: (SceneItem) -> Boolean): List<String> {
        val all = words(scene).filter { it.g == g }
        return all.filter(keep).ifEmpty { all }.take(3).map { line(it, art) }
    }

    fun why(item: SceneItem, art: Map<String, String>?): Localized = when {
        item.g == Gender.F && endsInTa(item) -> TL("A word that ends in {end} takes {dem}.") { mapOf("end" to TA, "dem" to dem(art, Gender.F)) }
        item.g == Gender.F -> TL("Careful: {w} does not end in {end}, but it is feminine.") { mapOf("w" to item.w, "end" to TA) }
        endsInTa(item) -> TL("Careful: {w} ends in {end}, but it is masculine.") { mapOf("w" to item.w, "end" to TA) }
        else -> TL("Most words with no {end} at the end take {dem}.") { mapOf("end" to TA, "dem" to dem(art, Gender.M)) }
    }

    fun questions(scene: SceneUnit, art: Map<String, String>?): List<Question> = words(scene).shuffled().take(10).map { item ->
        ChoiceQuestion(
            t = TL("{w} means {tr}. Which word goes in front?") { mapOf("w" to item.w, "tr" to item.t(it)) },
            options = listOf(dem(art, Gender.M), dem(art, Gender.F)), a = if (item.g == Gender.F) 1 else 0,
            s = "___ ${item.w}", pic = Pic.SceneWord(scene.id, item.w), why = why(item, art),
        )
    }
}

@Composable
fun HadhaLab(scene: SceneUnit, art: Map<String, String>?, practice: () -> Unit) {
    val end = "end" to HadhaLab.TA
    val he = "dem" to HadhaLab.dem(art, Gender.M)
    val she = "dem" to HadhaLab.dem(art, Gender.F)
    val odd = HadhaLab.words(scene).filter { it.g == Gender.F && !HadhaLab.endsInTa(it) }.take(2)
    val many = scene.items.filter { it.plural == true && it.g != Gender.M }.take(2)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RuleCard(1, T("{dem}: men, boys and most things", mapOf(he)),
            T("Say {dem} (this) before a masculine word. Most words with no {end} at the end are masculine.", mapOf(he, end)),
            HadhaLab.examples(scene, art, Gender.M) { !HadhaLab.endsInTa(it) }, gender = "m", scene = scene)
        RuleCard(2, T("{dem}: women, girls and words that end in {end}", mapOf(she, end)),
            T("Say {dem} before a feminine word. {end} at the end of a word nearly always makes it feminine.", mapOf(she, end)),
            HadhaLab.examples(scene, art, Gender.F, HadhaLab::endsInTa), gender = "f", scene = scene)
        if (odd.isNotEmpty()) {
            RuleCard(3, T("Feminine without {end}", mapOf(end)),
                T("A few words are feminine with no {end}: the sun, the earth, a house, and parts of the body that come in twos. Learn them one by one.", mapOf(end)),
                odd.map { HadhaLab.line(it, art) }, gender = "f", scene = scene)
        } else if (many.isNotEmpty()) {
            RuleCard(3, T("More than one thing: {dem}", mapOf(she)),
                T("Things in the plural are treated like one feminine word, so they take {dem} too.", mapOf(she)),
                many.map { HadhaLab.line(it, art) }, gender = "f", scene = scene)
        }
        LabBox(T("Every word in the picture, by gender"), T("Blue for masculine, orange for feminine. Tap to hear each one."),
            T("Sort them: 10 words"), practice) {
            PictureWordGrid(HadhaLab.words(scene)) { item -> PictureWord(scene.img, item, HadhaLab.line(item, art), item.g?.rawValue) }
        }
    }
}
