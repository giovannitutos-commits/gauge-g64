package br.com.frenchdiag.gauge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class ProfileDataTest {
    private fun profile(): String {
        val header = "G5 0 0 0 0 0 0 0 0 1"
        val row = (listOf("1", "0") + List(3) {
            listOf("0", "0", "8000", "0", "0", "0", "0")
        }.flatten()).joinToString(" ")
        return (listOf(header) + List(10) { row }).joinToString("\n") + "\n"
    }

    @Test
    fun namedProfilesRoundTrip() {
        val profiles = listOf(SavedProfile("id-1", "Estrada", profile(), 1234L))
        assertEquals(profiles, ProfileStore.decode(ProfileStore.encode(profiles)))
    }

    @Test
    fun diffSummarizesChangedMetricAndNoChanges() {
        val original = profile()
        val changed = original.replaceFirst("1 0 0 0 8000", "1 0 1 0 8000")
        val names = listOf("rpm", "turbo")

        assertTrue(summarizeProfileChanges(original, changed, names).contains("Tela 1"))
        assertTrue(summarizeProfileChanges(original, changed, names).contains("rpm → turbo"))
        assertTrue(summarizeProfileChanges(original, original, names).contains("Nenhuma alteração"))
    }

    @Test
    fun diffExplainsMissingGaugeBaseline() {
        assertTrue(summarizeProfileChanges(null, profile(), emptyList()).contains("Leia as configurações"))
    }
}
