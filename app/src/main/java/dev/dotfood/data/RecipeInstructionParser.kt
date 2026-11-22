package dev.dotfood.data

internal object RecipeInstructionParser {
    private val marker = Regex(
        """(?:(?<line>^)[\t ]*|(?<=[\t ]))(?:(?<tip>(?:(?:pro[\t ]+|chef['’]s[\t ]+)?tips?|совет)[\t ]*[:：])|(?<serving>serving[\t ]+suggestions[\t ]*[:：])|(?:step|шаг)[\t ]+(?<named>[0-9]+)(?:[\t ]*[:：.)\-–—]|(?=[\t \n]|$))|(?<number>[0-9]+)[.)](?=[\t \n]|$)|(?<bare>[0-9]+)(?=[\t ]*$))[\t ]*""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
    )
    private val blankLines = Regex("""\n[\t ]*\n(?:[\t ]*\n)*""")
    private val titledLine = Regex(
        """^[\t ]*(\p{L}[\p{L}'’\-]*(?:[\t ]+\p{L}[\p{L}'’\-]*){0,5})[\t ]*[:：][\t ]*(?=[^\s])""",
        RegexOption.MULTILINE
    )
    private val actionVerbs = setOf(
        "add", "assemble", "bake", "beat", "blend", "boil", "brown", "chill", "chop", "combine",
        "cook", "cool", "cut", "drain", "fill", "finish", "fry", "grill", "heat", "knead", "make",
        "marinate", "mix", "peel", "place", "preheat", "prepare", "rest", "roast", "roll", "sauté",
        "saute", "season", "serve", "shape", "shred", "simmer", "slice", "steam", "stir", "whisk"
    )
    private val clauseWords = setOf("because", "if", "once", "that", "until", "when", "while")
    private val serviceWords = setOf("ingredients", "temperature", "time", "tip", "tips", "suggestions")
    private val horizontalSpace = Regex("""[\t ]+""")

    fun parse(value: String?): List<CookingInstruction> {
        val text = value.orEmpty().replace("\r\n", "\n").replace('\r', '\n').trim()
        if (text.isEmpty()) return emptyList()

        val explicitMarkers = findMarkers(text)
        val hasNumberedSteps = explicitMarkers.indices.any { index ->
            stepNumber(explicitMarkers[index]) != null && bodyAfter(text, explicitMarkers, index).isNotBlank()
        }
        val titledSteps = if (hasNumberedSteps) emptyList() else parseTitledSteps(text)
        val titledStarts = titledSteps.map { it.range.first }.toSet()
        val markers = (explicitMarkers + titledSteps).sortedBy { it.range.first }
        val hasStructuredSteps = hasNumberedSteps || titledSteps.isNotEmpty()

        return buildList {
            var number = 0
            fun addProse(value: String) {
                val paragraphs = if (hasStructuredSteps) listOf(value) else value.split(blankLines)
                for (paragraph in paragraphs) {
                    val prose = paragraph.trim()
                    if (prose.isNotEmpty()) {
                        add(if (hasStructuredSteps) CookingInstruction.Paragraph(prose)
                            else CookingInstruction.Step(++number, prose))
                    }
                }
            }

            addProse(text.substring(0, markers.firstOrNull()?.range?.first ?: text.length))
            markers.forEachIndexed { index, match ->
                val body = bodyAfter(text, markers, index).trim()
                add(when {
                    match.range.first in titledStarts ->
                        CookingInstruction.Step(++number, match.value.trimStart() + body)
                    body.isEmpty() -> CookingInstruction.Paragraph(match.value.trim())
                    match.groups["tip"] != null -> CookingInstruction.Tip(body)
                    match.groups["serving"] != null -> CookingInstruction.Serving(body)
                    else -> CookingInstruction.Step(++number, body)
                })
            }
        }
    }

    private fun parseTitledSteps(text: String): List<MatchResult> {
        val candidates = titledLine.findAll(text).filter { match ->
            val words = match.groupValues[1].lowercase().split(horizontalSpace)
            words.first() in actionVerbs && words.drop(1).none { it in clauseWords || it in serviceWords }
        }.toList()
        return if (candidates.size >= 2) candidates else emptyList()
    }

    private fun findMarkers(text: String): List<MatchResult> = buildList {
        var previousStep: Int? = null
        for (match in marker.findAll(text)) {
            val number = stepNumber(match)
            val atLineStart = match.groups["line"] != null
            val before = (match.range.first - 1 downTo 0).firstOrNull { !text[it].isWhitespace() }
            val afterSentence = before != null && text[before] in ".!?;"
            val isSection = match.groups["tip"] != null || match.groups["serving"] != null
            val isInlineStep = match.groups["bare"] == null && number != null &&
                (number == previousStep?.plus(1) || (match.groups["named"] != null && afterSentence))
            if (atLineStart || (isSection && afterSentence) || isInlineStep) {
                add(match)
                if (number != null) previousStep = number
            }
        }
    }

    private fun stepNumber(match: MatchResult): Int? =
        (match.groups["named"] ?: match.groups["number"] ?: match.groups["bare"])?.value?.toIntOrNull()

    private fun bodyAfter(text: String, markers: List<MatchResult>, index: Int): String =
        text.substring(markers[index].range.last + 1, markers.getOrNull(index + 1)?.range?.first ?: text.length)
}
