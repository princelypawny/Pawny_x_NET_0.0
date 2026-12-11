package com.pawny.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UdpDnsProbeTest {
    @Test fun dnsQueryContainsRequestedTransactionIdAndQuestion() {
        val id = 0x4a2b
        val query = UdpDnsProbe.buildQuery(id)
        assertEquals(0x4a, query[0].toInt() and 0xff)
        assertEquals(0x2b, query[1].toInt() and 0xff)
        assertEquals(1, query[5].toInt() and 0xff)
        assertEquals(29, query.size)
    }

    @Test fun onlyMatchingDnsResponseIsAccepted() {
        val id = 0x1234
        val response = UdpDnsProbe.buildQuery(id)
        response[2] = (response[2].toInt() or 0x80).toByte()
        assertTrue(UdpDnsProbe.isDnsResponse(response, response.size, id))
        assertFalse(UdpDnsProbe.isDnsResponse(response, response.size, 0x4321))
        assertFalse(UdpDnsProbe.isDnsResponse(response, 11, id))
        response[2] = 0
        assertFalse(UdpDnsProbe.isDnsResponse(response, response.size, id))
    }
}
