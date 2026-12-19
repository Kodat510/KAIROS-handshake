package com.kairos.handshake.extract

/**
 * Promise and time words for Hindi (Devanagari), Tamil, Tanglish, Kannada and Kanglish, as data.
 *
 * TO BE CHECKED BY A NATIVE SPEAKER. Written from grammar references, not from recordings: every list
 * here is a first guess and should be reviewed by a native speaker of each language before it is
 * trusted. Unit tests in IndicRulesTest pin the current behaviour.
 *
 * Each language has whole phrases, word endings (matched glued to a verb stem, because these
 * languages put the verb last and ASR writes it as one word), soft phrasings that are not a promise
 * (reject wins over accept), and time words mapped to the English words [DateParser] understands.
 */
data class LangRules(
    val accept: List<String>,
    val acceptEndings: List<String>,
    val reject: List<String>,
    val timeWords: Map<String, String>,
    /** Pronouns and helper verbs dropped from the item. */
    val filler: List<String>,
)

object IndicRules {
    /** Hindi as the Hindi ASR writes it (Devanagari). Roman Hinglish stays in [PromiseRules]. */
    val HINDI = LangRules(
        accept = listOf("ला दूंगा", "ला दूँगा", "भेज दूंगा", "भेज दूँगा", "कर दूंगा", "कर दूँगा", "कर देता हूं", "कर देता हूँ", "ले आऊंगा", "ले आऊँगा"),
        // First person future: दूंगा, करूंगा, लाऊंगा, भेजूंगी ... (with and without chandrabindu).
        acceptEndings = listOf("ूंगा", "ूँगा", "ूंगी", "ूँगी", "ऊंगा", "ऊँगा", "ऊंगी", "ऊँगी"),
        reject = listOf("देखता हूं", "देखता हूँ", "देखती हूं", "देखते हैं", "शायद", "कोशिश करूंगा", "कोशिश करूँगा", "ट्राई करूंगा", "सोचता हूं", "सोचूंगा", "सोचूँगा"),
        timeWords = mapOf(
            "आज" to "today", "कल" to "kal", "परसों" to "parso", "सुबह" to "morning", "दोपहर" to "afternoon",
            "शाम" to "evening", "रात" to "night", "आज रात" to "tonight",
        ),
        filler = listOf("मैं", "मै", "तुम्हें", "तुझे", "आपको", "तेरे लिए", "आपके लिए", "को", "ला", "दे", "भेज", "कर", "ले"),
    )

    /** Tamil in Tamil script and in Roman letters (Tanglish). */
    val TAMIL = LangRules(
        accept = listOf(
            "கொண்டு வரேன்", "கொண்டு வருவேன்", "தரேன்", "தருவேன்", "அனுப்புறேன்", "அனுப்புவேன்", "பண்றேன்", "பண்ணிடுவேன்",
            "kondu varen", "kondu varuven", "tharen", "tharuven", "anuppuren", "anuppuven", "panren", "panniduren", "panniduven",
            "kudukkuren", "kudukaren", "kudupen", "seiven", "senjuduven", "mudichiduven",
        ),
        // First person future (-வேன் / -ven), and the colloquial -டுவேன் / -duven ("I will surely").
        acceptEndings = listOf("வேன்", "டுவேன்", "duven", "uven"),
        reject = listOf(
            "பார்க்கிறேன்", "பாக்குறேன்", "பார்க்கலாம்", "பாக்கலாம்", "ஒருவேளை", "தெரியல", "முயற்சி பண்றேன்", "ட்ரை பண்றேன்", "யோசிக்கிறேன்",
            "paakuren", "paakkiren", "paakalam", "paakkalam", "oruvelai", "theriyala", "try panren", "try pannuven", "yosikkiren",
        ),
        timeWords = mapOf(
            "இன்று" to "today", "இன்னைக்கு" to "today", "இன்னிக்கு" to "today", "நாளை" to "tomorrow", "நாளைக்கு" to "tomorrow",
            "நாளன்னைக்கு" to "day after tomorrow", "காலை" to "morning", "காலையில" to "morning", "மதியம்" to "afternoon",
            "சாயங்காலம்" to "evening", "மாலை" to "evening", "ராத்திரி" to "night", "இரவு" to "night",
            "inniki" to "today", "innaikku" to "today", "innikku" to "today", "naalai" to "tomorrow", "naalaikku" to "tomorrow",
            "naalannaikku" to "day after tomorrow", "kaalai" to "morning", "kaalaila" to "morning", "madhiyam" to "afternoon",
            "saayangaalam" to "evening", "saayangalam" to "evening", "maalai" to "evening", "raathiri" to "night", "iravu" to "night",
        ),
        filler = listOf("நான்", "உனக்கு", "உங்களுக்கு", "கொண்டு", "naan", "unakku", "ungalukku", "kondu"),
    )

    /** Kannada in Kannada script and in Roman letters (Kanglish). */
    val KANNADA = LangRules(
        accept = listOf(
            "ತಂದು ಕೊಡುತ್ತೇನೆ", "ತರುತ್ತೇನೆ", "ತರ್ತೀನಿ", "ಕೊಡುತ್ತೇನೆ", "ಕೊಡ್ತೀನಿ", "ಕಳಿಸುತ್ತೇನೆ", "ಕಳಿಸ್ತೀನಿ", "ಮಾಡುತ್ತೇನೆ", "ಮಾಡ್ತೀನಿ",
            "tandu koduttene", "taruttene", "tartini", "tartheeni", "koduttene", "kodtini", "kodtheeni", "kalisuttene", "kalistini",
            "maaduttene", "maadtini", "madtini", "maadtheeni",
        ),
        // First person future: -ತ್ತೇನೆ (formal), -ತೀನಿ (spoken); Roman -ttene, -tini, -theeni.
        acceptEndings = listOf("ತ್ತೇನೆ", "ತೀನಿ", "ttene", "tini", "theeni"),
        reject = listOf(
            "ನೋಡ್ತೀನಿ", "ನೋಡುತ್ತೇನೆ", "ನೋಡೋಣ", "ಬಹುಶಃ", "ಗೊತ್ತಿಲ್ಲ", "ಟ್ರೈ ಮಾಡ್ತೀನಿ", "ಪ್ರಯತ್ನ ಮಾಡ್ತೀನಿ", "ಯೋಚನೆ ಮಾಡ್ತೀನಿ",
            "nodtini", "nodtheeni", "noduttene", "nodona", "bahusha", "gottilla", "try maadtini", "try madtini", "yochane maadtini",
        ),
        timeWords = mapOf(
            "ಇವತ್ತು" to "today", "ಇಂದು" to "today", "ನಾಳೆ" to "tomorrow", "ನಾಡಿದ್ದು" to "day after tomorrow",
            "ಬೆಳಿಗ್ಗೆ" to "morning", "ಬೆಳಗ್ಗೆ" to "morning", "ಮಧ್ಯಾಹ್ನ" to "afternoon", "ಸಂಜೆ" to "evening", "ರಾತ್ರಿ" to "night",
            "ivattu" to "today", "indu" to "today", "naale" to "tomorrow", "naadiddu" to "day after tomorrow",
            "beligge" to "morning", "belagge" to "morning", "madhyahna" to "afternoon", "sanje" to "evening", "raatri" to "night", "ratri" to "night",
        ),
        filler = listOf("ನಾನು", "ನಿನಗೆ", "ನಿಮಗೆ", "ತಂದು", "naanu", "ninage", "nimage", "tandu"),
    )

    fun of(lang: Lang): LangRules? = when (lang) {
        Lang.ENGLISH -> null
        Lang.HINDI -> HINDI
        Lang.TAMIL -> TAMIL
        Lang.KANNADA -> KANNADA
    }

    /** English time words for the [DateParser], from the native or Roman time words in [text]. */
    fun timePhrase(text: String, lang: Lang): String? {
        val rules = of(lang) ?: return null
        return rules.timeWords.entries.sortedByDescending { it.key.length }
            .filter { Text.phraseRegex(it.key).containsMatchIn(text) }
            .map { it.value }.distinct().joinToString(" ").ifEmpty { null }
    }
}
