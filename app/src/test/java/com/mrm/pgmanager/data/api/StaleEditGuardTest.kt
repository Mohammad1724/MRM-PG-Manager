package com.mrm.pgmanager.data.api

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class StaleEditGuardTest {

    @Test fun `untouched fields take the fresh server value`() {
        val initial = JSONObject("""{"name":"a","note":"old","limit":1}""")
        val latest = JSONObject("""{"name":"a","note":"web edit","limit":1}""")
        val requested = JSONObject("""{"name":"b","note":"old","limit":1}""")
        val merged = StaleEditGuard.merge(initial, latest, requested)
        assertEquals("b", merged.getString("name"))
        assertEquals("web edit", merged.getString("note"))
    }

    @Test fun `field changed on both sides conflicts`() {
        val initial = JSONObject("""{"name":"a"}""")
        val latest = JSONObject("""{"name":"web"}""")
        val requested = JSONObject("""{"name":"app"}""")
        val error = assertThrows(StaleEditException::class.java) {
            StaleEditGuard.merge(initial, latest, requested)
        }
        assertEquals(listOf("name"), error.fields)
    }

    @Test fun `same change on both sides is fine`() {
        val merged = StaleEditGuard.merge(
            JSONObject("""{"name":"a"}"""),
            JSONObject("""{"name":"b"}"""),
            JSONObject("""{"name":"b"}""")
        )
        assertEquals("b", merged.getString("name"))
    }

    @Test fun `new key not in snapshot passes through`() {
        val merged = StaleEditGuard.merge(
            JSONObject("""{"name":"a"}"""),
            JSONObject("""{"name":"a"}"""),
            JSONObject("""{"name":"a","password":"secret123456"}""")
        )
        assertEquals("secret123456", merged.getString("password"))
    }

    @Test fun `dropped key changed on server conflicts`() {
        assertThrows(StaleEditException::class.java) {
            StaleEditGuard.merge(
                JSONObject("""{"name":"a","extra":{"method":"x"}}"""),
                JSONObject("""{"name":"a","extra":{"method":"y"}}"""),
                JSONObject("""{"name":"b"}""")
            )
        }
    }

    @Test fun `numbers and key order do not false-conflict`() {
        val merged = StaleEditGuard.merge(
            JSONObject("""{"a":1,"b":2}"""),
            JSONObject("""{"b":2.0,"a":1}"""),
            JSONObject("""{"a":1,"b":3}""")
        )
        assertEquals(3, merged.getInt("b"))
    }

    @Test fun `requireUnchanged reports changed fields only`() {
        val error = assertThrows(StaleEditException::class.java) {
            StaleEditGuard.requireUnchanged(
                JSONObject("""{"name":"a","used":1}"""),
                JSONObject("""{"name":"b","used":99}"""),
                listOf("name")
            )
        }
        assertEquals(listOf("name"), error.fields)
    }
}
