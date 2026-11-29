package com.hereliesaz.magnom.data

import com.hereliesaz.magnom.core.F2f
import com.hereliesaz.magnom.core.TrackCodec
import com.hereliesaz.magnom.core.TrackFormat
import com.hereliesaz.magnom.core.Wav
import com.hereliesaz.magnom.domain.Card
import com.hereliesaz.magnom.domain.CardRepository
import com.hereliesaz.magnom.ui.RawAnalyzerViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private class MemoryRepo : CardRepository {
    private val state = MutableStateFlow<List<Card>>(emptyList())
    override val cards: StateFlow<List<Card>> = state
    override fun get(id: String) = state.value.firstOrNull { it.id == id }
    override suspend fun upsert(card: Card) { state.value = state.value.filterNot { it.id == card.id } + card }
    override suspend fun delete(id: String) { state.value = state.value.filterNot { it.id == id } }
}

class ImportExportTest {

    @Test fun recorded_swipe_wav_fills_the_analyzer_track() {
        val track2 = TrackCodec.generateTrack2("4111111111111111", "3012", "101")
        val wav = Wav.encode(F2f.trackToPcm(track2, TrackFormat.TRACK2))
        val vm = RawAnalyzerViewModel(MemoryRepo())
        vm.importWav(wav)
        assertEquals(track2, vm.state.value.track2)
        assertTrue(vm.state.value.track2Valid)
        assertEquals(null, vm.state.value.error)
    }

    @Test fun unreadable_recording_reports_an_error_instead_of_crashing() {
        val vm = RawAnalyzerViewModel(MemoryRepo())
        vm.importWav(ByteArray(10))
        assertNotNull(vm.state.value.error)
        vm.importWav(Wav.encode(FloatArray(4_000))) // silence: valid WAV, no swipe
        assertEquals("No readable swipe found in that recording", vm.state.value.error)
    }

    @Test fun backup_exported_then_imported_restores_with_the_password() = runTest {
        val json = Json { ignoreUnknownKeys = true }
        val source = MemoryRepo().also {
            it.upsert(Card.fromFields("1", "Visa", "4111111111111111", "DOE/JOHN", "3012", "101").getOrThrow())
        }
        val backups = DefaultBackups(source, json, Files.createTempDirectory("mn-src").toFile())
        val name = backups.create("correct horse").getOrThrow()
        val bytes = backups.export(name).getOrThrow()

        // A different "device": fresh repo, fresh folder.
        val target = MemoryRepo()
        val other = DefaultBackups(target, json, Files.createTempDirectory("mn-dst").toFile())
        val imported = other.import(bytes).getOrThrow()
        assertEquals(1, other.restore(imported, "correct horse").getOrThrow())
        assertEquals("Visa", target.cards.value.single().label)
        assertTrue(other.restore(imported, "wrong password").isFailure)
    }

    @Test fun import_rejects_files_that_are_not_backups() = runTest {
        val backups = DefaultBackups(MemoryRepo(), Json, Files.createTempDirectory("mn").toFile())
        assertTrue(backups.import("hello".encodeToByteArray()).isFailure)
        assertTrue(backups.import(ByteArray(0)).isFailure)
        assertTrue(backups.export("../../etc/passwd").isFailure)
    }
}
