package com.aynicode.margen

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.aynicode.margen.core.newCode
import com.aynicode.margen.core.readCode

/** Sync with a device that has this same sheet open; closing it closes the connection. */
@Composable
fun SyncSheet(state: MargenState, model: MargenModel) =
    Column(
        Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.lg)
            .padding(bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Text(stringResource(R.string.sync), style = MaterialTheme.typography.headlineSmall)
        val code = state.syncCode
        if (code == null) Pairing(model::pair) else Syncing(code, state.syncing, model)
    }

@Composable
private fun Pairing(onCode: (String) -> Unit) {
    var typed by remember { mutableStateOf("") }
    val code = readCode(typed)
    Text(
        stringResource(R.string.pairing),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Button({ onCode(newCode()) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(R.string.create_code))
    }
    OutlinedTextField(
        typed,
        { typed = it.take(20) },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.other_code)) },
        placeholder = { Text("ABCD-EFGH-JKMN") },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        keyboardOptions =
            KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
            ),
    )
    Button(
        { code?.let(onCode) },
        Modifier.fillMaxWidth().heightIn(min = 52.dp),
        enabled = code != null,
    ) {
        Text(stringResource(R.string.use_code))
    }
}

@Composable
private fun Syncing(code: String, event: SyncEvent?, model: MargenModel) {
    val context = LocalContext.current
    val view = LocalView.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var allowed by remember {
        // Android 17 asks before an app may talk to the devices of the local network.
        mutableStateOf(
            Build.VERSION.SDK_INT < 37 ||
                context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) ==
                    PackageManager.PERMISSION_GRANTED,
        )
    }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { allowed = it }

    SelectionContainer { Text(code, style = MaterialTheme.typography.headlineLarge) }
    Text(
        stringResource(R.string.syncing),
        color = muted,
    )
    if (allowed) {
        LifecycleStartEffect(code) {
            model.startSync()
            onStopOrDispose { model.stopSync() }
        }
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
        if (event is SyncEvent.Searching || event is SyncEvent.Copying)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(
            event.describe(),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium,
        )
        if (event is SyncEvent.Done || event is SyncEvent.Failed)
            Button(model::startSync, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.search_again))
            }
    } else
        Button(
            {
                if (Build.VERSION.SDK_INT >= 37)
                    ask.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            },
            Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) {
            Text(stringResource(R.string.allow_network))
        }
    TextButton(model::unpair) { Text(stringResource(R.string.change_code)) }
}

@Composable
private fun SyncEvent?.describe(): String =
    when (this) {
        null -> stringResource(R.string.preparing)
        SyncEvent.Searching -> stringResource(R.string.searching)
        is SyncEvent.Copying -> stringResource(R.string.copying, book)
        is SyncEvent.Done ->
            stringResource(R.string.synced, result.device, result.received, result.sent)
        is SyncEvent.Failed ->
            stringResource(if (wrongCode) R.string.wrong_code else R.string.cut_off)
    }
