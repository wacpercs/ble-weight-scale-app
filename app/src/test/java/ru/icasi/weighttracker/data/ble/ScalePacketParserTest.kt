package ru.icasi.weighttracker.data.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.icasi.weighttracker.domain.model.MeasurementSource
import java.util.UUID

class ScalePacketParserTest {

    private val wssParser = WeightScaleServiceParser()
    private val bcsParser = BodyCompositionParser()
    private val registry = ScalePacketParserRegistry()

    @Test
    fun `wss parser decodes SI kilograms packet correctly`() {
        // 75.25 kg / 0.005 = 15050 = 0x3ACA -> LE: 0xCA, 0x3A
        val payload = byteArrayOf(0x00, 0xCA.toByte(), 0x3A)
        val result = wssParser.parse(payload, "AA:BB:CC:DD:EE:01", "TestScale")

        assertNotNull(result)
        assertEquals(75.25f, result!!.weightKg, 0.01f)
        assertTrue(result.isStabilized)
        assertEquals(MeasurementSource.BLE, result.source)
    }

    @Test
    fun `wss parser decodes Imperial pounds packet and converts to kg`() {
        // 165.00 lb / 0.01 = 16500 = 0x4074 -> LE: 0x74, 0x40
        val payload = byteArrayOf(0x01, 0x74, 0x40)
        val result = wssParser.parse(payload, "AA:BB:CC:DD:EE:01", "TestScale")

        assertNotNull(result)
        assertEquals(165.0f * 0.45359237f, result!!.weightKg, 0.05f)
    }

    @Test
    fun `wss parser rejects short invalid or out-of-range packets`() {
        assertNull(wssParser.parse(byteArrayOf(0x00, 0x10), "MAC", "Name"))
        assertNull(wssParser.parse(byteArrayOf(0x00, 0xFF.toByte(), 0xFF.toByte()), "MAC", "Name"))
        // 4.0 kg (raw 800 = 0x0320) -> below 5.0 kg threshold
        assertNull(wssParser.parse(byteArrayOf(0x00, 0x20, 0x03), "MAC", "Name"))
    }

    @Test
    fun `bcs parser reads weight from dynamic offset when optional flags set`() {
        // flags: bit 1 (timestamp 7B) + bit 2 (userId 1B) + bit 9 (impedance 2B) + bit 10 (weight 2B)
        // 0x0002 | 0x0004 | 0x0200 | 0x0400 = 0x0606 -> LE: 0x06, 0x06
        val payload = ByteArray(16)
        payload[0] = 0x06
        payload[1] = 0x06
        // bytes 2..3 = body fat %, 4..10 = timestamp (7B), 11 = userId (1B), 12..13 = impedance (2B)
        // offset 14..15 = weight: 72.00 kg / 0.005 = 14400 = 0x3840 -> LE: 0x40, 0x38
        payload[14] = 0x40
        payload[15] = 0x38

        val result = bcsParser.parse(payload, "AA:BB:CC:DD:EE:02", "BodyScale")
        assertNotNull(result)
        assertEquals(72.0f, result!!.weightKg, 0.01f)
    }

    @Test
    fun `bcs parser returns null when weight flag missing or packet truncated`() {
        // Weight flag (0x0400) not set
        val noWeightFlag = byteArrayOf(0x00, 0x00, 0x10, 0x00, 0x40, 0x38)
        assertNull(bcsParser.parse(noWeightFlag, "MAC", "Name"))

        // Weight flag set (0x0400), but buffer too short
        val truncated = byteArrayOf(0x00, 0x04, 0x10, 0x00, 0x40)
        assertNull(bcsParser.parse(truncated, "MAC", "Name"))
    }

    @Test
    fun `registry dispatches by characteristic uuid and ignores unknown`() {
        val payload = byteArrayOf(0x00, 0xCA.toByte(), 0x3A)
        val parsed = registry.parse(BleConstants.WEIGHT_MEASUREMENT_CHAR_UUID, payload, "MAC", "Scale")
        assertNotNull(parsed)
        assertNull(registry.parse(UUID.randomUUID(), payload, "MAC", "Scale"))
    }
}
