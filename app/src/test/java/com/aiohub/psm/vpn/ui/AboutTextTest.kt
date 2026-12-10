package com.aiohub.psm.vpn.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * About-screen text helpers (v1.5.0-xray-test) — JVM unit tests,
 * no Android runtime.
 *
 * The about_body string lost its emojis (🙏 / ✔️ / 🙇‍♂️); the
 * mission paragraph's items are separated by the double spaces the
 * ✔️ removal left behind. These tests lock the paragraph/line
 * splitting and the mission parsing for both locales, using the
 * exact post-strip strings.
 */
class AboutTextTest {

    private val bodyEn = "AIO Hub PSM was founded in 2020 and has grown steadily to where it is today, thanks to every customer who has always trusted and supported us\n\n" +
        "From the beginning until now, we have served Myanmar users with VPN Services, Streaming Services, Digital Tools & Premium Accounts — with trust, quality, and full responsibility.\n\n" +
        "AIO Hub PSM's goal is to stand as a Premium Digital Services Hub built on  Trusted Service  Fast Support  Clear & Fair Policy  Long-Term Relationships.\n\n" +
        "To all the customers who have been with us until today, we would like to say a special thank you from here"

    private val bodyMy = "AIO Hub PSM ကို 2020 ခုနှစ်မှ စတင်တည်ထောင်ခဲ့ပြီး ဒီနေ့အထိ အဆက်မပြတ် ကြိုးစားတိုးတက်လာနိုင်တာဟာ အမြဲတမ်း ယုံကြည်အားပေးလာကြတဲ့ Customer တစ်ယောက်ချင်းစီကြောင့်ပဲ ဖြစ်ပါတယ်\n\n" +
        "အစကနေ အခုအချိန်အထိ VPN Services, Streaming Services, Digital Tools & Premium Accounts များကို ယုံကြည်စိတ်ချရမှု၊ အရည်အသွေးကောင်းမွန်မှု၊ တာဝန်ယူမှုအပြည့်အဝနဲ့ မြန်မာအသုံးပြုသူများအတွက် ဝန်ဆောင်မှုပေးလာခဲ့ပါတယ်။\n\n" +
        "AIO Hub PSM ရဲ့ ရည်ရွယ်ချက်က  ယုံကြည်စိတ်ချရသော Service  မြန်ဆန်တဲ့ Support  Clear & Fair Policy  Long-Term Relationship တွေကို အခြေခံပြီး Premium Digital Services Hub တစ်ခုအဖြစ် ရပ်တည်လာဖို့ ဖြစ်ပါတယ်။\n\n" +
        "ဒီနေ့အထိ လက်တွဲလာကြတဲ့ Customer အားလုံးကို အထူးပင် ကျေးဇူးတင်လေးစားပါကြောင်း ဒီနေရာကနေ ပြောချင်ပါတယ်"

    private val servicesEn = "• Premium VPN service (this app)\n• VPN accounts — ExpressVPN, Norton VPN, Hiddify\n• Streaming — Netflix, Spotify\n• Designer — Canva\n• Education\n• App sharing"

    @Test
    fun `english body splits into four paragraphs`() {
        val paras = splitAboutParagraphs(bodyEn)
        assertEquals(4, paras.size)
        assertTrue(paras[0].startsWith("AIO Hub PSM was founded in 2020"))
        assertTrue(paras[1].startsWith("From the beginning until now"))
        assertTrue(paras[3].startsWith("To all the customers"))
        assertFalse(paras.any { it.contains("🙏") || it.contains("✔") || it.contains("🙇") })
    }

    @Test
    fun `myanmar body splits into four paragraphs`() {
        val paras = splitAboutParagraphs(bodyMy)
        assertEquals(4, paras.size)
        assertTrue(paras[0].contains("2020 ခုနှစ်မှ"))
        assertFalse(paras.any { it.contains("🙏") || it.contains("✔") || it.contains("🙇") })
    }

    @Test
    fun `services split into six lines`() {
        val lines = splitAboutServiceLines(servicesEn)
        assertEquals(6, lines.size)
        assertEquals("• Premium VPN service (this app)", lines[0])
        assertEquals("• App sharing", lines[5])
    }

    @Test
    fun `english mission parses into title plus four items`() {
        val mission = splitAboutParagraphs(bodyEn)[2]
        assertTrue(isMissionParagraph(mission))
        val parsed = parseMissionParagraph(mission)!!
        assertEquals(
            "AIO Hub PSM's goal is to stand as a Premium Digital Services Hub built on",
            parsed.title
        )
        assertEquals(
            listOf("Trusted Service", "Fast Support", "Clear & Fair Policy", "Long-Term Relationships"),
            parsed.items
        )
        assertNull(parsed.footer)
    }

    @Test
    fun `myanmar mission parses into title plus four items plus footer`() {
        val mission = splitAboutParagraphs(bodyMy)[2]
        assertTrue(isMissionParagraph(mission))
        val parsed = parseMissionParagraph(mission)!!
        assertEquals("AIO Hub PSM ရဲ့ ရည်ရွယ်ချက်က", parsed.title)
        assertEquals(
            listOf("ယုံကြည်စိတ်ချရသော Service", "မြန်ဆန်တဲ့ Support", "Clear & Fair Policy", "Long-Term Relationship"),
            parsed.items
        )
        assertTrue(parsed.footer!!.startsWith("တွေကို"))
        val footer = parsed.footer!!
        assertTrue(footer.contains("Premium Digital Services Hub"))
    }

    @Test
    fun `non-mission paragraphs are not mission paragraphs`() {
        val paras = splitAboutParagraphs(bodyEn)
        assertFalse(isMissionParagraph(paras[0]))
        assertFalse(isMissionParagraph(paras[1]))
        assertFalse(isMissionParagraph(paras[3]))
    }

    @Test
    fun `mission parse fails safe without delimiters`() {
        // A paragraph with no double-space item delimiters is not
        // force-parsed — the caller shows it as a plain card.
        assertNull(parseMissionParagraph("AIO Hub PSM's goal is to stand as a Premium Digital Services Hub."))
    }
}
