package com.artisha.vpn.core

import java.util.Locale

/** Country/city shown next to a server; [cityRu] is null for city-states. */
data class ServerLocation(
    val countryCode: String,
    val countryNameRu: String,
    val cityRu: String? = null,
) {
    val label: String
        get() = if (cityRu.isNullOrBlank()) countryNameRu else "$countryNameRu · $cityRu"
}

/**
 * Detects a server's country from its profile name (Russian/English names and city names, flag emoji)
 * or hostname (country-code subdomain/TLD, including Artisha Connect's known Stockholm host).
 * No network request is needed; unknown locations simply return null and the UI falls back to the
 * protocol tile / hostname.
 */
object ServerLocations {
    private data class City(val nameRu: String, val aliases: List<String>)
    private data class Country(
        val code: String,
        val nameRu: String,
        val defaultCity: String?,
        val aliases: List<String>,
        val cities: List<City> = emptyList(),
    )

    private val COUNTRIES = listOf(
        Country("SE", "Швеция", "Стокгольм", listOf("швец", "swed"), listOf(
            City("Стокгольм", listOf("стокгольм", "stockholm")),
            City("Гётеборг", listOf("гетеборг", "gothenburg")),
            City("Мальмё", listOf("мальме", "malmo")),
        )),
        Country("FI", "Финляндия", "Хельсинки", listOf("финлянд", "suomi", "finland", "finnish"), listOf(
            City("Хельсинки", listOf("хельсинк", "helsinki")),
            City("Тампере", listOf("тампере", "tampere")),
            City("Турку", listOf("турку", "turku")),
        )),
        Country("DE", "Германия", "Франкфурт", listOf("герман", "deutsch", "german", "germany"), listOf(
            City("Франкфурт", listOf("франкфурт", "frankfurt")),
            City("Берлин", listOf("берлин", "berlin")),
            City("Мюнхен", listOf("мюнхен", "munich", "münchen")),
            City("Нюрнберг", listOf("нюрнберг", "nuremberg")),
            City("Дюссельдорф", listOf("дюссельдорф", "dusseldorf", "düsseldorf")),
        )),
        Country("NL", "Нидерланды", "Амстердам", listOf("нидерланд", "голланд", "netherland", "holland", "dutch"), listOf(
            City("Амстердам", listOf("амстердам", "amsterdam")),
            City("Роттердам", listOf("роттердам", "rotterdam")),
        )),
        Country("FR", "Франция", "Париж", listOf("франц", "france", "french"), listOf(
            City("Париж", listOf("париж", "paris")),
            City("Марсель", listOf("марсель", "marseille")),
            City("Лион", listOf("лион", "lyon")),
        )),
        Country("GB", "Великобритания", "Лондон", listOf("великобритан", "англи", "британи", "united kingdom", "great britain", "england", "britain", "british", "london"), listOf(
            City("Лондон", listOf("лондон", "london")),
            City("Манчестер", listOf("манчестер", "manchester")),
        )),
        Country("US", "США", "Нью-Йорк", listOf("сша", "америк", "united states", "usa"), listOf(
            City("Нью-Йорк", listOf("нью йорк", "new york")),
            City("Лос-Анджелес", listOf("лос анджелес", "los angeles")),
            City("Майами", listOf("майами", "miami")),
            City("Чикаго", listOf("чикаго", "chicago")),
            City("Даллас", listOf("даллас", "dallas")),
            City("Сиэтл", listOf("сиэтл", "seattle")),
            City("Вашингтон", listOf("вашингтон", "washington")),
            City("Атланта", listOf("атланта", "atlanta")),
            City("Лас-Вегас", listOf("лас вегас", "las vegas")),
        )),
        Country("CA", "Канада", "Торонто", listOf("канад", "canada"), listOf(
            City("Торонто", listOf("торонто", "toronto")),
            City("Ванкувер", listOf("ванкувер", "vancouver")),
            City("Монреаль", listOf("монреаль", "montreal")),
        )),
        Country("TR", "Турция", "Стамбул", listOf("турц", "turkiye", "turkey", "turkish"), listOf(
            City("Стамбул", listOf("стамбул", "istanbul")),
            City("Анкара", listOf("анкара", "ankara")),
            City("Анталья", listOf("анталья", "antalya")),
        )),
        Country("PL", "Польша", "Варшава", listOf("польш", "полон", "poland", "polish"), listOf(
            City("Варшава", listOf("варшава", "warsaw")),
            City("Краков", listOf("краков", "krakow", "cracow")),
        )),
        Country("EE", "Эстония", "Таллин", listOf("эстон", "эстони", "estonia"), listOf(
            City("Таллин", listOf("таллин", "таллинн", "tallinn")),
            City("Тарту", listOf("тарту", "tartu")),
        )),
        Country("LV", "Латвия", "Рига", listOf("латви", "latvia"), listOf(City("Рига", listOf("рига", "riga")))),
        Country("LT", "Литва", "Вильнюс", listOf("литв", "lithuania"), listOf(
            City("Вильнюс", listOf("вильнюс", "vilnius")),
            City("Каунас", listOf("каунас", "kaunas")),
        )),
        Country("CH", "Швейцария", "Цюрих", listOf("швейцар", "switzerland", "swiss"), listOf(
            City("Цюрих", listOf("цюрих", "zurich", "zürich")),
            City("Женева", listOf("женева", "geneva", "genève")),
        )),
        Country("AT", "Австрия", "Вена", listOf("австри", "austria"), listOf(City("Вена", listOf("вена", "vienna", "wien")))),
        Country("CZ", "Чехия", "Прага", listOf("чехи", "чешск", "czech"), listOf(
            City("Прага", listOf("прага", "prague", "praha")),
        )),
        Country("RO", "Румыния", "Бухарест", listOf("румын", "romania"), listOf(City("Бухарест", listOf("бухарест", "bucharest")))),
        Country("BG", "Болгария", "София", listOf("болгар", "bulgaria"), listOf(
            City("София", listOf("софия", "sofia")),
            City("Варна", listOf("варна", "varna")),
        )),
        Country("ES", "Испания", "Мадрид", listOf("испани", "spain", "spanish"), listOf(
            City("Мадрид", listOf("мадрид", "madrid")),
            City("Барселона", listOf("барселона", "barcelona")),
        )),
        Country("IT", "Италия", "Милан", listOf("итали", "italy", "italian"), listOf(
            City("Милан", listOf("милан", "milan", "milano")),
            City("Рим", listOf("рим", "rome", "roma")),
        )),
        Country("NO", "Норвегия", "Осло", listOf("норвег", "norway"), listOf(
            City("Осло", listOf("осло", "oslo")),
            City("Берген", listOf("берген", "bergen")),
        )),
        Country("DK", "Дания", "Копенгаген", listOf("дани", "дания", "denmark"), listOf(
            City("Копенгаген", listOf("копенгаген", "copenhagen")),
        )),
        Country("IS", "Исландия", "Рейкьявик", listOf("исланд", "iceland"), listOf(City("Рейкьявик", listOf("рейкьявик", "reykjavik")))),
        Country("IE", "Ирландия", "Дублин", listOf("ирланд", "ireland"), listOf(City("Дублин", listOf("дублин", "dublin")))),
        Country("BE", "Бельгия", "Брюссель", listOf("бельги", "belgium"), listOf(City("Брюссель", listOf("брюссель", "brussels", "bruxelles")))),
        Country("LU", "Люксембург", null, listOf("люксембург", "luxembourg")),
        Country("PT", "Португалия", "Лиссабон", listOf("португал", "portugal"), listOf(
            City("Лиссабон", listOf("лиссабон", "lisbon", "lisboa")),
            City("Порту", listOf("порту", "porto")),
        )),
        Country("GR", "Греция", "Афины", listOf("греци", "греция", "greece"), listOf(
            City("Афины", listOf("афины", "athens")),
            City("Салоники", listOf("салоники", "thessaloniki")),
        )),
        Country("HU", "Венгрия", "Будапешт", listOf("венгри", "hungary"), listOf(City("Будапешт", listOf("будапешт", "budapest")))),
        Country("HR", "Хорватия", "Загреб", listOf("хорвати", "croatia"), listOf(City("Загреб", listOf("загреб", "zagreb")))),
        Country("RS", "Сербия", "Белград", listOf("серби", "serbia"), listOf(City("Белград", listOf("белград", "belgrade")))),
        Country("SK", "Словакия", "Братислава", listOf("словаки", "slovakia"), listOf(City("Братислава", listOf("братислава", "bratislava")))),
        Country("SI", "Словения", "Любляна", listOf("словени", "slovenia"), listOf(City("Любляна", listOf("любляна", "ljubljana")))),
        Country("UA", "Украина", "Киев", listOf("украин", "ukraine"), listOf(
            City("Киев", listOf("киев", "kyiv", "kiev")),
            City("Одесса", listOf("одесса", "odesa", "odessa")),
        )),
        Country("MD", "Молдова", "Кишинёв", listOf("молдав", "молдов", "moldova"), listOf(City("Кишинёв", listOf("кишинев", "chisinau", "chișinău")))),
        Country("GE", "Грузия", "Тбилиси", listOf("грузи", "georgia"), listOf(
            City("Тбилиси", listOf("тбилиси", "tbilisi")),
            City("Батуми", listOf("батуми", "batumi")),
        )),
        Country("AM", "Армения", "Ереван", listOf("армени", "армения", "armenia"), listOf(City("Ереван", listOf("ереван", "yerevan")))),
        Country("KZ", "Казахстан", "Алматы", listOf("казахстан", "kazakhstan"), listOf(
            City("Алматы", listOf("алматы", "almaty")),
            City("Астана", listOf("астана", "astana")),
        )),
        Country("AE", "ОАЭ", "Дубай", listOf("оаэ", "эмират", "emirates", "uae"), listOf(
            City("Дубай", listOf("дубай", "dubai")),
            City("Абу-Даби", listOf("абу даби", "abu dhabi")),
        )),
        Country("IL", "Израиль", "Тель-Авив", listOf("израил", "israel"), listOf(
            City("Тель-Авив", listOf("тель авив", "tel aviv")),
            City("Иерусалим", listOf("иерусалим", "jerusalem")),
        )),
        Country("JP", "Япония", "Токио", listOf("япони", "япония", "japan", "japanese"), listOf(
            City("Токио", listOf("токио", "tokyo")),
            City("Осака", listOf("осака", "osaka")),
        )),
        Country("SG", "Сингапур", null, listOf("сингапур", "singapore")),
        Country("HK", "Гонконг", null, listOf("гонконг", "hong kong", "hongkong")),
        Country("CN", "Китай", "Шанхай", listOf("китай", "china", "chinese"), listOf(
            City("Шанхай", listOf("шанхай", "shanghai")),
            City("Пекин", listOf("пекин", "beijing")),
            City("Шэньчжэнь", listOf("шэньчжэнь", "shenzhen")),
            City("Гуанчжоу", listOf("гуанчжоу", "guangzhou")),
        )),
        Country("TW", "Тайвань", "Тайбэй", listOf("тайван", "taiwan"), listOf(City("Тайбэй", listOf("тайбэй", "taipei")))),
        Country("KR", "Южная Корея", "Сеул", listOf("южная корея", "корея", "south korea", "korea"), listOf(
            City("Сеул", listOf("сеул", "seoul")),
            City("Пусан", listOf("пусан", "busan")),
        )),
        Country("TH", "Таиланд", "Бангкок", listOf("таиланд", "тайланд", "thailand"), listOf(
            City("Бангкок", listOf("бангкок", "bangkok")),
            City("Пхукет", listOf("пхукет", "phuket")),
        )),
        Country("VN", "Вьетнам", "Ханой", listOf("вьетнам", "vietnam"), listOf(
            City("Ханой", listOf("ханой", "hanoi")),
            City("Хошимин", listOf("хошимин", "ho chi minh")),
        )),
        Country("MY", "Малайзия", "Куала-Лумпур", listOf("малайзи", "malaysia"), listOf(City("Куала-Лумпур", listOf("куала лумпур", "kuala lumpur")))),
        Country("ID", "Индонезия", "Джакарта", listOf("индонези", "indonesia"), listOf(City("Джакарта", listOf("джакарта", "jakarta")))),
        Country("IN", "Индия", "Мумбаи", listOf("индия", "индии", "india", "indian"), listOf(
            City("Мумбаи", listOf("мумбаи", "mumbai")),
            City("Дели", listOf("дели", "delhi")),
        )),
        Country("AU", "Австралия", "Сидней", listOf("австрали", "australia"), listOf(
            City("Сидней", listOf("сидней", "sydney")),
            City("Мельбурн", listOf("мельбурн", "melbourne")),
        )),
        Country("NZ", "Новая Зеландия", "Окленд", listOf("новая зеландия", "новая зеланд", "new zealand"), listOf(City("Окленд", listOf("окленд", "auckland")))),
        Country("MX", "Мексика", "Мехико", listOf("мексик", "mexico"), listOf(
            City("Мехико", listOf("мехико", "mexico city")),
            City("Канкун", listOf("канкун", "cancun")),
        )),
        Country("BR", "Бразилия", "Сан-Паулу", listOf("бразили", "brazil"), listOf(
            City("Сан-Паулу", listOf("сан паулу", "sao paulo", "são paulo")),
            City("Рио-де-Жанейро", listOf("рио де жанейро", "rio de janeiro")),
        )),
        Country("AR", "Аргентина", "Буэнос-Айрес", listOf("аргентин", "argentina"), listOf(City("Буэнос-Айрес", listOf("буэнос айрес", "buenos aires")))),
        Country("ZA", "ЮАР", "Кейптаун", listOf("юар", "южная африка", "south africa"), listOf(
            City("Кейптаун", listOf("кейптаун", "cape town")),
            City("Йоханнесбург", listOf("йоханнесбург", "johannesburg")),
        )),
        Country("EG", "Египет", "Каир", listOf("египет", "египт", "egypt"), listOf(City("Каир", listOf("каир", "cairo")))),
    )

    private data class Candidate(val location: ServerLocation, val alias: String, val isCity: Boolean)

    private val CANDIDATES: List<Candidate> = buildList {
        for (country in COUNTRIES) {
            for (alias in country.aliases) add(Candidate(ServerLocation(country.code, country.nameRu, country.defaultCity), normalize(alias), isCity = false))
            for (city in country.cities) {
                for (alias in city.aliases) add(Candidate(ServerLocation(country.code, country.nameRu, city.nameRu), normalize(alias), isCity = true))
            }
        }
    }.filter { it.alias.isNotEmpty() }
        .sortedWith(compareByDescending<Candidate> { it.alias.length }.thenByDescending { it.isCity })

    private val BY_CODE: Map<String, ServerLocation> = COUNTRIES.associate {
        it.code to ServerLocation(it.code, it.nameRu, it.defaultCity)
    }
    private val TLD_TO_CODE: Map<String, String> = buildMap {
        for (country in COUNTRIES) put(country.code.lowercase(Locale.ROOT), country.code)
        put("uk", "GB")
    }

    fun resolve(profile: Profile): ServerLocation? {
        flagEmojiCode(profile.name)?.let { code -> BY_CODE[code]?.let { return it } }
        val text = normalize(profile.name)
        for (candidate in CANDIDATES) {
            val matched = if (candidate.alias.length <= 3) {
                Regex("(?:^| )${Regex.escape(candidate.alias)}(?=$| )").containsMatchIn(text)
            } else {
                text.contains(candidate.alias)
            }
            if (matched) return candidate.location
        }
        val host = profile.server.lowercase(Locale.ROOT).trim()
        if (host.contains("artishavpn") || host.contains("artisha")) return BY_CODE["SE"]
        val tokens = host.split('.', '-', '_').filter { it.isNotEmpty() }
        for (token in tokens) {
            if (token.length == 2) BY_CODE[token.uppercase(Locale.ROOT)]?.let { return it }
        }
        val tld = host.substringAfterLast('.', "")
        TLD_TO_CODE[tld]?.let { BY_CODE[it]?.let { location -> return location } }
        return null
    }

    fun byCode(code: String): ServerLocation? = BY_CODE[code.uppercase(Locale.ROOT)]

    private fun normalize(value: String): String = value
        .lowercase(Locale.ROOT)
        .replace('ё', 'е')
        .replace('-', ' ')
        .replace('_', ' ')
        .replace('/', ' ')
        .replace(Regex("[\\p{Punct}]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun flagEmojiCode(text: String): String? {
        val codePoints = text.codePoints().toArray()
        for (i in 0 until codePoints.size - 1) {
            val first = codePoints[i]
            val second = codePoints[i + 1]
            if (first in 0x1F1E6..0x1F1FF && second in 0x1F1E6..0x1F1FF) {
                return String(charArrayOf((0x41 + first - 0x1F1E6).toChar(), (0x41 + second - 0x1F1E6).toChar()))
            }
        }
        return null
    }
}

/** Convenience extension for Compose/UI and tests. */
val Profile.serverLocation: ServerLocation? get() = ServerLocations.resolve(this)
