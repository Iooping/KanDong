package com.josh.kandong

import org.junit.Assert.*
import org.junit.Test

class AuthTest {

    @Test fun validation() {
        assertNull(AuthValidation.nameError("Mei"))
        assertNotNull(AuthValidation.nameError(" "))
        assertNull(AuthValidation.emailError("a.b@example.com"))
        assertNotNull(AuthValidation.emailError("not-an-email"))
        assertNull(AuthValidation.passwordError("abcd1234"))
        assertNotNull(AuthValidation.passwordError("short1"))
        assertNotNull(AuthValidation.passwordError("onlyletters"))
    }

    @Test fun friendlyErrors() {
        assertTrue(AuthValidation.friendlyError("EMAIL_EXISTS")
            .contains("already has an account"))
        assertTrue(AuthValidation.friendlyError("INVALID_PASSWORD")
            .contains("doesn't match"))
        assertTrue(AuthValidation.friendlyError("OPERATION_NOT_ALLOWED")
            .contains("KanDong"))
        assertTrue(AuthValidation.friendlyError(null)
            .contains("try again"))
    }

    @Test fun profileDocumentIsAccountOnly() {
        val json = AuthValidation.profileDocumentJson(
            name = "Mei \"M\"", email = "mei@example.com",
            createdAtIso = "2027-01-01T00:00:00.000Z",
            lastActiveAtIso = "2027-01-01T00:00:00.000Z",
            appVersion = "0.10-public", provider = "google")
        assertTrue(json.contains("\"app\":{\"stringValue\":\"kandong\"}"))
        assertTrue(json.contains("\"consent\":{\"booleanValue\":true}"))
        assertTrue(json.contains("\"provider\":{\"stringValue\":\"google\"}"))
        assertTrue(json.contains("Mei \\\"M\\\"")) // escaped
        // No private scan content is ever in the profile document.
        for (field in listOf("scan", "history", "saved", "photo",
            "ocr", "text", "word")) {
            assertFalse("leaks $field", json.contains("\"$field\""))
        }
    }

    @Test fun idpPostBody() {
        val body = AuthValidation.idpPostBody(
            "google.com", "id_token", "a+b/c=")
        assertTrue(body.startsWith("id_token=a%2Bb%2Fc%3D"))
        assertTrue(body.contains("providerId=google.com"))
    }

    @Test fun updateCheckParseAndCompare() {
        val info = UpdateCheck.parse(
            """{"versionCode": 11, "versionName": "0.11",
               "url": "https://github.com/Iooping/KanDong/releases",
               "notes": "Faster scan"}""")!!
        assertEquals(11, info.versionCode)
        assertEquals("0.11", info.versionName)
        assertTrue(UpdateCheck.shouldShow(info, 10, 0))
        assertFalse(UpdateCheck.shouldShow(info, 11, 0)) // up to date
        assertFalse(UpdateCheck.shouldShow(info, 10, 11)) // dismissed
        assertFalse(UpdateCheck.shouldShow(null, 10, 0))
        // Defaults + safety: no url -> releases page; http rejected.
        assertEquals(UpdateCheck.DEFAULT_RELEASE_URL,
            UpdateCheck.parse("""{"versionCode": 12}""")!!.url)
        assertNull(UpdateCheck.parse(
            """{"versionCode": 12, "url": "http://evil.example/x"}"""))
        assertNull(UpdateCheck.parse("""{"versionName": "x"}"""))
        assertNull(UpdateCheck.parse("not json"))
    }
}
