package com.calculator.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun SetCodeDialog(title: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val tooShort = code.isNotEmpty() && code.length < 4
    val mismatch = confirm.isNotEmpty() && confirm != code
    val valid = code.length in 4..8 && code == confirm

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Type this code in the calculator and press = to open the private dashboard. " +
                        "Choose 6–8 digits that you would not type in a normal calculation.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = code, onValueChange = { v -> code = v.filter { it in '0'..'9' }.take(8) },
                    label = { Text("New code (4–8 digits)") }, singleLine = true, isError = tooShort,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirm, onValueChange = { v -> confirm = v.filter { it in '0'..'9' }.take(8) },
                    label = { Text("Repeat code") }, singleLine = true, isError = mismatch,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (tooShort) Text("Use at least 4 digits.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                if (mismatch) Text("Codes do not match.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(code) }, enabled = valid) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
