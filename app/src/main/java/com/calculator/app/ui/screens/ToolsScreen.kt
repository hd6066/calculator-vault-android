@file:OptIn(ExperimentalMaterial3Api::class)

package com.calculator.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.calculator.app.calc.Discount
import com.calculator.app.calc.Emi
import com.calculator.app.calc.Gst
import com.calculator.app.calc.Money
import com.calculator.app.calc.NumberFormatter
import com.calculator.app.calc.Percent
import com.calculator.app.calc.Units
import com.calculator.app.ui.components.ScreenScaffold
import com.calculator.app.ui.theme.LocalCalcPalette
import java.math.BigDecimal

/** Everyday calculators next to the main calculator. Money is shown with Indian digit grouping (12,34,567.89). */
@Composable
fun ToolsScreen(onBack: () -> Unit, onMenu: () -> Unit) {
    var tool by rememberSaveable { mutableStateOf(0) }
    val names = listOf("GST", "Discount", "Percent", "EMI", "Units")
    ScreenScaffold("Tools", onBack, onMenu) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            names.forEachIndexed { i, n -> FilterChip(selected = tool == i, onClick = { tool = i }, label = { Text(n) }) }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (tool) {
                0 -> GstTool()
                1 -> DiscountTool()
                2 -> PercentTool()
                3 -> EmiTool()
                else -> UnitTool()
            }
        }
    }
}

private fun cleanNumber(v: String, allowNegative: Boolean, allowDecimal: Boolean = true): String {
    val sb = StringBuilder()
    var dot = false
    for ((i, c) in v.withIndex()) {
        when {
            c in '0'..'9' -> sb.append(c)
            c == '.' && allowDecimal && !dot -> { dot = true; sb.append(c) }
            c == '-' && allowNegative && i == 0 -> sb.append(c)
        }
    }
    return sb.toString().take(18)
}

@Composable
private fun NumField(label: String, value: String, allowNegative: Boolean = false, allowDecimal: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = { onChange(cleanNumber(it, allowNegative, allowDecimal)) },
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (allowDecimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ResultCard(content: @Composable ColumnScope.() -> Unit) {
    val p = LocalCalcPalette.current
    Column(
        Modifier.fillMaxWidth().background(p.keyNumber, RoundedCornerShape(20.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp), content = content,
    )
}

@Composable
private fun ResultRow(label: String, value: String, big: Boolean = false) {
    val p = LocalCalcPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = p.secondaryText)
        Text(
            value, color = if (big) p.accent else p.keyNumberText,
            style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
            fontWeight = if (big) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun GstTool() {
    var amount by rememberSaveable { mutableStateOf("") }
    var rate by rememberSaveable { mutableStateOf("18") }
    var addGst by rememberSaveable { mutableStateOf(true) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = addGst, onClick = { addGst = true }, label = { Text("Add GST") })
        FilterChip(selected = !addGst, onClick = { addGst = false }, label = { Text("Remove GST") })
    }
    NumField(if (addGst) "Amount (without GST)" else "Amount (GST included)", amount) { amount = it }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("5", "12", "18", "28").forEach { r -> FilterChip(selected = rate == r, onClick = { rate = r }, label = { Text("$r%") }) }
    }
    NumField("GST rate (%)", rate) { rate = it }
    val a = amount.toBigDecimalOrNull()
    val r = rate.toBigDecimalOrNull()
    if (a != null && r != null) {
        val res = Gst.calculate(a, r, addGst)
        ResultCard {
            ResultRow("Amount without GST", Money.format(res.net))
            ResultRow("GST ($rate%)", Money.format(res.gst))
            ResultRow("CGST (half)", Money.format(res.half))
            ResultRow("SGST (half)", Money.format(res.half))
            ResultRow("Total with GST", Money.format(res.total), big = true)
        }
    }
}

@Composable
private fun DiscountTool() {
    var price by rememberSaveable { mutableStateOf("") }
    var d1 by rememberSaveable { mutableStateOf("") }
    var d2 by rememberSaveable { mutableStateOf("") }
    NumField("Price", price) { price = it }
    NumField("Discount (%)", d1) { d1 = it }
    NumField("Extra discount (%) (optional)", d2) { d2 = it }
    val p = price.toBigDecimalOrNull()
    val a = d1.toBigDecimalOrNull()
    val b = if (d2.isEmpty()) BigDecimal.ZERO else d2.toBigDecimalOrNull()
    if (p != null && a != null && b != null) {
        val res = Discount.calculate(p, a, b)
        ResultCard {
            ResultRow("You save", Money.format(res.saved))
            ResultRow("Total discount", Money.plain(res.effectivePercent, 2) + "%")
            ResultRow("Final price", Money.format(res.finalPrice), big = true)
        }
    }
}

@Composable
private fun PercentTool() {
    var a1 by rememberSaveable { mutableStateOf("") }
    var b1 by rememberSaveable { mutableStateOf("") }
    var a2 by rememberSaveable { mutableStateOf("") }
    var b2 by rememberSaveable { mutableStateOf("") }
    var a3 by rememberSaveable { mutableStateOf("") }
    var b3 by rememberSaveable { mutableStateOf("") }

    Text("What is X% of Y?", fontWeight = FontWeight.SemiBold)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { NumField("X (%)", a1) { a1 = it } }
        Box(Modifier.weight(1f)) { NumField("Y", b1) { b1 = it } }
    }
    val x1 = a1.toBigDecimalOrNull()
    val y1 = b1.toBigDecimalOrNull()
    if (x1 != null && y1 != null) ResultCard { ResultRow("Answer", Money.plain(Percent.of(x1, y1)), big = true) }

    Text("X is what percent of Y?", fontWeight = FontWeight.SemiBold)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { NumField("X", a2) { a2 = it } }
        Box(Modifier.weight(1f)) { NumField("Y", b2) { b2 = it } }
    }
    val x2 = a2.toBigDecimalOrNull()
    val y2 = b2.toBigDecimalOrNull()
    if (x2 != null && y2 != null) {
        val r = Percent.whatPercent(x2, y2)
        ResultCard { ResultRow("Answer", if (r == null) "Y cannot be 0" else Money.plain(r) + "%", big = true) }
    }

    Text("Percent change from A to B", fontWeight = FontWeight.SemiBold)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { NumField("A (old)", a3, allowNegative = true) { a3 = it } }
        Box(Modifier.weight(1f)) { NumField("B (new)", b3, allowNegative = true) { b3 = it } }
    }
    val x3 = a3.toBigDecimalOrNull()
    val y3 = b3.toBigDecimalOrNull()
    if (x3 != null && y3 != null) {
        val r = Percent.change(x3, y3)
        ResultCard { ResultRow("Change", if (r == null) "A cannot be 0" else Money.plain(r) + "%", big = true) }
    }
}

@Composable
private fun EmiTool() {
    var principal by rememberSaveable { mutableStateOf("") }
    var rate by rememberSaveable { mutableStateOf("") }
    var tenure by rememberSaveable { mutableStateOf("") }
    var years by rememberSaveable { mutableStateOf(true) }
    NumField("Loan amount", principal) { principal = it }
    NumField("Interest rate per year (%)", rate) { rate = it }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = years, onClick = { years = true }, label = { Text("Years") })
        FilterChip(selected = !years, onClick = { years = false }, label = { Text("Months") })
    }
    NumField(if (years) "Tenure (years)" else "Tenure (months)", tenure, allowDecimal = false) { tenure = it }
    val pr = principal.toBigDecimalOrNull()
    val rt = rate.toBigDecimalOrNull()
    val t = tenure.toIntOrNull()
    if (pr != null && rt != null && t != null) {
        val months = if (years) t.toLong() * 12 else t.toLong()
        val res = if (months in 1..Emi.MAX_MONTHS.toLong()) Emi.calculate(pr, rt, months.toInt()) else null
        ResultCard {
            if (res == null) {
                ResultRow("Result", "Check the numbers (max ${Emi.MAX_MONTHS / 12} years)")
            } else {
                ResultRow("Total interest", Money.format(res.totalInterest))
                ResultRow("Total payment", Money.format(res.totalPayment))
                ResultRow("Monthly EMI", Money.format(res.emi), big = true)
            }
        }
    }
}

@Composable
private fun UnitTool() {
    var cat by rememberSaveable { mutableStateOf(0) }
    val c = Units.categories[cat]
    var from by rememberSaveable(cat) { mutableStateOf(0) }
    var to by rememberSaveable(cat) { mutableStateOf(minOf(1, c.units.size - 1)) }
    var value by rememberSaveable { mutableStateOf("1") }

    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Units.categories.forEachIndexed { i, k -> FilterChip(selected = cat == i, onClick = { cat = i }, label = { Text(k.title) }) }
    }
    NumField("Value", value, allowNegative = c.isTemperature) { value = it }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.weight(1f)) { UnitPicker("From", c.units.map { "${it.name} (${it.symbol})" }, from) { from = it } }
        IconButton(onClick = { val t = from; from = to; to = t }) { Icon(Icons.Outlined.SwapVert, "Swap units") }
        Box(Modifier.weight(1f)) { UnitPicker("To", c.units.map { "${it.name} (${it.symbol})" }, to) { to = it } }
    }
    val v = value.toBigDecimalOrNull()
    if (v != null) {
        val out = Units.convert(v, c.units[from], c.units[to], c)
        ResultCard {
            ResultRow("${NumberFormatter.format(v.toDouble(), 10)} ${c.units[from].symbol} =", "", false)
            ResultRow("", NumberFormatter.format(out.toDouble(), 10) + " " + c.units[to].symbol, big = true)
        }
    }
}

@Composable
private fun UnitPicker(label: String, names: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: ${names[selected.coerceIn(0, names.lastIndex)]}", maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            names.forEachIndexed { i, n -> DropdownMenuItem(text = { Text(n) }, onClick = { onSelect(i); open = false }) }
        }
    }
}
