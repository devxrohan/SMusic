package com.devxrohan.smusic.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import com.devxrohan.smusic.R

@Composable
internal fun formTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    errorContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
)

@Composable
internal fun UrlTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    supportingText: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    isError: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        placeholder = if (placeholder != null) ({ Text(placeholder) }) else null,
        supportingText = supportingText,
        leadingIcon = { Icon(painterResource(R.drawable.link), contentDescription = null) },
        shape = MaterialTheme.shapes.large,
        colors = formTextFieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        enabled = enabled,
        isError = isError,
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
    )
}
