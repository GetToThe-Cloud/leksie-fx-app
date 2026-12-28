package cloud.gettothe.djfx

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Rule
import org.junit.Test

class SampleTransferQrCodeTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun transferQrCodeIsDisplayedAndAccessible() {
        composeRule.setContent {
            TransferQrCode("http://192.168.1.156:39179/0123456789abcdef0123456789abcdef/")
        }

        composeRule.onNodeWithTag("transfer-qr-code")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("QR code for the temporary sample upload link")
    }
}
