package com.netagent.ai.domain.agent

import com.netagent.ai.domain.script.ScriptCheck
import com.netagent.ai.domain.script.ScriptOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies the LOCAL ENGINEER against the REAL cURL the user reported:
 * the oklute phone-verification request with a long session Cookie.
 */
class LocalEngineerTest {

    private val okluteCurl = """
curl --http2 -L -X POST 'https://hi.oklute.com/c/phone-number-verification/resend-sms' \
-H 'User-Agent: Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Mobile Safari/537.36' \
-H 'Accept: application/json' \
-H 'Content-Type: application/json' \
-H 'x-csrf-token: 7J4Wc5UyFhC5feIxH5RSMA3mVnMgIX8lUM732lKh' \
-H 'origin: https://hi.oklute.com' \
-H 'referer: https://hi.oklute.com/c/phone-number-verification/confirm' \
-H 'Cookie: browserId=13756908041; XSRF-TOKEN=7J4Wc5UyFhC5feIxH5RSMA3mVnMgIX8lUM732lKh; oklutehi_session=xCGgjhQnyeoYYYW0oxRfm0X526yylOI45JL1TIbM; cf_clearance=CmOUL0-IXTfBrxNyIpRNiTuWtmp5Xw3LYm5gYLtH5WXFFGd2hfvQvLA4y6OkdSucYwCI41HHpRvFMq27gK_C-tEPY2xVxJOOSFPdF7HROn1yvCe6nZZ5luWUaIFG03mTCea3V5jjsz2MMjHfh9vZvit2q4825RwEFgNUfJNG18SlBhhH_6h6-u868vix0nRJICG9lk49Bdx86popnAI-AJJ90kpZdBc-ZAbT5YyhIgU-Oau3c1-JXMla4psEiK3goyyQSZLTHEbEfUmTK09V3IEeIC7pkdDIadEvmsM3nDW6uooQaa7xOg7ugzA5tV29BpNm3oQE5WnPTfKe4iAm0KQVIBfraHAalWmsuLwTlI2dV4zOWuDRmWRdwzoRJQ' \
-d '{"phone":"+972597320229"}'
    """.trimIndent()

    private val targets = listOf("+972597320229", "+972599999999")

    @Test
    fun parsesTheOkluteCurlIntoACorrectRequestField() {
        val e = LocalEngineer()
        val f = e.analyse(okluteCurl)
        assertEquals("POST", f.method)
        assertEquals("https://hi.oklute.com/c/phone-number-verification/resend-sms", f.url)
        assertEquals("{\"phone\":\"+972597320229\"}", f.body)
        val cookie = f.headers.first { it.key == "Cookie" }.value
        assertTrue("cookie must survive verbatim", cookie.contains("oklutehi_session=xCGgjhQnyeoYYYW0oxRfm0X526yylOI45JL1TIbM"))
        assertTrue(cookie.contains("cf_clearance=CmOUL0"))
        assertEquals("application/json", f.headers.first { it.key.equals("Content-Type", true) }.value)
        assertTrue(f.followRedirects) // -L
    }

    @Test
    fun locatesThePhoneInTheJsonBodyAndNeverTouchesTheCookie() {
        val e = LocalEngineer()
        val (f, placement) = e.placeTarget(e.analyse(okluteCurl), targets)
        assertEquals("{\"phone\":\"{{target}}\"}", f.body)
        assertTrue("placement must mention body", placement.contains("متن الطلب"))
        val cookie = f.headers.first { it.key == "Cookie" }.value
        assertFalse("cookie must NOT get the placeholder", cookie.contains("{{target}}"))
        assertTrue("original number must be gone from the template", !f.url.contains("972597320229"))
        assertTrue(f.needsPlus) // original phone started with +
    }

    @Test
    fun generatesAValidExecutableMissionScript() {
        val e = LocalEngineer()
        val (placed, _) = e.placeTarget(e.analyse(okluteCurl), targets)
        val script = e.generateScript(placed, e.criteriaFromHint(""))
        assertTrue(script.contains("function EXECUTE(target, ctx)"))
        assertTrue(script.contains("{{target}}"))
        assertTrue("script carries the full cookie", script.contains("oklutehi_session=xCGgjhQnyeoYYYW0oxRfm0X526yylOI45JL1TIbM"))
        assertTrue("script pins the method", script.contains("POST"))
        assertTrue("plus-prefix normalization present", script.contains("charAt(0) !== '+'"))
        assertTrue("checks 2xx", script.contains("res.statusCode >= 200"))
        assertTrue("returns criteria checks", script.contains("criteria: { checks: checks }"))
        assertTrue("jsonPath helper defined", script.contains("function jsonPath"))
    }

    @Test
    fun fallsBackToPatternOrKeyDetectionWhenTheNumberDiffers() {
        val e = LocalEngineer()
        // user's number list is DIFFERENT from the one inside the cURL:
        // the engineer still finds the phone slot (pattern or well-known key)
        val otherTargets = listOf("0599888777")
        val (f, placement) = e.placeTarget(e.analyse(okluteCurl), otherTargets)
        assertEquals("{\"phone\":\"{{target}}\"}", f.body)
        assertTrue("placement describes where the number goes", placement.isNotBlank())
        val cookie = f.headers.first { it.key == "Cookie" }.value
        assertFalse("cookie stays verbatim", cookie.contains("{{target}}"))
    }

    @Test
    fun parsesSuccessHintsSmartly() {
        val e = LocalEngineer()
        val c1 = e.criteriaFromHint("status=ok")
        assertEquals(1, c1.jsonRules.size)
        assertEquals("status", c1.jsonRules[0].path)
        assertEquals("ok", c1.jsonRules[0].value)
        val c2 = e.criteriaFromHint("كود 200")
        assertEquals("200", c2.statusCodes)
        val c3 = e.criteriaFromHint("sent")
        assertTrue(c3.anyTexts.contains("sent"))
        val c4 = e.criteriaFromHint("")
        assertEquals("200-299", c4.statusCodes)
    }

    @Test
    fun infersCriteriaFromARealLiveResponse() {
        val e = LocalEngineer()
        val test = ScriptOutcome(
            action = "SUCCESS",
            statusCode = 200,
            responseBody = """{"status":"ok","message":"sms sent"}""",
            checks = listOf(ScriptCheck("HTTP 200 in 2xx", true))
        )
        val inferred = e.inferCriteriaFromResponse(test, e.criteriaFromHint(""))
        assertEquals("200-299", inferred.statusCodes)
        assertTrue(inferred.jsonRules.any { it.path == "status" && it.value == "ok" })
    }

    @Test
    fun safeVariationsExhaustThenStop() {
        val e = LocalEngineer()
        val field = e.analyse(okluteCurl)
        // 403: V1..V3 inapplicable; V4 adds the missing Accept-Language -> 1 variation...
        val first = e.nextVariationFrom(field, outcome(403), 0)
        assertTrue("V4 proposes browser headers", first.variation != null && first.variation!!.title.contains("ترويسات"))
        // ...resuming from nextIndex: nothing else is safe to change
        val second = e.nextVariationFrom(field, outcome(403), first.nextIndex)
        assertEquals(null, second.variation)
    }

    private fun outcome(code: Int) = ScriptOutcome(action = "RETRY", statusCode = code, responseBody = "")
}
