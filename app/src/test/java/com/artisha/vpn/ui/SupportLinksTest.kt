package com.artisha.vpn.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class SupportLinksTest {
    @Test
    fun officialContactsMatchSite() {
        assertEquals("@artishadev", SupportLinks.TELEGRAM_HANDLE)
        assertEquals("https://t.me/artishadev", SupportLinks.TELEGRAM_URL)
        assertEquals("artproduction.community@gmail.com", SupportLinks.EMAIL)
        assertTrue(SupportLinks.EMAIL_URL.startsWith("mailto:artproduction.community@gmail.com"))
        assertEquals("artishavpn.hopto.org", SupportLinks.WEBSITE_HOST)
    }

    @Test
    fun websiteLinksUseHttpsOnOfficialHost() {
        for (link in listOf(SupportLinks.WEBSITE_URL, SupportLinks.WEBSITE_LOGIN_URL)) {
            val uri = URI(link)
            assertEquals("https", uri.scheme)
            assertEquals("artishavpn.hopto.org", uri.host)
        }
        assertEquals("/auth/google", URI(SupportLinks.WEBSITE_LOGIN_URL).path)
        assertTrue(SupportLinks.TELEGRAM_URL.startsWith("https://"))
    }
}
