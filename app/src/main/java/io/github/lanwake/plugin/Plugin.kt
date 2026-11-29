package io.github.lanwake.plugin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.github.lanwake.R
import io.github.lanwake.data.Store
import io.github.lanwake.ui.LanWakeTheme
import io.github.lanwake.ui.PickerScreen
import io.github.lanwake.work.Actions
import io.github.lanwake.work.runAsync
import kotlinx.coroutines.launch

/**
 * Plug-in no padrão Locale ("Locale plug-in API"), suportado por Tasker, MacroDroid,
 * Locale e Automate. A ação escolhida vai num Bundle guardado pelo app de automação.
 *
 * Como o receiver é exportado, toda ação carrega um token secreto gerado na instalação:
 * outro app não consegue disparar WOL/SSH sem passar pela tela de configuração.
 */
private const val EXTRA_BUNDLE = "com.twofortyfouram.locale.intent.extra.BUNDLE"
private const val EXTRA_BLURB = "com.twofortyfouram.locale.intent.extra.BLURB"
private const val KEY_TYPE = "io.github.lanwake.TYPE"
private const val KEY_ID = "io.github.lanwake.ID"
private const val KEY_TOKEN = "io.github.lanwake.TOKEN"
private const val TYPE_WAKE = "wake"
private const val TYPE_SSH = "ssh"

class PluginEditActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val state = Store.current
        val items = state.devices.map { "$TYPE_WAKE:${it.id}" to getString(R.string.plugin_wake_item, it.name) } +
            state.sshCommands.map { "$TYPE_SSH:${it.id}" to getString(R.string.plugin_ssh_item, it.title) }
        setContent {
            LanWakeTheme {
                PickerScreen(
                    title = getString(R.string.plugin_pick),
                    empty = getString(R.string.plugin_empty),
                    items = items,
                    onBack = { finish() },
                ) { key ->
                    val (type, id) = key.split(":", limit = 2)
                    val label = items.first { it.first == key }.second
                    val bundle = Bundle().apply {
                        putString(KEY_TYPE, type)
                        putString(KEY_ID, id)
                        putString(KEY_TOKEN, Store.current.settings.pluginSecret)
                    }
                    setResult(RESULT_OK, Intent().putExtra(EXTRA_BUNDLE, bundle).putExtra(EXTRA_BLURB, label))
                    finish()
                }
            }
        }
    }
}

class PluginFireReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val bundle = intent.getBundleExtra(EXTRA_BUNDLE) ?: return
        if (bundle.getString(KEY_TOKEN) != Store.current.settings.pluginSecret) return
        val id = bundle.getString(KEY_ID) ?: return
        when (bundle.getString(KEY_TYPE)) {
            TYPE_WAKE -> Store.device(id)?.let { d -> runAsync { Actions.wake(context, d) } }
            // SSH pode levar mais que o limite de goAsync; roda no escopo do processo.
            TYPE_SSH -> Store.sshCommand(id)?.let { c ->
                io.github.lanwake.LanWakeApp.scope.launch { Actions.runSsh(context, c) }
            }
        }
    }
}
