package com.example.howapp

import com.example.howapp.data.MiFitnessLogParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MiFitnessLogParserTest {

    @Test
    fun parsesAuthKeyMacAndBand9FromWearableLogZip() {
        val logContent = """
            2026-12-18 01:31:02 INFO [WearableManager] model=miwear.watch.n66
            2026-12-18 01:31:02 INFO [Device] {"deviceName":"Xiaomi Smart Band 9","mac":"a4:c1:38:9f:12:34","authKey":"0f1e2d3c4b5a69788796a5b4c3d2e1f0"}
        """.trimIndent()

        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("XiaomiFit.device.log"))
                zos.write(logContent.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
            baos.toByteArray()
        }

        val result = MiFitnessLogParser.parseStream(
            ByteArrayInputStream(zipBytes),
            "1797532311000log.zip"
        )

        assertTrue(result is MiFitnessLogParser.ParseResult.Success)
        val info = (result as MiFitnessLogParser.ParseResult.Success).info
        assertEquals("0f1e2d3c4b5a69788796a5b4c3d2e1f0", info.authKey)
        assertEquals("A4:C1:38:9F:12:34", info.macAddress)
        assertEquals("Xiaomi Smart Band 9", info.deviceName)
        assertEquals("1797532311000log.zip", info.pickedFileName)
    }

    @Test
    fun returnsErrorWhenNoKeyOrMacPresent() {
        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("empty.log"))
                zos.write("nothing relevant here".toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
            baos.toByteArray()
        }

        val result = MiFitnessLogParser.parseStream(
            ByteArrayInputStream(zipBytes),
            "bad.zip"
        )
        assertTrue(result is MiFitnessLogParser.ParseResult.Error)
    }
}
