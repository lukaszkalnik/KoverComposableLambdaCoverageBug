package repro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

val LocalFlag = compositionLocalOf { false }

@Composable
fun MlRemember(): Int {
    val value = remember {
        val a = 41
        a + 1
    }
    return value
}

@Composable
fun MlOnSizeChanged() {
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier = Modifier
            .onSizeChanged {
                size = it
            },
    )
}

@Composable
fun MlOffset(x: Int) {
    Box(
        modifier = Modifier.offset {
            val y = x * 2
            IntOffset(x = x, y = y)
        },
    )
}

@Composable
fun MlGraphicsLayer(a: Float) {
    Box(
        modifier = Modifier.graphicsLayer {
            alpha = a
            scaleX = a
        },
    )
}

@Composable
fun MlDrawWithContent() {
    Box(
        modifier = Modifier.drawWithContent {
            drawContent()
            drawContent()
        },
    )
}

@Composable
fun MlLaunchedEffect() {
    val anim = remember { Animatable(initialValue = 0f) }
    LaunchedEffect(Unit) {
        anim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 100),
        )
    }
}

@Composable
fun MlCallback(onDone: (Int) -> Unit) {
    Wrapper(
        onClick = {
            onDone(1)
        },
    )
}

/** A non-inline composable with a composable content lambda, like a theme. */
@Composable
fun Theme(content: @Composable () -> Unit) {
    Column {
        content()
    }
}

@Composable
private fun Wrapper(onClick: () -> Unit) {
    Box(modifier = Modifier.offset { IntOffset(x = if (onClick == {}) 1 else 0, y = 0) })
}

@Preview
@Composable
private fun MlPreview() {
    CompositionLocalProvider(LocalFlag provides false) {
        Theme {
            MlCallback(
                onDone = {}
            )
            Wrapper(
                onClick = { }
            )
        }
    }
}

@Preview
@Composable
private fun CapturingPreview(@PreviewParameter(IntProvider::class) value: Int) {
    CompositionLocalProvider(LocalFlag provides true) {
        Theme {
            MlOffset(
                x = value,
            )
            Wrapper(
                onClick = {
                    println(value)
                },
            )
        }
    }
}

private class IntProvider : PreviewParameterProvider<Int> {
    override val values = sequenceOf(1)
}
