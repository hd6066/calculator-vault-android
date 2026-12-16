@file:OptIn(ExperimentalFoundationApi::class)

package com.calculator.app.ui.calculator

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import com.calculator.app.calc.ResultForms
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculator.app.AppViewModel
import com.calculator.app.calc.NumberFormatter
import com.calculator.app.ui.theme.CalcPalette
import com.calculator.app.ui.theme.LocalCalcPalette
import java.util.Locale

private val LocalTap = compositionLocalOf<() -> Unit> { {} }

private enum class KeyStyle { NUMBER, FUNC, OPERATOR, AC, EQUALS }
private class KeySpec(val label: String, val desc: String, val style: KeyStyle, val onClick: () -> Unit)

@Composable
fun CalculatorScreen(vm: AppViewModel, onOpenHistory: () -> Unit, onOpenMenu: () -> Unit) {
    val p = LocalCalcPalette.current
    val haptic = LocalHapticFeedback.current
    val tap: () -> Unit = {
        if (vm.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    CompositionLocalProvider(LocalTap provides tap) {
        BoxWithConstraints(Modifier.fillMaxSize().background(p.bg).systemBarsPadding()) {
            val landscape = maxWidth > maxHeight
            val compact = maxHeight < 680.dp
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                Toolbar(onOpenHistory, onOpenMenu)
                if (landscape) {
                    LandscapeBody(vm, Modifier.weight(1f).padding(bottom = 12.dp))
                } else {
                    PortraitBody(vm, compact, Modifier.weight(1f).padding(bottom = 12.dp))
                }
            }
        }
    }
}

@Composable
private fun Toolbar(onHistory: () -> Unit, onMenu: () -> Unit) {
    val p = LocalCalcPalette.current
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        IconButton(onClick = onHistory) { Icon(Icons.Outlined.History, "Calculation history", tint = p.secondaryText) }
        IconButton(onClick = onMenu) { Icon(Icons.Filled.MoreVert, "Open menu", tint = p.secondaryText) }
    }
}

@Composable
private fun PortraitBody(vm: AppViewModel, compact: Boolean, modifier: Modifier) {
    val rowH = if (compact) 30.dp else 36.dp
    Column(modifier) {
        CalcDisplay(vm, 1f, Modifier.weight(1f).fillMaxWidth())
        ControlRow(vm, showScientificToggle = true)
        AnimatedVisibility(visible = vm.scientificExpanded) {
            SciGrid(vm, rowH, Modifier.padding(bottom = 10.dp))
        }
        Keypad(vm, Modifier.weight(1.7f).fillMaxWidth())
    }
}

@Composable
private fun LandscapeBody(vm: AppViewModel, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(0.9f).fillMaxHeight()) {
            CalcDisplay(vm, 0.65f, Modifier.weight(1f).fillMaxWidth())
            ControlRow(vm, showScientificToggle = false)
        }
        SciGrid(vm, null, Modifier.weight(1f).fillMaxHeight())
        Keypad(vm, Modifier.weight(1.1f).fillMaxHeight())
    }
}

@Composable
private fun CalcDisplay(vm: AppViewModel, scale: Float, modifier: Modifier) {
    val p = LocalCalcPalette.current
    val locale = Locale.getDefault()
    val st = vm.calc
    var showForms by remember { mutableStateOf(false) }
    val shown = NumberFormatter.prettify(st.expression, locale)
    val base = when {
        shown.length <= 9 -> 64
        shown.length <= 14 -> 50
        shown.length <= 22 -> 40
        else -> 32
    }.toFloat()
    val size = (base * scale).sp
    val secondary = st.error ?: st.preview.takeIf { it.isNotEmpty() }?.let { NumberFormatter.prettify(it, locale) } ?: ""
    val forms = if (st.error == null) st.forms else null

    Box(modifier, contentAlignment = Alignment.BottomEnd) {
        if (vm.memory != null) {
            Text(
                "M", color = p.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 4.dp),
            )
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState(), reverseScrolling = true), horizontalAlignment = Alignment.End) {
            Text(
                if (shown.isEmpty()) "0" else shown,
                color = if (shown.isEmpty()) p.secondaryText else p.displayText,
                fontSize = size, lineHeight = size * 1.1f, fontWeight = FontWeight.Light,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth().clickable(enabled = forms != null) { showForms = true },
            )
            Text(
                secondary.ifEmpty { " " },
                color = if (st.error != null) p.error else p.secondaryText,
                fontSize = (26 * scale).sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth(),
            )
            if (forms != null) FormChips(forms, vm.showFractionForm, vm.showScientificForm)
        }
    }
    if (showForms && forms != null) {
        FormsDialog(decimal = if (st.justEvaluated) st.expression else st.preview, f = forms, onDismiss = { showForms = false })
    }
}

/** Small chips under the result: the same answer as a fraction and in scientific notation. Tap the result for all forms. */
@Composable
private fun FormChips(f: ResultForms, showFraction: Boolean, showScientific: Boolean) {
    val fraction = if (showFraction) f.fraction else null
    if (fraction == null && !showScientific) return
    Row(
        Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (fraction != null) FormChip("Fraction", (if (f.approximate) "≈ " else "") + fraction)
        if (showScientific) FormChip("Sci", f.scientific)
    }
}

@Composable
private fun FormChip(label: String, value: String) {
    val p = LocalCalcPalette.current
    Row(
        Modifier.background(p.keySci, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = p.secondaryText, fontSize = 11.sp)
        Spacer(Modifier.width(6.dp))
        Text(value, color = p.keySciText, fontSize = 14.sp)
    }
}

@Composable
private fun FormsDialog(decimal: String, f: ResultForms, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val ctx = LocalContext.current
    fun copy(text: String) {
        clipboard.setText(AnnotatedString(text.replace('−', '-')))
        Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
    }
    // label, text shown, text copied
    val rows = buildList {
        add(Triple("Decimal", decimal, decimal))
        f.mixed?.let { add(Triple("Mixed number", it, it)) }
        f.improper?.let { add(Triple(if (f.approximate) "Fraction (approximate)" else "Fraction", it, it)) }
        f.repeating?.let { if (it != decimal) add(Triple("Repeating decimal", it, it)) }
        add(Triple("Scientific", f.scientific, f.scientificPlain))
        add(Triple("E notation", f.eNotation, f.eNotation))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Result in other forms") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { (label, shownText, copyText) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(shownText, style = MaterialTheme.typography.bodyLarge)
                        }
                        IconButton(onClick = { copy(copyText) }) { Icon(Icons.Outlined.ContentCopy, "Copy $label") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun ControlRow(vm: AppViewModel, showScientificToggle: Boolean) {
    val p = LocalCalcPalette.current
    Row(Modifier.fillMaxWidth().height(48.dp).padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (showScientificToggle) {
            KeyCell(
                Modifier.height(36.dp).widthIn(min = 56.dp), RoundedCornerShape(50), p.keySci, p.keySciText,
                if (vm.scientificExpanded) "Hide scientific keypad" else "Show scientific keypad",
                onClick = vm::toggleScientific,
            ) {
                Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Scientific", color = p.keySciText, fontSize = 13.sp)
                    Icon(
                        if (vm.scientificExpanded) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                        null, Modifier.size(18.dp), tint = p.keySciText,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
        }
        KeyCell(
            Modifier.height(36.dp).widthIn(min = 56.dp), RoundedCornerShape(50), p.keySci, p.accent,
            "Angle unit ${vm.angle.name}, tap to switch", onClick = vm::toggleAngle,
        ) { Text(vm.angle.name, color = p.accent, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp)) }
        Spacer(Modifier.weight(1f))
        KeyCell(
            Modifier.size(48.dp), CircleShape, Color.Transparent, p.accent,
            "Backspace. Long press to clear all", onClick = vm::backspace, onLongClick = vm::clearAll,
        ) { Icon(Icons.AutoMirrored.Filled.Backspace, null, tint = p.accent) }
    }
}

@Composable
private fun SciGrid(vm: AppViewModel, rowHeight: Dp?, modifier: Modifier = Modifier) {
    val p = LocalCalcPalette.current
    fun f(label: String, desc: String, token: String) = KeySpec(label, desc, KeyStyle.FUNC) { vm.onFunction(token) }
    val rows = listOf(
        listOf(f("sin", "Sine", "sin("), f("cos", "Cosine", "cos("), f("tan", "Tangent", "tan("),
            KeySpec("π", "Pi", KeyStyle.FUNC) { vm.onConstant("π") },
            KeySpec("e", "Euler's number", KeyStyle.FUNC) { vm.onConstant("e") }),
        listOf(f("sin⁻¹", "Inverse sine", "asin("), f("cos⁻¹", "Inverse cosine", "acos("), f("tan⁻¹", "Inverse tangent", "atan("),
            f("ln", "Natural log", "ln("), f("log", "Log base 10", "log(")),
        listOf(f("√", "Square root", "√("), KeySpec("x²", "Square", KeyStyle.FUNC) { vm.onSquare() },
            KeySpec("x³", "Cube", KeyStyle.FUNC) { vm.onCube() },
            KeySpec("xʸ", "Power", KeyStyle.FUNC) { vm.onOperator('^') },
            KeySpec("1/x", "Reciprocal", KeyStyle.FUNC) { vm.onReciprocal() }),
        listOf(KeySpec("n!", "Factorial", KeyStyle.FUNC) { vm.onPostfix('!') }, f("|x|", "Absolute value", "abs("),
            KeySpec("EXP", "Times ten to the power (type 1.5 EXP 3 for 1500)", KeyStyle.FUNC) { vm.onExp() },
            KeySpec("10ˣ", "Ten to the power", KeyStyle.FUNC) { vm.onTenPower() },
            KeySpec("eˣ", "e to the power", KeyStyle.FUNC) { vm.onEPower() }),
        listOf(KeySpec("Ans", "Last answer", KeyStyle.FUNC) { vm.onAns() },
            KeySpec("MR", "Memory recall", KeyStyle.FUNC) { vm.onMemRecall() },
            KeySpec("M+", "Add to memory", KeyStyle.FUNC) { vm.onMemAdd() },
            KeySpec("M−", "Subtract from memory", KeyStyle.FUNC) { vm.onMemSub() },
            KeySpec("MC", "Clear memory", KeyStyle.FUNC) { vm.onMemClear() }),
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(
                Modifier.fillMaxWidth().then(if (rowHeight != null) Modifier.height(rowHeight) else Modifier.weight(1f)),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEach { k ->
                    KeyCell(Modifier.weight(1f).fillMaxHeight(), RoundedCornerShape(50), p.keySci, p.keySciText, k.desc, k.onClick) {
                        Text(k.label, color = p.keySciText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

private fun colorsFor(style: KeyStyle, p: CalcPalette): Pair<Color, Color> = when (style) {
    KeyStyle.NUMBER -> p.keyNumber to p.keyNumberText
    KeyStyle.FUNC -> p.keyNumber to p.accent
    KeyStyle.OPERATOR -> p.keyOp to p.keyOpText
    KeyStyle.AC -> p.keyAc to p.keyAcText
    KeyStyle.EQUALS -> p.keyEq to p.keyEqText
}

@Composable
private fun Keypad(vm: AppViewModel, modifier: Modifier) {
    val p = LocalCalcPalette.current
    fun d(c: Char) = KeySpec(c.toString(), "Digit $c", KeyStyle.NUMBER) { vm.onDigit(c) }
    fun op(sym: Char, name: String) = KeySpec(sym.toString(), name, KeyStyle.OPERATOR) { vm.onOperator(sym) }
    val rows = listOf(
        listOf(KeySpec("AC", "All clear", KeyStyle.AC) { vm.clearAll() },
            KeySpec("( )", "Parentheses", KeyStyle.FUNC) { vm.onParen() },
            KeySpec("%", "Percent", KeyStyle.FUNC) { vm.onPostfix('%') },
            op('÷', "Divide")),
        listOf(d('7'), d('8'), d('9'), op('×', "Multiply")),
        listOf(d('4'), d('5'), d('6'), op('−', "Subtract")),
        listOf(d('1'), d('2'), d('3'), op('+', "Add")),
        listOf(KeySpec("±", "Toggle sign", KeyStyle.FUNC) { vm.onToggleSign() }, d('0'),
            KeySpec(".", "Decimal point", KeyStyle.NUMBER) { vm.onDecimal() },
            KeySpec("=", "Equals", KeyStyle.EQUALS) { vm.onEquals() }),
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k ->
                    val (container, content) = colorsFor(k.style, p)
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        KeyCell(Modifier.aspectRatio(1f, matchHeightConstraintsFirst = true), CircleShape, container, content, k.desc, k.onClick) {
                            Text(k.label, color = content, fontSize = if (k.label.length > 1) 24.sp else 30.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

/** One pressable key: spring scale + colour feedback, light haptic tick, accessible label. */
@Composable
private fun KeyCell(
    modifier: Modifier,
    shape: Shape,
    container: Color,
    content: Color,
    a11y: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    body: @Composable () -> Unit,
) {
    val tap = LocalTap.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.90f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "keyScale",
    )
    val bg by animateColorAsState(if (pressed) lerp(container, content, 0.18f) else container, tween(90), label = "keyBg")
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(bg)
            .semantics { contentDescription = a11y }
            .combinedClickable(
                interactionSource = source, indication = null, role = Role.Button,
                onLongClick = onLongClick, onClick = { tap(); onClick() },
            ),
        contentAlignment = Alignment.Center,
    ) { body() }
}
