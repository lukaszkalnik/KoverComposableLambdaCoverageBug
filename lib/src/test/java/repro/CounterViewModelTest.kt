package repro

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CounterViewModelTest {
    @Test
    fun `increment raises the count`() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            runTest(dispatcher) {
                val viewModel = CounterViewModel()
                viewModel.increment()
                testScheduler.runCurrent()
                assertEquals(1, viewModel.count.value)
            }
        } finally {
            Dispatchers.resetMain()
        }
        if (System.getProperty("loadComposables") != null) {
            assertEquals(1, MARKER)
            requireNotNull(LocalFlag)
            assertEquals(listOf(2), plainFunctionWithLambda(listOf(1)))
            assertEquals(1, mangledMarker)
        }
    }
}
