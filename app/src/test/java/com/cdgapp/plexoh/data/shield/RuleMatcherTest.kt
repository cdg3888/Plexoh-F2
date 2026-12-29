package com.cdgapp.plexoh.data.shield

import com.cdgapp.plexoh.domain.model.ShieldResourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleMatcherTest {

    @Test
    fun parsesHostsFormatAndMatchesSubdomainsIgnoringLocalAliases() {
        val raw = """
            ! comment
            # another comment
            127.0.0.1 localhost
            0.0.0.0 broadcasthost
            0.0.0.0 ads.tracker.com banner.example.org
        """.trimIndent()

        val rules = RuleListParser.parse(raw)

        assertNull(rules.matchesAdOrTracker("http://localhost/test", "localhost"))
        assertNotNull(rules.matchesAdOrTracker("https://ads.tracker.com/js", "ads.tracker.com"))
        assertNotNull(rules.matchesAdOrTracker("https://sub.ads.tracker.com/pixel", "sub.ads.tracker.com"))
        assertNotNull(rules.matchesAdOrTracker("https://banner.example.org/img.png", "banner.example.org"))
        assertNull(rules.matchesAdOrTracker("https://clean.example.org/img.png", "clean.example.org"))
    }

    @Test
    fun parsesAdblockAnchorsExceptionsAndNetworkOptions() {
        val raw = """
            ||doubleclick.net^
            @@||safe.doubleclick.net^
            ||cdn.metrics.io^${'$'}third-party,script
            ||pixel.news.com^${'$'}domain=news.com|~sport.news.com
        """.trimIndent()

        val rules = RuleListParser.parse(raw)

        // Basic domain anchor + exception
        assertNotNull(rules.matchesAdOrTracker("https://ad.doubleclick.net/a.js", "ad.doubleclick.net"))
        assertNull(rules.matchesAdOrTracker("https://safe.doubleclick.net/a.js", "safe.doubleclick.net"))

        // $third-party,script option constraints
        assertNull(
            rules.matchesAdOrTracker(
                url = "https://cdn.metrics.io/a.js",
                host = "cdn.metrics.io",
                isThirdParty = false,
                resourceType = ShieldResourceType.SCRIPT,
                pageHost = "metrics.io"
            )
        )
        assertNull(
            rules.matchesAdOrTracker(
                url = "https://cdn.metrics.io/a.png",
                host = "cdn.metrics.io",
                isThirdParty = true,
                resourceType = ShieldResourceType.IMAGE,
                pageHost = "example.com"
            )
        )
        assertNotNull(
            rules.matchesAdOrTracker(
                url = "https://cdn.metrics.io/a.js",
                host = "cdn.metrics.io",
                isThirdParty = true,
                resourceType = ShieldResourceType.SCRIPT,
                pageHost = "example.com"
            )
        )

        // $domain include & negate
        assertNotNull(
            rules.matchesAdOrTracker(
                url = "https://pixel.news.com/p",
                host = "pixel.news.com",
                isThirdParty = false,
                resourceType = ShieldResourceType.IMAGE,
                pageHost = "www.news.com"
            )
        )
        assertNull(
            rules.matchesAdOrTracker(
                url = "https://pixel.news.com/p",
                host = "pixel.news.com",
                isThirdParty = false,
                resourceType = ShieldResourceType.IMAGE,
                pageHost = "sport.news.com"
            )
        )
    }

    @Test
    fun parsesPopupRedirectAndCosmeticSelectors() {
        val raw = """
            ||popup-network.biz^${'$'}popup
            redirect:promo-jump.net/out
            ##.sponsored-box
            example.com##.site-banner
            example.com#@#.sponsored-box
            ##div[id*="ad-"]
        """.trimIndent()

        val rules = RuleListParser.parse(raw)

        // Popup-only stays in redirect list, not network list
        assertNull(rules.matchesAdOrTracker("https://popup-network.biz/open", "popup-network.biz"))
        assertTrue(rules.matchesRedirectBlacklist("https://popup-network.biz/open", "popup-network.biz"))
        assertTrue(rules.matchesRedirectBlacklist("https://promo-jump.net/out?id=1", "promo-jump.net"))
        assertFalse(rules.matchesRedirectBlacklist("https://example.com/article", "example.com"))

        // Cosmetic selectors exclude #@# on example.com and unsafe global div[id*="ad-"]
        val exampleSelectors = rules.cosmeticSelectorsForSite("www.example.com")
        assertTrue(".site-banner" in exampleSelectors)
        assertFalse(".sponsored-box" in exampleSelectors)
        assertFalse("""div[id*="ad-"]""" in exampleSelectors)

        val otherSelectors = rules.cosmeticSelectorsForSite("other.org")
        assertTrue(".sponsored-box" in otherSelectors)
        assertFalse(".site-banner" in otherSelectors)
    }

    @Test
    fun parsesJsonRuleLists() {
        val json = """
            {
              "hosts": ["json-ad.example.com"],
              "redirects": ["json-redirect.example.com"]
            }
        """.trimIndent()

        val rules = RuleListParser.parse(json)

        assertNotNull(rules.matchesAdOrTracker("https://json-ad.example.com/a", "json-ad.example.com"))
        assertTrue(rules.matchesRedirectBlacklist("https://json-redirect.example.com/go", "json-redirect.example.com"))
    }

    @Test
    fun unsupportedRemoveparamOnlyRuleIsIgnoredInsteadOfBecomingBlockRule() {
        assertNull(RuleOptions.parse("removeparam=utm_source"))
        assertNull(RuleOptions.parse("removeparam"))
    }

    @Test
    fun extractsHostsAndRegistrableDomains() {
        assertEquals("sub.example.com", DomainUtils.extractHost("https://www.sub.example.com/path?x=1"))
        assertNull(DomainUtils.extractHost("   "))
        assertEquals("example.co.uk", DomainUtils.registrableDomain("www.cdn.example.co.uk"))
        assertEquals("plexoh.app", DomainUtils.registrableDomain("media.plexoh.app"))
    }
}
