package ru.icasi.weighttracker.data.ble

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.icasi.weighttracker.domain.model.MeasurementSource
import ru.icasi.weighttracker.domain.model.ScaleCommand

class Pv26kProtocolCodecTest {

    @Test
    fun `parses valid PV-26K stabilized frame with tare and battery`() {
        val raw = "G=+075.40,T=+002.10,N=+073.30,B=+000084,_,z,t,_,s;\r\n"
        val measurement = Pv26kProtocolCodec.parseFrame(
            rawFrame = raw,
            deviceMac = "11:22:33:44:55:66",
            deviceName = "ПВ-26К",
            source = MeasurementSource.BLE
        )

        assertNotNull(measurement)
        val parsed = measurement!!
        assertEquals(73.30f, parsed.weightKg, 0.001f)
        assertTrue(parsed.isStabilized)
        val telemetry = parsed.telemetry
        assertNotNull(telemetry)
        assertEquals(75.40f, telemetry!!.grossKg, 0.001f)
        assertEquals(2.10f, telemetry.tareKg, 0.001f)
        assertEquals(73.30f, telemetry.netKg, 0.001f)
        assertEquals(84, telemetry.batteryPercent)
        assertFalse(telemetry.isOverload)
        assertTrue(telemetry.isZero)
        assertTrue(telemetry.isTareActive)
        assertFalse(telemetry.isHoldActive)
    }

    @Test
    fun `parses uppercase flags negative net and marks overload unstable`() {
        val raw = "G=+151.00,T=+005.50,N=-001.20,B=+000100,O,_,T,H,S;"
        val parsed = Pv26kProtocolCodec.parseFrame(
            rawFrame = raw,
            deviceMac = "AA:BB:CC:DD:EE:FF",
            deviceName = "ПВ-26К",
            source = MeasurementSource.BLE
        )!!

        assertEquals(-1.20f, parsed.weightKg, 0.001f)
        assertFalse(parsed.isStabilized)
        val telemetry = parsed.telemetry!!
        assertEquals(100, telemetry.batteryPercent)
        assertTrue(telemetry.isOverload)
        assertFalse(telemetry.isZero)
        assertTrue(telemetry.isTareActive)
        assertTrue(telemetry.isHoldActive)
    }

    @Test
    fun `enforces 7-byte field length and zero after sign rule when no decimal point`() {
        assertEquals(100f, Pv26kProtocolCodec.parseDataField("+000100")!!, 0.001f)
        assertEquals(-12.34f, Pv26kProtocolCodec.parseDataField("-012.34")!!, 0.001f)
        assertNull(Pv26kProtocolCodec.parseDataField("+100000"))
        assertNull(Pv26kProtocolCodec.parseDataField("+000.0"))
        assertNull(Pv26kProtocolCodec.parseDataField("000.00"))
        assertNull(Pv26kProtocolCodec.parseDataField("+00..00"))
    }

    @Test
    fun `rejects malformed PV-26K frames`() {
        assertNull(
            Pv26kProtocolCodec.parseFrame(
                rawFrame = "G=+070.00,T=+000.00,N=+070.00,B=+000100,_,_,_,_",
                deviceMac = "AA:BB",
                deviceName = "ПВ-26К",
                source = MeasurementSource.BLE
            )
        )
        assertNull(
            Pv26kProtocolCodec.parseFrame(
                rawFrame = "G=+070.00,T=+000.00,N=+070.00,B=+100000,_,_,_,_,s;",
                deviceMac = "AA:BB",
                deviceName = "ПВ-26К",
                source = MeasurementSource.BLE
            )
        )
        assertNull(
            Pv26kProtocolCodec.parseFrame(
                rawFrame = "G=+070.00,T=+000.00,N=+070.00,B=+000100,x,_,_,_,s;",
                deviceMac = "AA:BB",
                deviceName = "ПВ-26К",
                source = MeasurementSource.BLE
            )
        )
    }

    @Test
    fun `formatFrame round-trips cleanly through parseFrame`() {
        val frame = Pv26kProtocolCodec.formatFrame(
            grossKg = 80.50f,
            tareKg = 1.50f,
            netKg = 79.00f,
            batteryPercent = 92,
            isOverload = false,
            isZero = false,
            isTare = true,
            isHold = true,
            isStable = true
        )
        assertEquals("G=+080.50,T=+001.50,N=+079.00,B=+000092,_,_,t,h,s;\r\n", frame)

        val reparsed = Pv26kProtocolCodec.parseFrame(
            rawFrame = frame,
            deviceMac = "00:11",
            deviceName = "ПВ-26К",
            source = MeasurementSource.SIMULATOR
        )!!
        assertEquals(79.00f, reparsed.weightKg, 0.001f)
        val telemetry = reparsed.telemetry!!
        assertEquals(92, telemetry.batteryPercent)
        assertTrue(telemetry.isTareActive)
        assertTrue(telemetry.isHoldActive)
        assertTrue(reparsed.isStabilized)
    }

    @Test
    fun `encodes all 5 terminal commands with optional CRLF`() {
        val expectedRaw = mapOf(
            ScaleCommand.REQUEST_WEIGHT to "MSV?;",
            ScaleCommand.SET_ZERO to "SET_ZERO;",
            ScaleCommand.SET_TARE to "SET_TARE;",
            ScaleCommand.SET_HOLD to "SET_HOLD;",
            ScaleCommand.POWER_OFF to "PWR_OFF;"
        )
        expectedRaw.forEach { (cmd, rawText) ->
            assertArrayEquals(
                rawText.toByteArray(Charsets.US_ASCII),
                Pv26kProtocolCodec.encodeCommand(cmd, appendCrLf = false)
            )
            assertArrayEquals(
                "$rawText\r\n".toByteArray(Charsets.US_ASCII),
                Pv26kProtocolCodec.encodeCommand(cmd, appendCrLf = true)
            )
        }
    }

    @Test
    fun `frame buffer reassembles fragmented byte chunks across semicolon and CRLF`() {
        val buffer = Pv26kFrameBuffer()
        val firstChunk = "G=+072.50,T=+000.00,".toByteArray(Charsets.US_ASCII)
        val secondChunk = "N=+072.50,B=+000100,_,_,_,_,s;\r\nG=+073.00,".toByteArray(Charsets.US_ASCII)
        val thirdChunk = "T=+000.00,N=+073.00,B=+000099,_,z,_,_,s;\n".toByteArray(Charsets.US_ASCII)

        assertTrue(buffer.append(firstChunk).isEmpty())
        val framesAfterSecond = buffer.append(secondChunk)
        assertEquals(1, framesAfterSecond.size)
        assertEquals("G=+072.50,T=+000.00,N=+072.50,B=+000100,_,_,_,_,s", framesAfterSecond[0])

        val framesAfterThird = buffer.append(thirdChunk)
        assertEquals(1, framesAfterThird.size)
        assertEquals("G=+073.00,T=+000.00,N=+073.00,B=+000099,_,z,_,_,s", framesAfterThird[0])
    }
}
