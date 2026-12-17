package repro

import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RenderTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun renders_some_composables() {
        rule.setContent {
            Theme {
                MlOnSizeChanged()
                MlCallback(onDone = {})
                OnPlacedLambda()
                CallbackLambda(onDone = {})
            }
        }
        rule.waitForIdle()
    }
}
