package repro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch

/** Referenced from a test only to load this file's class. */
const val MARKER = 1

@Composable
fun RememberLambda(): Int {
    val value = remember { 41 + 1 }
    return value
}

@Composable
fun OnPlacedLambda() {
    var position by remember { mutableStateOf<Offset?>(null) }
    Box(
        modifier = Modifier.onPlaced { position = it.positionInRoot() },
    )
}

@Composable
fun OffsetLambda(x: Int) {
    Box(
        modifier = Modifier.offset { IntOffset(x = x, y = 0) },
    )
}

@Composable
fun GraphicsLayerLambda(a: Float) {
    Box(
        modifier = Modifier.graphicsLayer { alpha = a },
    )
}

@Composable
fun DrawWithContentLambda() {
    Box(
        modifier = Modifier.drawWithContent { drawContent() },
    )
}

@Composable
fun LaunchedEffectLambda() {
    val anim = remember { Animatable(initialValue = 0f) }
    LaunchedEffect(Unit) {
        anim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 100),
        )
        launch { anim.snapTo(0f) }
    }
}

@Composable
fun CallbackLambda(onDone: (Int) -> Unit) {
    Child(onClick = { onDone(1) })
}

@Composable
fun EmptyCallbackLambda() {
    Child(onClick = { })
}

@Composable
fun InlineColumnRowBox(text: String) {
    Column {
        Row {
            Box {
                Child(onClick = { println(text) })
            }
        }
    }
}

@Composable
private fun Child(onClick: () -> Unit) {
    Box(modifier = Modifier.offset { IntOffset(x = if (onClick == {}) 1 else 0, y = 0) })
}

@Preview
@Composable
private fun AllPreview() {
    Column {
        CallbackLambda(onDone = { })
        EmptyCallbackLambda()
        InlineColumnRowBox(text = "a")
    }
}

/** Not a composable: a lambda here must stay in the report (control). */
fun plainFunctionWithLambda(list: List<Int>): List<Int> = list.map { it * 2 }
