package fr.valtapp.stoppa.engine

/** Règles de blocage des sites : domaine, liste blanche, mots-clés et filtre adulte. */
object SiteRules {

    /** Domaines adulte connus, utilisés par le filtre « Contenu adulte ». */
    val ADULT_DOMAINS = listOf(
        "pornhub.com", "xvideos.com", "xnxx.com", "xhamster.com", "redtube.com", "youporn.com",
        "porn.com", "tube8.com", "spankbang.com", "brazzers.com", "onlyfans.com", "chaturbate.com",
        "stripchat.com", "livejasmin.com", "bonga.com", "bongacams.com", "hqporner.com", "eporner.com",
        "txxx.com", "hclips.com", "tnaflix.com", "motherless.com", "rule34.xxx", "beeg.com",
        "drtuber.com", "nuvid.com", "sex.com", "pornhd.com", "youjizz.com", "porntrex.com",
        "sxyprn.com", "fapdu.com", "xtube.com", "cam4.com", "camsoda.com", "myfreecams.com",
        "manyvids.com", "fansly.com", "hentaihaven.xxx", "nhentai.net", "e-hentai.org", "hanime.tv",
        "javhd.com", "javbus.com", "pornhat.com", "porn300.com", "empflix.com", "definebabe.com",
        "bellesa.co", "dipsea.app", "lustery.com", "xhamster.desi", "xvideos2.com", "xvideo1.com",
        "pornhubpremium.com", "redgifs.com", "sexvid.xxx", "xbabe.com", "pornone.com", "iceporn.com",
        "txxx.com", "vjav.com", "missav.com", "jable.tv", "pornhat.tv", "ok.xxx", "porn4days.com"
    ).toSet()

    /** Mots-clés adultes utilisés quand le filtre « Contenu adulte » est activé. */
    val ADULT_KEYWORDS = listOf(
        "porn", "porno", "pornographie", "xxx", "hentai", "xvideos", "xnxx", "xhamster", "pornhub",
        "brazzers", "onlyfans", "escort", "escorte", "camgirl", "milf", "nudes", "nude", "sextape",
        "sexcam", "live sex", "redlight", "bdsm", "fetish", "fetichisme", "masturbation"
    )

    /** Extrait le nom d'hôte d'une adresse ou d'un texte saisi. */
    fun hostFrom(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var s = raw.trim().lowercase()
        val scheme = s.indexOf("://")
        if (scheme >= 0) s = s.substring(scheme + 3)
        s = s.substringBefore('/').substringBefore('?').substringBefore('#')
        if (s.contains('@')) s = s.substringAfterLast('@')
        s = s.substringBefore(':')
        s = s.trim('.')
        if (s.startsWith("www.")) s = s.substring(4)
        if (s.isEmpty() || !s.contains('.')) return null
        if (s.any { it.isWhitespace() }) return null
        if (!Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)*\\.[a-z]{2,}$").matches(s)) return null
        return s
    }

    /** Normalise une règle de domaine saisie par l'utilisateur (ex. « https://www.foo.com/x » → « foo.com »). */
    fun normalizeDomain(raw: String): String? = hostFrom(raw)

    fun hostMatches(host: String, rule: String): Boolean {
        val r = normalizeDomain(rule) ?: return false
        return host == r || host.endsWith(".$r")
    }

    /** Vrai si le texte d'adresse contient le mot-clé (pour une URL : segments du domaine + chemin). */
    fun keywordInUrl(keyword: String, url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val kw = keyword.trim().lowercase()
        if (kw.length < 2) return false
        val lower = url.lowercase()
        // Découpage en jetons alphanumériques : « pornhub » contient « porn », « porn.com » aussi.
        val tokens = lower.split(Regex("[^a-z0-9]+"))
        return tokens.any { it == kw || (kw.length >= 3 && it.contains(kw)) }
    }

    /** Vrai si le titre / contenu textuel contient le mot-clé comme mot entier. */
    fun keywordInText(keyword: String, text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val kw = keyword.trim().lowercase()
        if (kw.length < 2) return false
        if (kw.any { !it.isLetterOrDigit() && it != ' ' && it != '-' }) {
            return text.lowercase().contains(kw)
        }
        val escaped = Regex.escape(kw)
        // Le mot entier, avec un pluriel simple autorisé (« casino » bloque « casinos »).
        return Regex("(?<![\\p{L}\\p{N}])$escaped[sx]?(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE).containsMatchIn(text)
    }

    fun isAdultHost(host: String): Boolean = ADULT_DOMAINS.any { hostMatches(host, it) }
}
