package cloud.gettothe.djfx

import androidx.activity.result.contract.ActivityResultContracts
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

class SampleDocumentPickerIntentTest {
    @Test
    fun pickerAllowsGenericDocumentMimeTypes() {
        val intent = ActivityResultContracts.OpenDocument().createIntent(
            InstrumentationRegistry.getInstrumentation().targetContext,
            sampleAudioPickerMimeTypes,
        )

        assertEquals("*/*", intent.type)
    }
}
