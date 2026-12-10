package com.aiohub.psm.vpn.ui

import com.aiohub.psm.vpn.data.ServerInfo

// =====================================================================
// Server name cleanup (v1.4.0, items 7) — DISPLAY LAYER ONLY.
//
// The Backend feed brands every server ("AIO HUB PSM — …") and the
// raw names mix flag emoji, VIP prefixes, separators and protocol
// words in every order ("VIP1-🇸🇬-AIO_HUB_PSM", "SG 1 Shadowsocks"
// vs "US Shadowsocks 1", "Singapore SS Tempo **"). This formatter
// turns any raw name into ONE consistent shape:
//
//   "SG 2 · VLESS"   "US 1 · Shadowsocks"   "TH 1 · Trojan"
//   "SG VIP 1"       "SG · Shadowsocks"     "SG 1 · VMess"
//
// NOTHING here changes stored names, links or ViewModel logic —
// callers pass the raw name in and show the returned string.
//
// RULES (in order):
//  1. Strip the "AIO HUB PSM" brand anywhere (prefix "AIO HUB PSM — "
//     or fragments like "AIO_HUB_PSM"), any flag emoji (the flag's
//     country is kept as the country code), and trailing "**" junk.
//  2. Split what is left into tokens and read out: country (flag,
//     2-letter code or full name), VIP + number ("VIP1", "VIP-3"),
//     a plain number, and a protocol (standalone token only).
//     Transport words (WS / TCP / gRPC …) and filler words ("Tempo")
//     are dropped — premium-ness is shown by the FREE/Premium badge,
//     not the name.
//  3. Protocol labels are always the same short form: VLESS, VMess,
//     Trojan, Shadowsocks (SS → Shadowsocks), SSR, SOCKS,
//     Hysteria2, Hysteria.
//  4. Rebuild as "CC [VIP n | n] · Protocol", omitting any part that
//     is missing — but ONLY when a country plus at least one of
//     (number, VIP, protocol) was found.
//  5. BAIL OUT — return the cleaned name untouched — when the name
//     does not match a known country/protocol pattern, or when a
//     leftover token looks like a user identifier (digits or mixed
//     characters, e.g. "SS-a15b5lw2hy" in "SG 5 - SS-a15b5lw2hy").
//     A user-added custom name is never mangled: the worst case is
//     it shows exactly as the user wrote it, minus brand/emoji junk.
// =====================================================================

/** "AIO HUB PSM — US Shadowsocks 1" -> "US 1 · Shadowsocks" (see rules above). */
fun formatServerName(raw: String): String {
    val cleaned = cleanServerName(raw)
    if (cleaned.isBlank()) return raw.trim()

    // 1) Country from a flag emoji anywhere in the name; the flag is
    //    stripped by cleanServerName, so read it from the raw name.
    var country = countryFromFlagEmoji(raw)

    // 2) Tokenise what is left. Separators (- – — · • | _ ,) become
    //    spaces; "VIP1" / "VIP-3" stay one token so the VIP number
    //    can be read from them. Multi-word country names ("United
    //    States", "South Korea") are replaced by their code first,
    //    or tokenising would split them apart.
    var text = cleaned
    for ((name, code) in COUNTRY_NAMES) {
        if (' ' in name) {
            text = text.replace(Regex("(?i)\\b${Regex.escape(name)}\\b"), code)
        }
    }
    val tokens = text
        .split(Regex("[\\s\\-–—·•|_,;:/]+"))
        .filter { it.isNotBlank() }

    var vipNumber: Int? = null
    var number: Int? = null
    var protocol: String? = null
    val leftover = mutableListOf<String>()

    for (token in tokens) {
        val upper = token.uppercase()
        // VIP + number: "VIP1", "VIP-3" (the dash was a separator,
        // so "VIP-3" arrives as "VIP" + "3" — handled below too).
        val vipMatch = Regex("^VIP(\\d{1,3})$").matchEntire(upper)
        if (vipMatch != null) {
            vipNumber = vipMatch.groupValues[1].toIntOrNull()
            continue
        }
        if (upper == "VIP") {
            // "VIP-3" split into "VIP" + "3": the number that
            // follows a bare VIP token belongs to the VIP.
            vipNumber = -1 // marker: take the next numeric token
            continue
        }
        if (vipNumber == -1 && token.all { it.isDigit() }) {
            vipNumber = token.toIntOrNull()
            continue
        }
        // Protocol — standalone token only. "SS-a15b5lw2hy" is ONE
        // token, so it never matches here (see rule 5).
        val proto = PROTOCOL_LABELS[upper]
        if (proto != null) {
            protocol = proto
            continue
        }
        if (TRANSPORT_TOKENS.contains(upper)) continue
        // Country: 2-letter code from the known set, or a full name.
        // A 2-letter code only counts when it is written in capitals
        // ("SG", "US") — "My" in "My Server" must not become
        // Malaysia, and "In" must not become India.
        if (country == null) {
            if (token.all { it.isUpperCase() }) {
                val code = COUNTRY_CODES[upper]
                if (code != null) {
                    country = code
                    continue
                }
            }
            val byName = COUNTRY_NAMES[upper]
            if (byName != null) {
                country = byName
                continue
            }
        }
        // Plain number ("SG 1", "US Shadowsocks 1").
        if (token.all { it.isDigit() } && token.length <= 3) {
            if (number == null) number = token.toIntOrNull()
            continue
        }
        leftover.add(token)
    }

    // A bare "VIP" with no number after it is not a VIP number.
    if (vipNumber == -1) vipNumber = null

    // 3) Bail out (rule 5): an identifier-like leftover ("SS-…",
    //    "a15b5lw2hy") means this is a user custom name — show the
    //    cleaned name exactly as written. Also bail when nothing
    //    recognisable was found at all, or when only a country was
    //    found ("Singapore" alone stays "Singapore", it is not
    //    rebuilt into a bare "SG").
    val hasIdentifierLeftover = leftover.any { t ->
        t.any { it.isDigit() } || t.any { !it.isLetter() }
    }
    if (hasIdentifierLeftover) return cleaned
    if (country == null || (vipNumber == null && number == null && protocol == null)) return cleaned

    // 4) Rebuild. Pure-alpha leftovers ("Tempo") are dropped — they
    //    are feed filler, not part of the identity.
    val parts = StringBuilder(country)
    if (vipNumber != null && vipNumber > 0) {
        parts.append(" VIP ").append(vipNumber)
    } else if (number != null) {
        parts.append(" ").append(number)
    }
    if (protocol != null) {
        parts.append(" · ").append(protocol)
    }
    return parts.toString()
}

/**
 * The protocol sub-line for a feed server row ("SG • VLESS"), or
 * null when the formatted name already says the country and the
 * protocol — showing it again would just repeat the name.
 */
fun feedServerSubtitle(server: ServerInfo): String? {
    val display = formatServerName(server.name)
    val proto = protocolDisplayLabel(server.protocol)
    val country = server.country.trim().uppercase()
    val hasProto = proto.isNotEmpty() && display.contains(proto, ignoreCase = true)
    val hasCountry = country.isNotEmpty() && display.contains(country)
    if (hasProto && hasCountry) return null
    val parts = listOfNotNull(
        country.takeIf { it.isNotBlank() },
        proto.takeIf { it.isNotBlank() }?.uppercase()
    )
    return parts.joinToString(" • ").takeIf { it.isNotBlank() }
}

/** A protocol field value ("ss", "vless", "Shadowsocks") -> the one display label. */
fun protocolDisplayLabel(protocol: String): String {
    return PROTOCOL_LABELS[protocol.trim().uppercase()] ?: protocol.trim()
}

/**
 * Strip brand / flag emoji / "**" junk and tidy separators, WITHOUT
 * restructuring anything. This is what a name falls back to when it
 * does not match a known pattern (rule 5).
 */
fun cleanServerName(raw: String): String {
    var s = raw
    // Brand anywhere: "AIO HUB PSM", "AIO_HUB_PSM", "AIOHUBPSM".
    s = s.replace(Regex("(?i)aio[\\s_\\-]*hub[\\s_\\-]*psm"), " ")
    // Flag emoji: regional-indicator pairs (and any stray single).
    s = stripFlagEmoji(s)
    // Trailing "**" junk (and any other run of asterisks).
    s = s.replace(Regex("\\*+"), " ")
    // Tidy: collapse spaces, trim leading/trailing separators.
    s = s.replace(Regex("\\s+"), " ").trim()
    s = s.trim('-', '–', '—', '·', '•', '|', '_', ',', ';', ':').trim()
    return s
}

/**
 * First flag emoji in the text -> its ISO country code ("🇸🇬" -> "SG"),
 * or null when there is none. Regional indicators U+1F1E6..U+1F1FF
 * come in pairs, one letter each.
 */
fun countryFromFlagEmoji(text: String): String? {
    val indicators = mutableListOf<Int>()
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        if (cp in 0x1F1E6..0x1F1FF) indicators.add(cp - 0x1F1E6)
        i += Character.charCount(cp)
    }
    if (indicators.size < 2) return null
    val code = "${('A' + indicators[0])}${('A' + indicators[1])}"
    return if (COUNTRY_CODES.containsKey(code)) code else null
}

/** Remove flag emoji (regional-indicator pairs / singles) from text. */
fun stripFlagEmoji(text: String): String {
    val out = StringBuilder()
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        if (cp !in 0x1F1E6..0x1F1FF) out.appendCodePoint(cp)
        i += Character.charCount(cp)
    }
    return out.toString()
}

/** Standalone protocol token (uppercased) -> the one display label. */
private val PROTOCOL_LABELS = mapOf(
    "SS" to "Shadowsocks",
    "SHADOWSOCKS" to "Shadowsocks",
    "VLESS" to "VLESS",
    "VMESS" to "VMess",
    "TROJAN" to "Trojan",
    "SSR" to "SSR",
    "SHADOWSOCKSR" to "SSR",
    "SOCKS" to "SOCKS",
    "SOCKS5" to "SOCKS",
    "HYSTERIA2" to "Hysteria2",
    "HY2" to "Hysteria2",
    "HYSTERIA" to "Hysteria"
)

/** Transport words that carry no identity — dropped, never shown. */
private val TRANSPORT_TOKENS = setOf(
    "WS", "WSS", "TCP", "UDP", "GRPC", "H2", "HTTP", "TLS", "REALITY", "XHTTP"
)

/** 2-letter code -> itself (the set of codes we accept as countries). "UK" maps to GB. */
private val COUNTRY_CODES: Map<String, String> =
    ("SG US TH JP KR MY ID VN IN GB DE FR NL CA AU HK TW MM CN RU BR " +
        "TR AE PH PK BD NP LA KH LK IR IQ IL EG NG KE ZA ES IT SE NO FI " +
        "DK PL UA CH AT BE IE PT GR CZ HU RO NZ MX AR CL CO PE")
        .split(" ").associateWith { it } + mapOf("UK" to "GB")

/** Full country name (uppercased) -> 2-letter code. */
private val COUNTRY_NAMES = mapOf(
    "SINGAPORE" to "SG",
    "UNITED STATES" to "US", "USA" to "US", "AMERICA" to "US",
    "THAILAND" to "TH", "THAI" to "TH",
    "JAPAN" to "JP",
    "KOREA" to "KR", "SOUTH KOREA" to "KR",
    "MALAYSIA" to "MY",
    "INDONESIA" to "ID",
    "VIETNAM" to "VN", "VIET NAM" to "VN",
    "INDIA" to "IN",
    "UNITED KINGDOM" to "GB", "ENGLAND" to "GB",
    "GERMANY" to "DE",
    "FRANCE" to "FR",
    "NETHERLANDS" to "NL", "HOLLAND" to "NL",
    "CANADA" to "CA",
    "AUSTRALIA" to "AU",
    "HONG KONG" to "HK",
    "TAIWAN" to "TW",
    "MYANMAR" to "MM", "BURMA" to "MM",
    "CHINA" to "CN",
    "RUSSIA" to "RU",
    "BRAZIL" to "BR",
    "TURKEY" to "TR", "TURKIYE" to "TR",
    "UAE" to "AE", "DUBAI" to "AE",
    "PHILIPPINES" to "PH",
    "PAKISTAN" to "PK",
    "BANGLADESH" to "BD",
    "NEPAL" to "NP",
    "LAOS" to "LA",
    "CAMBODIA" to "KH",
    "SRI LANKA" to "LK",
    "IRAN" to "IR",
    "IRAQ" to "IQ",
    "ISRAEL" to "IL",
    "EGYPT" to "EG",
    "NIGERIA" to "NG",
    "KENYA" to "KE",
    "SOUTH AFRICA" to "ZA",
    "SPAIN" to "ES",
    "ITALY" to "IT",
    "SWEDEN" to "SE",
    "NORWAY" to "NO",
    "FINLAND" to "FI",
    "DENMARK" to "DK",
    "POLAND" to "PL",
    "UKRAINE" to "UA",
    "SWITZERLAND" to "CH",
    "AUSTRIA" to "AT",
    "BELGIUM" to "BE",
    "IRELAND" to "IE",
    "PORTUGAL" to "PT",
    "GREECE" to "GR",
    "CZECH" to "CZ", "CZECHIA" to "CZ",
    "HUNGARY" to "HU",
    "ROMANIA" to "RO",
    "NEW ZEALAND" to "NZ",
    "MEXICO" to "MX",
    "ARGENTINA" to "AR",
    "CHILE" to "CL",
    "COLOMBIA" to "CO",
    "PERU" to "PE"
)

/**
 * Backend `country` -> clean 2-letter code (TH flag fix, 2026-12-10).
 *
 * The backend sends "THAI" (4 letters) for the Thailand free server;
 * flagEmoji() only renders exactly-2-letter codes, so the flag was
 * blank, and feedServerSubtitle() showed the stray "THAI • SHADOWSOCKS"
 * line (it only hides when the display name already contains the
 * country). Normalizing here fixes both. A value that is already a
 * valid 2-letter code is returned unchanged (UK -> GB mapping aside);
 * anything unrecognised is returned untouched.
 */
fun normalizeCountryCode(raw: String): String {
    val upper = raw.trim().uppercase()
    if (upper.isEmpty()) return raw
    COUNTRY_CODES[upper]?.let { return it }
    COUNTRY_NAMES[upper]?.let { return it }
    return raw
}
