package repro

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp

/** Read by the plain JVM test with -PloadComposables, so that the test loads this class. */
val mangledMarker = 1

// The Dp parameter (an inline class) makes Kotlin compile this as `MangledLambdas-<hash>`,
// its lambdas as `MangledLambdas_<hash>$lambda$…`
@Composable
fun MangledLambdas(size: Dp) {
    Box(
        modifier = Modifier
            .graphicsLayer {
                alpha = 0.5f
                translationX = size.value
            }
            .drawBehind { drawRect(Color.Red) },
    )
}
