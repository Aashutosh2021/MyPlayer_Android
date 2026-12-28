package com.myplayer.app.data.lyrics

/**
 * Pure-Kotlin, zero-dependency offline romanizers ported from the modern Studio `LyricsUtils`.
 * Covers Hindi (Devanagari), Punjabi (Gurmukhi), Korean (Hangul), and Cyrillic
 * (Russian, Ukrainian, Serbian, Bulgarian, Belarusian, Kyrgyz, Macedonian).
 *
 * Intentionally has zero Android framework dependencies so it is directly unit-testable on the JVM.
 */
object OfflineRomanizers {

    val DEFAULT_ENABLED_LANGUAGES: Map<String, Boolean> = mapOf(
        "Hindi" to true,
        "Punjabi" to true,
        "Korean" to true,
        "Ukrainian" to true,
        "Russian" to true,
        "Serbian" to true,
        "Bulgarian" to true,
        "Belarusian" to true,
        "Kyrgyz" to true,
        "Macedonian" to true,
    )

    private val WORD_SPLIT_REGEX = Regex("((?<=\\s|[.,!?;])|(?=\\s|[.,!?;]))")
    private val PUNCTUATION_REGEX = Regex("[.,!?;]")

    private val HANGUL_CHO_MAP: Map<String, String> = mapOf(
        "ᄀ" to "g", "ᄁ" to "kk", "ᄂ" to "n", "ᄃ" to "d",
        "ᄄ" to "tt", "ᄅ" to "r", "ᄆ" to "m", "ᄇ" to "b",
        "ᄈ" to "pp", "ᄉ" to "s", "ᄊ" to "ss", "ᄋ" to "",
        "ᄌ" to "j", "ᄍ" to "jj", "ᄎ" to "ch", "ᄏ" to "k",
        "ᄐ" to "t", "ᄑ" to "p", "ᄒ" to "h",
    )

    private val HANGUL_JUNG_MAP: Map<String, String> = mapOf(
        "ᅡ" to "a", "ᅢ" to "ae", "ᅣ" to "ya", "ᅤ" to "yae",
        "ᅥ" to "eo", "ᅦ" to "e", "ᅧ" to "yeo", "ᅨ" to "ye",
        "ᅩ" to "o", "ᅪ" to "wa", "ᅫ" to "wae", "ᅬ" to "oe",
        "ᅭ" to "yo", "ᅮ" to "u", "ᅯ" to "wo", "ᅰ" to "we",
        "ᅱ" to "wi", "ᅲ" to "yu", "ᅳ" to "eu", "ᅴ" to "eui",
        "ᅵ" to "i",
    )

    private val HANGUL_JONG_MAP: Map<String, String> = mapOf(
        "ᆨ" to "k", "ᆨᄋ" to "g", "ᆨᄂ" to "ngn", "ᆨᄅ" to "ngn", "ᆨᄆ" to "ngm", "ᆨᄒ" to "kh",
        "ᆩ" to "kk", "ᆩᄋ" to "kg", "ᆩᄂ" to "ngn", "ᆩᄅ" to "ngn", "ᆩᄆ" to "ngm", "ᆩᄒ" to "kh",
        "ᆪ" to "k", "ᆪᄋ" to "ks", "ᆪᄂ" to "ngn", "ᆪᄅ" to "ngn", "ᆪᄆ" to "ngm", "ᆪᄒ" to "kch",
        "ᆫ" to "n", "ᆫᄅ" to "ll", "ᆬ" to "n", "ᆬᄋ" to "nj", "ᆬᄂ" to "nn", "ᆬᄅ" to "nn",
        "ᆬᄆ" to "nm", "ᆬ\u1112" to "nch", "ᆭ" to "n", "ᆭᄋ" to "nh", "ᆭᄅ" to "nn", "ᆮ" to "t",
        "ᆮᄋ" to "d", "ᆮᄂ" to "nn", "ᆮᄅ" to "nn", "ᆮᄆ" to "nm", "ᆮᄒ" to "th", "ᆯ" to "l",
        "ᆯᄋ" to "r", "ᆯᄂ" to "ll", "ᆯᄅ" to "ll", "ᆰ" to "k", "ᆰᄋ" to "lg", "ᆰᄂ" to "ngn",
        "ᆰᄅ" to "ngn", "ᆰᄆ" to "ngm", "ᆰᄒ" to "lkh", "ᆱ" to "m", "ᆱᄋ" to "lm", "ᆱᄂ" to "mn",
        "ᆱᄅ" to "mn", "ᆱᄆ" to "mm", "ᆱᄒ" to "lmh", "ᆲ" to "p", "ᆲᄋ" to "lb", "ᆲᄂ" to "mn",
        "ᆲᄅ" to "mn", "ᆲᄆ" to "mm", "ᆲᄒ" to "lph", "ᆳ" to "t", "ᆳᄋ" to "ls", "ᆳᄂ" to "nn",
        "ᆳᄅ" to "nn", "ᆳᄆ" to "nm", "ᆳᄒ" to "lsh", "ᆴ" to "t", "ᆴᄋ" to "lt", "ᆴᄂ" to "nn",
        "ᆴᄅ" to "nn", "ᆴᄆ" to "nm", "ᆴᄒ" to "lth", "ᆵ" to "p", "ᆵᄋ" to "lp", "ᆵᄂ" to "mn",
        "ᆵᄅ" to "mn", "ᆵᄆ" to "mm", "ᆵᄒ" to "lph", "ᆶ" to "l", "ᆶᄋ" to "lh", "ᆶᄂ" to "ll",
        "ᆶᄅ" to "ll", "ᆶᄆ" to "lm", "ᆶᄒ" to "lh", "ᆷ" to "m", "ᆷᄅ" to "mn", "ᆸ" to "p",
        "ᆸᄋ" to "b", "ᆸᄂ" to "mn", "ᆸᄅ" to "mn", "ᆸᄆ" to "mm", "ᆸᄒ" to "ph", "ᆹ" to "p",
        "ᆹᄋ" to "ps", "ᆹᄂ" to "mn", "ᆹᄅ" to "mn", "ᆹᄆ" to "mm", "ᆹᄒ" to "psh", "ᆺ" to "t",
        "ᆺᄋ" to "s", "ᆺᄂ" to "nn", "ᆺᄅ" to "nn", "ᆺᄆ" to "nm", "ᆺᄒ" to "sh", "ᆻ" to "t",
        "ᆻᄋ" to "ss", "ᆻᄂ" to "tn", "ᆻᄅ" to "tn", "ᆻᄆ" to "nm", "ᆻᄒ" to "th", "ᆼ" to "ng",
        "ᆽ" to "t", "ᆽᄋ" to "j", "ᆽᄂ" to "nn", "ᆽᄅ" to "nn", "ᆽᄆ" to "nm", "ᆽᄒ" to "ch",
        "ᆾ" to "t", "ᆾᄋ" to "ch", "ᆾᄂ" to "nn", "ᆾᄅ" to "nn", "ᆾᄆ" to "nm", "ᆾᄒ" to "ch",
        "ᆿ" to "k", "ᆿᄋ" to "k", "ᆿᄂ" to "ngn", "ᆿᄅ" to "ngn", "ᆿᄆ" to "ngm", "ᆿᄒ" to "kh",
        "ᇀ" to "t", "ᇀᄋ" to "t", "ᇀᄂ" to "nn", "ᇀᄅ" to "nn", "ᇀᄆ" to "nm", "ᇀᄒ" to "th",
        "ᇁ" to "p", "ᇁᄋ" to "p", "ᇁᄂ" to "mn", "ᇁᄅ" to "mn", "ᇁᄆ" to "mm", "ᇁᄒ" to "ph",
        "ᇂ" to "t", "ᇂᄋ" to "h", "ᇂᄂ" to "nn", "ᇂᄅ" to "nn", "ᇂᄆ" to "mm", "ᇂᄒ" to "t",
        "ᇂᄀ" to "k",
    )

    private val DEVANAGARI_ROMAJI_MAP: Map<String, String> = mapOf(
        "अ" to "a", "आ" to "aa", "इ" to "i", "ई" to "ee", "उ" to "u", "ऊ" to "oo",
        "ऋ" to "ri", "ए" to "e", "ऐ" to "ai", "ओ" to "o", "औ" to "au",
        "क" to "k", "ख" to "kh", "ग" to "g", "घ" to "gh", "ङ" to "ng",
        "च" to "ch", "छ" to "chh", "ज" to "j", "झ" to "jh", "ञ" to "ny",
        "ट" to "t", "ठ" to "th", "ड" to "d", "ढ" to "dh", "ण" to "n",
        "त" to "t", "थ" to "th", "द" to "d", "ध" to "dh", "न" to "n",
        "प" to "p", "फ" to "ph", "ब" to "b", "भ" to "bh", "म" to "m",
        "य" to "y", "र" to "r", "ल" to "l", "व" to "v",
        "श" to "sh", "ष" to "sh", "स" to "s", "ह" to "h",
        "क्ष" to "ksh", "त्र" to "tr", "ज्ञ" to "gy", "श्र" to "shr",
        "ा" to "aa", "ि" to "i", "ी" to "ee", "ु" to "u", "ू" to "oo",
        "ृ" to "ri", "े" to "e", "ै" to "ai", "ो" to "o", "ौ" to "au",
        "ं" to "n", "ः" to "h", "ँ" to "n", "़" to "", "्" to "",
        "०" to "0", "१" to "1", "२" to "2", "३" to "3", "४" to "4",
        "५" to "5", "६" to "6", "७" to "7", "८" to "8", "९" to "9",
        "ॐ" to "Om", "ऽ" to "",
        "क़" to "q", "ख़" to "kh", "ग़" to "g", "ज़" to "z", "ड़" to "r", "ढ़" to "rh", "फ़" to "f", "य़" to "y",
        // Decomposed characters with Nukta
        "क\u093C" to "q", "ख\u093C" to "kh", "ग\u093C" to "g", "ज\u093C" to "z",
        "ड\u093C" to "r", "ढ\u093C" to "rh", "फ\u093C" to "f", "य\u093C" to "y",
    )

    private val GURMUKHI_ROMAJI_MAP: Map<String, String> = mapOf(
        "ੳ" to "o", "ਅ" to "a", "ੲ" to "e", "ਸ" to "s", "ਹ" to "h",
        "ਕ" to "k", "ਖ" to "kh", "ਗ" to "g", "ਘ" to "gh", "ਙ" to "ng",
        "ਚ" to "ch", "ਛ" to "chh", "ਜ" to "j", "ਝ" to "jh", "ਞ" to "ny",
        "ਟ" to "t", "ਠ" to "th", "ਡ" to "d", "ਢ" to "dh", "ਣ" to "n",
        "ਤ" to "t", "ਥ" to "th", "ਦ" to "d", "ਧ" to "dh", "ਨ" to "n",
        "ਪ" to "p", "ਫ" to "ph", "ਬ" to "b", "ਭ" to "bh", "ਮ" to "m",
        "ਯ" to "y", "ਰ" to "r", "ਲ" to "l", "ਵ" to "v", "ੜ" to "r",
        "ਸ਼" to "sh", "ਖ਼" to "kh", "ਗ਼" to "g", "ਜ਼" to "z", "ਫ਼" to "f", "ਲ਼" to "l",
        "ਾ" to "aa", "ਿ" to "i", "ੀ" to "ee", "ੁ" to "u", "ੂ" to "oo",
        "ੇ" to "e", "ੈ" to "ai", "ੋ" to "o", "ੌ" to "au",
        "ੰ" to "n", "ਂ" to "n", "ੱ" to "", "੍" to "", "਼" to "",
        "ੴ" to "Ek Onkar",
        "੦" to "0", "੧" to "1", "੨" to "2", "੩" to "3", "੪" to "4",
        "੫" to "5", "੬" to "6", "੭" to "7", "੮" to "8", "੯" to "9",
    )

    private val GENERAL_CYRILLIC_ROMAJI_MAP: Map<String, String> = mapOf(
        "А" to "A", "Б" to "B", "В" to "V", "Г" to "G", "Ґ" to "G", "Д" to "D",
        "Ѓ" to "Ǵ", "Ђ" to "Đ", "Е" to "E", "Ё" to "Yo", "Є" to "Ye", "Ж" to "Zh",
        "З" to "Z", "Ѕ" to "Dz", "И" to "I", "І" to "I", "Ї" to "Yi", "Й" to "Y",
        "Ј" to "Y", "К" to "K", "Л" to "L", "Љ" to "Ly", "М" to "M", "Н" to "N",
        "Њ" to "Ny", "О" to "O", "П" to "P", "Р" to "R", "С" to "S", "Т" to "T",
        "Ћ" to "Ć", "У" to "U", "Ў" to "Ŭ", "Ф" to "F", "Х" to "Kh", "Ц" to "Ts",
        "Ч" to "Ch", "Џ" to "Dž", "Ш" to "Sh", "Щ" to "Shch", "Ъ" to "ʺ", "Ы" to "Y",
        "Ь" to "ʹ", "Э" to "E", "Ю" to "Yu", "Я" to "Ya",
        "Ѡ" to "O", "Ѣ" to "Ya", "Ѥ" to "Ye", "Ѧ" to "Ya", "Ѩ" to "Ya",
        "Ѫ" to "U", "Ѭ" to "Yu", "Ѯ" to "Ks", "Ѱ" to "Ps", "Ѳ" to "F",
        "Ѵ" to "I", "Ѷ" to "I", "Ғ" to "Gh", "Ҕ" to "G", "Җ" to "Zh",
        "Ҙ" to "Dz", "Қ" to "Q", "Ҝ" to "K", "Ҟ" to "K", "Ҡ" to "K",
        "Ң" to "Ng", "Ҥ" to "Ng", "Ҧ" to "P", "Ҩ" to "O", "Ҫ" to "S",
        "Ҭ" to "T", "Ү" to "U", "Ұ" to "U", "Ҳ" to "Kh", "Ҵ" to "Ts",
        "Ҷ" to "Ch", "Ҹ" to "Ch", "Һ" to "H", "Ҽ" to "Ch", "Ҿ" to "Ch",
        "Ќ" to "Ḱ", "Ө" to "Ö",

        "а" to "a", "б" to "b", "в" to "v", "г" to "g", "ґ" to "g", "д" to "d",
        "ѓ" to "ǵ", "ђ" to "đ", "е" to "e", "ё" to "yo", "є" to "ye", "ж" to "zh",
        "з" to "z", "ѕ" to "dz", "и" to "i", "і" to "i", "ї" to "yi", "й" to "y",
        "ј" to "y", "к" to "k", "л" to "l", "љ" to "ly", "м" to "m", "н" to "n",
        "њ" to "ny", "о" to "o", "п" to "p", "р" to "r", "с" to "s", "т" to "t",
        "ћ" to "ć", "у" to "u", "ў" to "ŭ", "ф" to "f", "х" to "kh", "ц" to "ts",
        "ч" to "ch", "џ" to "dž", "ш" to "sh", "щ" to "shch", "ъ" to "ʺ", "ы" to "y",
        "ь" to "ʹ", "э" to "e", "ю" to "yu", "я" to "ya",
        "ѡ" to "o", "ѣ" to "ya", "ѥ" to "ye", "ѧ" to "ya", "ѩ" to "ya",
        "ѫ" to "u", "ѭ" to "yu", "ѯ" to "ks", "ѱ" to "ps", "ѳ" to "f",
        "ѵ" to "i", "ѷ" to "i", "ғ" to "gh", "ҕ" to "g", "җ" to "zh",
        "ҙ" to "dz", "қ" to "q", "ҝ" to "k", "ҟ" to "k", "ҡ" to "k",
        "ң" to "ng", "ҥ" to "ng", "ҧ" to "p", "ҩ" to "o", "ҫ" to "s",
        "ҭ" to "t", "ү" to "u", "ұ" to "u", "ҳ" to "kh", "ҵ" to "ts",
        "ҷ" to "ch", "ҹ" to "ch", "һ" to "h", "ҽ" to "ch", "ҿ" to "ch",
        "ќ" to "ḱ", "ө" to "ö",
    )

    private val RUSSIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "ого" to "ovo", "Ого" to "Ovo", "его" to "evo", "Его" to "Evo",
    )

    private val UKRAINIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "Г" to "H", "г" to "h",
        "Ґ" to "G", "ґ" to "g",
        "Є" to "Ye", "є" to "ye",
        "І" to "I", "і" to "i",
        "Ї" to "Yi", "ї" to "yi",
    )

    private val SERBIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "Ж" to "Ž", "Љ" to "Lj", "Њ" to "Nj", "Ц" to "C", "Ч" to "Č",
        "Џ" to "Dž", "Ш" to "Š", "Х" to "H",
        "ж" to "ž", "љ" to "lj", "њ" to "nj", "ц" to "c", "ч" to "č",
        "џ" to "dž", "ш" to "š", "х" to "h",
    )

    private val BULGARIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "Ж" to "Zh", "Ц" to "Ts", "Ч" to "Ch", "Ш" to "Sh", "Щ" to "Sht",
        "Ъ" to "A", "Ь" to "Y", "Ю" to "Yu", "Я" to "Ya",
        "ж" to "zh", "ц" to "ts", "ч" to "ch", "ш" to "sh", "щ" to "sht",
        "ъ" to "a", "ь" to "y", "ю" to "yu", "я" to "ya",
    )

    private val BELARUSIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "Г" to "H", "г" to "h", "Ў" to "W", "ў" to "w",
    )

    private val KYRGYZ_ROMAJI_MAP: Map<String, String> = mapOf(
        "Ү" to "Ü", "ү" to "ü", "Ы" to "Y", "ы" to "y",
    )

    private val MACEDONIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "Ѓ" to "Gj", "Ѕ" to "Dz", "И" to "I", "Ј" to "J", "Љ" to "Lj",
        "Њ" to "Nj", "Ќ" to "Kj", "Џ" to "Dž", "Ч" to "Č", "Ш" to "Sh",
        "Ж" to "Zh", "Ц" to "C", "Х" to "H",
        "ѓ" to "gj", "ѕ" to "dz", "и" to "i", "ј" to "j", "љ" to "lj",
        "њ" to "nj", "ќ" to "kj", "џ" to "dž", "ч" to "č", "ш" to "sh",
        "ж" to "zh", "ц" to "c", "х" to "h",
    )

    private val RUSSIAN_CYRILLIC_LETTERS = setOf(
        "А", "Б", "В", "Г", "Д", "Е", "Ё", "Ж", "З", "И", "Й", "К", "Л", "М", "Н",
        "О", "П", "Р", "С", "Т", "У", "Ф", "Х", "Ц", "Ч", "Ш", "Щ", "Ъ", "Ы", "Ь",
        "Э", "Ю", "Я",
        "а", "б", "в", "г", "д", "е", "ё", "ж", "з", "и", "й", "к", "л", "м", "н",
        "о", "п", "р", "с", "т", "у", "ф", "х", "ц", "ч", "ш", "щ", "ъ", "ы", "ь",
        "э", "ю", "я",
    )

    private val UKRAINIAN_CYRILLIC_LETTERS = setOf(
        "А", "Б", "В", "Г", "Ґ", "Д", "Е", "Є", "Ж", "З", "И", "І", "Ї", "Й",
        "К", "Л", "М", "Н", "О", "П", "Р", "С", "Т", "У", "Ф", "Х", "Ц", "Ч",
        "Ш", "Щ", "Ь", "Ю", "Я",
        "а", "б", "в", "г", "ґ", "д", "е", "є", "ж", "з", "и", "і", "ї", "й",
        "к", "л", "м", "н", "о", "п", "р", "с", "т", "у", "ф", "х", "ц", "ч",
        "ш", "щ", "ь", "ю", "я",
    )

    private val SERBIAN_CYRILLIC_LETTERS = setOf(
        "А", "Б", "В", "Г", "Д", "Ђ", "Е", "Ж", "З", "И", "Ј", "К", "Л", "Љ", "М",
        "Н", "Њ", "О", "П", "Р", "С", "Т", "Ћ", "У", "Ф", "Х", "Ц", "Ч", "Џ", "Ш",
        "а", "б", "в", "г", "д", "ђ", "е", "ж", "з", "и", "ј", "к", "л", "љ", "м",
        "н", "њ", "о", "п", "р", "с", "т", "ћ", "у", "ф", "х", "ц", "ч", "џ", "ш",
    )

    private val BULGARIAN_CYRILLIC_LETTERS = setOf(
        "А", "Б", "В", "Г", "Д", "Е", "Ж", "З", "И", "Й", "К", "Л", "М",
        "Н", "О", "П", "Р", "С", "Т", "У", "Ф", "Х", "Ц", "Ч", "Ш", "Щ",
        "Ъ", "Ь", "Ю", "Я",
        "а", "б", "в", "г", "д", "е", "ж", "з", "и", "й", "к", "л", "м",
        "н", "о", "п", "р", "с", "т", "у", "ф", "х", "ц", "ч", "ш", "щ",
        "ъ", "ь", "ю", "я",
    )

    private val BELARUSIAN_CYRILLIC_LETTERS = setOf(
        "А", "Б", "В", "Г", "Д", "Е", "Ё", "Ж", "З", "І", "Й", "К", "Л", "М", "Н",
        "О", "П", "Р", "С", "Т", "У", "Ў", "Ф", "Х", "Ц", "Ч", "Ш", "Ь", "Ю", "Я",
        "Ы", "Э",
        "а", "б", "в", "г", "д", "е", "ё", "ж", "з", "і", "й", "к", "л", "м", "н",
        "о", "п", "р", "с", "т", "у", "ў", "ф", "х", "ц", "ч", "ш", "ь", "ю", "я",
        "ы", "э",
    )

    private val KYRGYZ_CYRILLIC_LETTERS = setOf(
        "А", "Б", "В", "Г", "Д", "Е", "Ё", "Ж", "З", "И", "Й", "К", "Л", "М", "Н",
        "Ң", "О", "Ө", "П", "Р", "С", "Т", "У", "Ү", "Ф", "Х", "Ц", "Ч", "Ш", "Щ",
        "Ъ", "Ы", "Ь", "Э", "Ю", "Я",
        "а", "б", "в", "г", "д", "е", "ё", "ж", "з", "и", "й", "к", "л", "м", "н",
        "ң", "о", "ө", "п", "р", "с", "т", "у", "ү", "ф", "х", "ц", "ч", "ш", "щ",
        "ъ", "ы", "ь", "э", "ю", "я",
    )

    private val MACEDONIAN_CYRILLIC_LETTERS = setOf(
        "А", "Б", "В", "Г", "Д", "Ѓ", "Е", "Ж", "З", "Ѕ", "И", "Ј", "К", "Л",
        "Љ", "М", "Н", "Њ", "О", "П", "Р", "С", "Т", "Ќ", "У", "Ф", "Х",
        "Ц", "Ч", "Џ", "Ш",
        "а", "б", "в", "г", "д", "ѓ", "е", "ж", "з", "ѕ", "и", "ј", "к", "л",
        "љ", "м", "н", "њ", "о", "п", "р", "с", "т", "ќ", "у", "ф", "х",
        "ц", "ч", "џ", "ш",
    )

    private val UKRAINIAN_SPECIFIC_LETTERS = setOf("Ґ", "ґ", "Є", "є", "І", "і", "Ї", "ї")
    private val SERBIAN_SPECIFIC_LETTERS = setOf("Ђ", "ђ", "Ј", "ј", "Љ", "љ", "Њ", "њ", "Ћ", "ћ", "Џ", "џ")
    private val BELARUSIAN_SPECIFIC_LETTERS = setOf("Ў", "ў", "І", "і")
    private val KYRGYZ_SPECIFIC_LETTERS = setOf("Ң", "ң", "Ө", "ө", "Ү", "ү")
    private val MACEDONIAN_SPECIFIC_LETTERS = setOf("Ѓ", "ѓ", "Ѕ", "ѕ", "Ќ", "ќ")

    private const val CYRILLIC_VOWELS = "АаЕеЄєИиІіЇїОоУуЮюЯяЫыЭэ"

    fun isHindi(text: String): Boolean = text.any { it in '\u0900'..'\u097F' }

    fun isPunjabi(text: String): Boolean = text.any { it in '\u0A00'..'\u0A7F' }

    fun isKorean(text: String): Boolean = text.any { it in '\uAC00'..'\uD7A3' }

    fun isCyrillic(text: String): Boolean = text.any { it.isCyrillicChar() }

    fun isRussian(text: String): Boolean = matchesCyrillicAlphabet(text, RUSSIAN_CYRILLIC_LETTERS)

    fun isUkrainian(text: String): Boolean =
        matchesCyrillicAlphabet(text, UKRAINIAN_CYRILLIC_LETTERS, UKRAINIAN_SPECIFIC_LETTERS)

    fun isSerbian(text: String): Boolean =
        matchesCyrillicAlphabet(text, SERBIAN_CYRILLIC_LETTERS, SERBIAN_SPECIFIC_LETTERS)

    fun isBulgarian(text: String): Boolean = matchesCyrillicAlphabet(text, BULGARIAN_CYRILLIC_LETTERS)

    fun isBelarusian(text: String): Boolean =
        matchesCyrillicAlphabet(text, BELARUSIAN_CYRILLIC_LETTERS, BELARUSIAN_SPECIFIC_LETTERS)

    fun isKyrgyz(text: String): Boolean =
        matchesCyrillicAlphabet(text, KYRGYZ_CYRILLIC_LETTERS, KYRGYZ_SPECIFIC_LETTERS)

    fun isMacedonian(text: String): Boolean =
        matchesCyrillicAlphabet(text, MACEDONIAN_CYRILLIC_LETTERS, MACEDONIAN_SPECIFIC_LETTERS)

    fun romanizeHindi(text: String): String {
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            var consumed = false
            // Check 3-character conjuncts (e.g. क्ष, त्र, ज्ञ, श्र)
            if (i + 2 < text.length) {
                val threeChar = text.substring(i, i + 3)
                val mappedThree = DEVANAGARI_ROMAJI_MAP[threeChar]
                if (mappedThree != null) {
                    sb.append(mappedThree)
                    i += 3
                    consumed = true
                }
            }
            // Check 2-character sequences (e.g. char + nukta)
            if (!consumed && i + 1 < text.length) {
                val twoChar = text.substring(i, i + 2)
                val mappedTwo = DEVANAGARI_ROMAJI_MAP[twoChar]
                if (mappedTwo != null) {
                    sb.append(mappedTwo)
                    i += 2
                    consumed = true
                }
            }
            if (!consumed) {
                val charStr = text[i].toString()
                sb.append(DEVANAGARI_ROMAJI_MAP[charStr] ?: charStr)
                i += 1
            }
        }
        return sb.toString()
    }

    fun romanizePunjabi(text: String): String {
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val char = text[i]
            var consumed = false

            // Adhak (gemination marker) doubles the initial letter of the next consonant
            if (char == '\u0A71') {
                if (i + 1 < text.length) {
                    val nextMapped = GURMUKHI_ROMAJI_MAP[text[i + 1].toString()]
                    if (!nextMapped.isNullOrEmpty()) {
                        sb.append(nextMapped[0])
                    }
                }
                i++
                continue
            }

            if (i + 1 < text.length) {
                val twoChar = text.substring(i, i + 2)
                val mappedTwo = GURMUKHI_ROMAJI_MAP[twoChar]
                if (mappedTwo != null) {
                    sb.append(mappedTwo)
                    i += 2
                    consumed = true
                }
            }

            if (!consumed) {
                val str = char.toString()
                sb.append(GURMUKHI_ROMAJI_MAP[str] ?: str)
                i++
            }
        }
        return sb.toString()
    }

    fun romanizeKorean(text: String): String {
        val romajaBuilder = StringBuilder(text.length * 2)
        var prevFinal: String? = null

        for (char in text) {
            if (char in '\uAC00'..'\uD7A3') {
                val syllableIndex = char.code - 0xAC00
                val choIndex = syllableIndex / (21 * 28)
                val jungIndex = (syllableIndex % (21 * 28)) / 28
                val jongIndex = syllableIndex % 28

                val choChar = (0x1100 + choIndex).toChar().toString()
                val jungChar = (0x1161 + jungIndex).toChar().toString()
                val jongChar = if (jongIndex == 0) null else (0x11A7 + jongIndex).toChar().toString()

                if (prevFinal != null) {
                    val contextKey = prevFinal + choChar
                    val jong = HANGUL_JONG_MAP[contextKey] ?: HANGUL_JONG_MAP[prevFinal] ?: prevFinal
                    romajaBuilder.append(jong)
                }

                romajaBuilder.append(HANGUL_CHO_MAP[choChar] ?: choChar)
                romajaBuilder.append(HANGUL_JUNG_MAP[jungChar] ?: jungChar)
                prevFinal = jongChar
            } else {
                if (prevFinal != null) {
                    romajaBuilder.append(HANGUL_JONG_MAP[prevFinal] ?: prevFinal)
                    prevFinal = null
                }
                romajaBuilder.append(char)
            }
        }

        if (prevFinal != null) {
            romajaBuilder.append(HANGUL_JONG_MAP[prevFinal] ?: prevFinal)
        }

        return romajaBuilder.toString()
    }

    fun romanizeCyrillic(text: String, language: String? = null): String? {
        if (text.isEmpty()) return null

        val cyrillicChars = text.filter { it.isCyrillicChar() }
        if (cyrillicChars.isEmpty() ||
            (cyrillicChars.length == 1 && (cyrillicChars[0] == 'е' || cyrillicChars[0] == 'Е'))
        ) {
            return null
        }

        return when (language) {
            "Russian" -> romanizeRussianInternal(text)
            "Ukrainian" -> romanizeUkrainianInternal(text)
            "Serbian" -> romanizeSimpleCyrillic(text, SERBIAN_ROMAJI_MAP)
            "Bulgarian" -> romanizeSimpleCyrillic(text, BULGARIAN_ROMAJI_MAP)
            "Belarusian" -> romanizeBelarusianInternal(text)
            "Kyrgyz" -> romanizeSimpleCyrillic(text, KYRGYZ_ROMAJI_MAP)
            "Macedonian" -> romanizeSimpleCyrillic(text, MACEDONIAN_ROMAJI_MAP)
            else -> when {
                isRussian(text) -> romanizeRussianInternal(text)
                isUkrainian(text) -> romanizeUkrainianInternal(text)
                isSerbian(text) -> romanizeSimpleCyrillic(text, SERBIAN_ROMAJI_MAP)
                isBulgarian(text) -> romanizeSimpleCyrillic(text, BULGARIAN_ROMAJI_MAP)
                isBelarusian(text) -> romanizeBelarusianInternal(text)
                isKyrgyz(text) -> romanizeSimpleCyrillic(text, KYRGYZ_ROMAJI_MAP)
                isMacedonian(text) -> romanizeSimpleCyrillic(text, MACEDONIAN_ROMAJI_MAP)
                else -> null
            }
        }
    }

    /**
     * Detects the script of [text] among the languages enabled in [enabledLanguages] and returns
     * its romanized form, or `null` if no enabled script matches or romanization made no change.
     */
    fun detectAndRomanize(
        text: String,
        enabledLanguages: Map<String, Boolean> = DEFAULT_ENABLED_LANGUAGES,
    ): String? {
        if (text.isBlank()) return null
        val romanized = romanizeWithDetection(detectionText = text, targetLine = text, enabledLanguages = enabledLanguages)
        return romanized?.takeIf { it.trim() != text.trim() }
    }

    /**
     * Romanizes multi-line text line by line. When [byLine] is `false`, script/Cyrillic language
     * detection runs once on the full [text] before transliterating each line.
     */
    fun romanizeMultiline(
        text: String,
        enabledLanguages: Map<String, Boolean> = DEFAULT_ENABLED_LANGUAGES,
        byLine: Boolean = true,
    ): String {
        if (text.isEmpty()) return text
        return text.lines().joinToString("\n") { line ->
            if (line.isBlank()) {
                line
            } else {
                val detectionText = if (byLine) line else text
                romanizeWithDetection(detectionText, line, enabledLanguages)
                    ?.takeIf { it.trim() != line.trim() }
                    ?: line
            }
        }
    }

    private fun romanizeWithDetection(
        detectionText: String,
        targetLine: String,
        enabledLanguages: Map<String, Boolean>,
    ): String? = when {
        enabledLanguages.isEnabled("Korean") && isKorean(detectionText) -> romanizeKorean(targetLine)
        enabledLanguages.isEnabled("Punjabi") && isPunjabi(detectionText) -> romanizePunjabi(targetLine)
        enabledLanguages.isEnabled("Hindi") && isHindi(detectionText) -> romanizeHindi(targetLine)
        enabledLanguages.isEnabled("Russian") && isRussian(detectionText) -> romanizeCyrillic(targetLine, "Russian")
        enabledLanguages.isEnabled("Ukrainian") && isUkrainian(detectionText) -> romanizeCyrillic(targetLine, "Ukrainian")
        enabledLanguages.isEnabled("Serbian") && isSerbian(detectionText) -> romanizeCyrillic(targetLine, "Serbian")
        enabledLanguages.isEnabled("Bulgarian") && isBulgarian(detectionText) -> romanizeCyrillic(targetLine, "Bulgarian")
        enabledLanguages.isEnabled("Belarusian") && isBelarusian(detectionText) -> romanizeCyrillic(targetLine, "Belarusian")
        enabledLanguages.isEnabled("Kyrgyz") && isKyrgyz(detectionText) -> romanizeCyrillic(targetLine, "Kyrgyz")
        enabledLanguages.isEnabled("Macedonian") && isMacedonian(detectionText) -> romanizeCyrillic(targetLine, "Macedonian")
        else -> null
    }

    private fun Map<String, Boolean>.isEnabled(language: String): Boolean {
        this[language]?.let { return it }
        return entries.firstOrNull { it.key.equals(language, ignoreCase = true) }?.value ?: false
    }

    private fun Char.isCyrillicChar(): Boolean = this in '\u0400'..'\u04FF'

    private fun matchesCyrillicAlphabet(
        text: String,
        alphabet: Set<String>,
        specific: Set<String> = emptySet(),
    ): Boolean {
        val hasTargetLetter = text.any { ch ->
            val s = ch.toString()
            alphabet.contains(s) || specific.contains(s)
        }
        if (!hasTargetLetter) return false
        return text.all { ch ->
            val s = ch.toString()
            !ch.isCyrillicChar() || alphabet.contains(s) || specific.contains(s)
        }
    }

    private fun romanizeRussianInternal(text: String): String {
        val builder = StringBuilder(text.length)
        val tokens = text.split(WORD_SPLIT_REGEX).filter { it.isNotEmpty() }
        for (word in tokens) {
            if (PUNCTUATION_REGEX.matches(word) || word.isBlank()) {
                builder.append(word)
                continue
            }
            var charIndex = 0
            while (charIndex < word.length) {
                var consumed = false
                if (charIndex + 2 < word.length) {
                    val threeChar = word.substring(charIndex, charIndex + 3)
                    val mappedThree = RUSSIAN_ROMAJI_MAP[threeChar]
                    if (mappedThree != null) {
                        builder.append(mappedThree)
                        charIndex += 3
                        consumed = true
                    }
                }
                if (!consumed) {
                    val charStr = word[charIndex].toString()
                    if ((charStr == "е" || charStr == "Е") &&
                        (charIndex == 0 || word[charIndex - 1].isWhitespace())
                    ) {
                        builder.append(if (charStr == "е") "ye" else "Ye")
                    } else {
                        builder.append(GENERAL_CYRILLIC_ROMAJI_MAP[charStr] ?: charStr)
                    }
                    charIndex += 1
                }
            }
        }
        return builder.toString()
    }

    private fun romanizeUkrainianInternal(text: String): String {
        val builder = StringBuilder(text.length)
        val tokens = text.split(WORD_SPLIT_REGEX).filter { it.isNotEmpty() }
        for (word in tokens) {
            if (PUNCTUATION_REGEX.matches(word) || word.isBlank()) {
                builder.append(word)
                continue
            }
            var charIndex = 0
            while (charIndex < word.length) {
                val charStr = word[charIndex].toString()
                val afterConsonant = charIndex > 0 &&
                    word[charIndex - 1].isLetter() &&
                    !CYRILLIC_VOWELS.contains(word[charIndex - 1])
                val mapped = if (afterConsonant) {
                    when (charStr) {
                        "Ю" -> "Iu"
                        "ю" -> "iu"
                        "Я" -> "Ia"
                        "я" -> "ia"
                        else -> null
                    }
                } else {
                    null
                }
                builder.append(
                    mapped ?: UKRAINIAN_ROMAJI_MAP[charStr] ?: GENERAL_CYRILLIC_ROMAJI_MAP[charStr] ?: charStr,
                )
                charIndex++
            }
        }
        return builder.toString()
    }

    private fun romanizeBelarusianInternal(text: String): String {
        val builder = StringBuilder(text.length)
        val tokens = text.split(WORD_SPLIT_REGEX).filter { it.isNotEmpty() }
        for (word in tokens) {
            if (PUNCTUATION_REGEX.matches(word) || word.isBlank()) {
                builder.append(word)
                continue
            }
            var charIndex = 0
            while (charIndex < word.length) {
                val charStr = word[charIndex].toString()
                if ((charStr == "е" || charStr == "Е") &&
                    (charIndex == 0 || word[charIndex - 1].isWhitespace())
                ) {
                    builder.append(if (charStr == "е") "ye" else "Ye")
                } else {
                    builder.append(BELARUSIAN_ROMAJI_MAP[charStr] ?: GENERAL_CYRILLIC_ROMAJI_MAP[charStr] ?: charStr)
                }
                charIndex += 1
            }
        }
        return builder.toString()
    }

    private fun romanizeSimpleCyrillic(text: String, languageMap: Map<String, String>): String {
        val builder = StringBuilder(text.length)
        val tokens = text.split(WORD_SPLIT_REGEX).filter { it.isNotEmpty() }
        for (word in tokens) {
            if (PUNCTUATION_REGEX.matches(word) || word.isBlank()) {
                builder.append(word)
                continue
            }
            for (ch in word) {
                val charStr = ch.toString()
                builder.append(languageMap[charStr] ?: GENERAL_CYRILLIC_ROMAJI_MAP[charStr] ?: charStr)
            }
        }
        return builder.toString()
    }
}
