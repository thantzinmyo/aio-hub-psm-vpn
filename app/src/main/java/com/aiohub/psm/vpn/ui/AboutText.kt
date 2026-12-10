package com.aiohub.psm.vpn.ui

/**
 * Pure text helpers for the About screen (v1.5.0-xray-test).
 * No Android or Compose imports, so JVM unit tests can cover them
 * (see AboutTextTest).
 *
 * The About strings carry no emojis anymore: about_body lost its
 * 🙏 / ✔️ / 🙇‍♂️, so the mission paragraph's items are separated by
 * the double spaces the ✔️ removal left behind ("built on␣␣Trusted
 * Service␣␣Fast Support..."). The parsers below rely on that shape
 * and fail safe (plain paragraph card) if it ever changes.
 */

/** Split body text into paragraphs on blank lines. */
fun splitAboutParagraphs(body: String): List<String> =
    body.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }

/** Split the services list into one entry per line. */
fun splitAboutServiceLines(services: String): List<String> =
    services.split("\n").map { it.trim() }.filter { it.isNotEmpty() }

/** True when a paragraph is the mission paragraph (holds the ✔️ items). */
fun isMissionParagraph(paragraph: String): Boolean =
    paragraph.contains("Premium Digital Services Hub")

data class MissionParagraph(
    val title: String,
    val items: List<String>,
    /** Trailing clause after the last item, if the sentence continues
     * past it (Burmese: "တွေကို အခြေခံပြီး ... ဖြစ်ပါတယ်။"). Null
     * when the paragraph ends with the last item (English: "."). */
    val footer: String?
)

/**
 * Parse the mission paragraph into title + check-list items.
 * Returns null when the paragraph has no item delimiters (fewer
 * than 2 double-space segments) — the caller then shows it as a
 * plain paragraph card instead of a broken mission card.
 */
fun parseMissionParagraph(paragraph: String): MissionParagraph? {
    val segments = paragraph.split(Regex("\\s{2,}"))
        .map { it.trim() }.filter { it.isNotEmpty() }
    if (segments.size < 2) return null
    val title = segments[0]
    val rawItems = segments.drop(1)
    val items = mutableListOf<String>()
    var footer: String? = null
    rawItems.forEachIndexed { index, segment ->
        if (index == rawItems.lastIndex) {
            // Burmese sentence continues after the last item.
            val marker = " တွေကို"
            val at = segment.indexOf(marker)
            if (at >= 0) {
                items += segment.substring(0, at).trim()
                footer = segment.substring(at).trim()
            } else {
                items += segment.trimEnd('.').trim()
            }
        } else {
            items += segment
        }
    }
    return MissionParagraph(title, items, footer)
}
