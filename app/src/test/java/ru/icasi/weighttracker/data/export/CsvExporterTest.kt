package ru.icasi.weighttracker.data.export

import org.junit.Assert.assertTrue
import org.junit.Test
import ru.icasi.weighttracker.domain.model.MeasurementSource
import ru.icasi.weighttracker.domain.model.WeightRecord
import java.io.ByteArrayOutputStream
import java.time.ZoneOffset

class CsvExporterTest {

    @Test
    fun `csv exporter writes utf8 bom header and escapes notes properly`() {
        val exporter = CsvExporter(zoneId = ZoneOffset.UTC)
        val records = listOf(
            WeightRecord(
                id = 1L,
                deviceMac = "AA:BB:CC:01",
                weightKg = 75.5f,
                bmi = 23.83f,
                timestampEpochMs = 1_700_000_000_000L,
                source = MeasurementSource.BLE,
                isStabilized = true,
                note = "Утро, \"после\" пробежки"
            )
        )

        val out = ByteArrayOutputStream()
        exporter.writeToStream(records, out)
        val text = out.toString(Charsets.UTF_8.name())

        assertTrue(text.startsWith("\uFEFFid,timestamp,weight_kg,bmi,source,is_stabilized,device_mac,note"))
        assertTrue(text.contains("75.50,23.83,BLE,true,AA:BB:CC:01,\"Утро, \"\"после\"\" пробежки\""))
    }
}
