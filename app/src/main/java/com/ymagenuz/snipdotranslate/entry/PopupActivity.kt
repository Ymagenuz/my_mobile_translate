package com.ymagenuz.snipdotranslate.entry

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ymagenuz.snipdotranslate.R
import com.ymagenuz.snipdotranslate.SnipDoApp
import com.ymagenuz.snipdotranslate.core.incomingText
import com.ymagenuz.snipdotranslate.core.isNewClip
import com.ymagenuz.snipdotranslate.data.AppSettings
import com.ymagenuz.snipdotranslate.domain.RunStatus
import com.ymagenuz.snipdotranslate.domain.TranslationRequest
import com.ymagenuz.snipdotranslate.ui.AppIcons
import com.ymagenuz.snipdotranslate.ui.CaptionAction
import com.ymagenuz.snipdotranslate.ui.MainActivity
import com.ymagenuz.snipdotranslate.ui.ResultActionBar
import com.ymagenuz.snipdotranslate.ui.ResultActions
import com.ymagenuz.snipdotranslate.ui.ResultPane
import com.ymagenuz.snipdotranslate.ui.SheetFrame
import com.ymagenuz.snipdotranslate.ui.SnipDoTheme
import com.ymagenuz.snipdotranslate.ui.SourceEditor
import com.ymagenuz.snipdotranslate.ui.SourcePreview
import com.ymagenuz.snipdotranslate.ui.UiLanguage
import com.ymagenuz.snipdotranslate.ui.clipInfo
import com.ymagenuz.snipdotranslate.ui.clipboardText
import com.ymagenuz.snipdotranslate.ui.openLink
import com.ymagenuz.snipdotranslate.ui.shareText
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PopupViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SnipDoApp
    val session = app.newSession(viewModelScope)
    val settings = app.settingsStore.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    /** The text being typed or corrected, kept here through a rotation; null while the source is only shown. */
    var draft by mutableStateOf<TextFieldValue?>(null)
        private set

    private val idle get() = session.state.value.status == RunStatus.IDLE

    /** Whether there's nothing to show yet. */
    val isEmpty get() = idle && draft == null

    fun translate(text: String) {
        viewModelScope.launch {
            val current = app.settingsStore.current()
            session.translate(TranslationRequest(text, false, current.sourceLanguage, current.targetLanguage))
            // Only now, so the sheet always has one or the other to show.
            draft = null
        }
    }

    /** Translates what was just copied, or opens the box to type in when there's nothing new. */
    fun openFromTile() {
        viewModelScope.launch {
            val clip = clipInfo(app)
            val text = clip
                ?.takeIf { isNewClip(it, app.settingsStore.current().lastTileClipMs) }
                ?.let { incomingText(clipboardText(app)) }
            if (text != null) {
                app.settingsStore.update { it.copy(lastTileClipMs = clip.copiedAtMs) }
                translate(text)
            } else if (!idle || draft == null) {
                // Otherwise text typed before leaving the sheet is still there to finish.
                typeNew()
            }
        }
    }

    /** Swaps the result for an empty box, stopping a translation that's still running. */
    fun typeNew() {
        session.clear()
        draft = TextFieldValue()
    }

    fun edit(source: String) {
        draft = TextFieldValue(source, TextRange(source.length))
    }

    fun cancelEdit() {
        draft = null
    }

    /** Ignored once the box has closed: the keyboard still hands over its last word then, which would open it again. */
    fun onDraftChange(value: TextFieldValue) {
        if (draft != null) draft = value
    }

    /** Puts the clipboard's text in the box, in place of what's selected there. */
    fun paste() {
        val current = draft ?: return
        val pasted = clipboardText(app) ?: return
        val text = current.text.replaceRange(current.selection.min, current.selection.max, pasted)
        draft = TextFieldValue(text, TextRange(current.selection.min + pasted.length))
    }

    fun setBackTranslation(enabled: Boolean) {
        viewModelScope.launch {
            app.settingsStore.update { it.copy(backTranslation = enabled) }
            session.onBackTranslationToggled(enabled)
        }
    }
}

/** Shows a translation in a sheet over whichever app asked for it. */
class PopupActivity : ComponentActivity() {
    private val viewModel: PopupViewModel by viewModels()
    private var awaitingClipboard = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(UiLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Also when Android ended the app meanwhile: with nothing to show, the window would be invisible.
        if (savedInstanceState == null || viewModel.isEmpty) handle(intent)
        setContent { SnipDoTheme { Sheet() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && awaitingClipboard) openClipboard()
    }

    /** Android only lets an app read the clipboard once its window has focus. */
    private fun openClipboard() {
        awaitingClipboard = false
        viewModel.openFromTile()
    }

    private fun handle(intent: Intent) {
        when (intent.action) {
            ACTION_TRANSLATE_CLIPBOARD -> if (hasWindowFocus()) openClipboard() else awaitingClipboard = true
            Intent.ACTION_PROCESS_TEXT -> start(intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT))
            Intent.ACTION_SEND ->
                if (intent.type?.startsWith("image/") == true) openSharedImage(intent) else start(intent.getCharSequenceExtra(Intent.EXTRA_TEXT))
            else -> finish()
        }
    }

    private fun openSharedImage(shared: Intent) {
        val image = IntentCompat.getParcelableExtra(shared, Intent.EXTRA_STREAM, Uri::class.java)
        if (image == null) {
            finish()
            return
        }
        startActivity(
            Intent(this, PhotoSelectActivity::class.java)
                .setData(image)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
        finish()
    }

    private fun start(raw: CharSequence?) {
        val text = incomingText(raw)
        if (text == null) {
            openApp()
        } else {
            viewModel.translate(text)
        }
    }

    private fun openApp(configure: Intent.() -> Unit = {}) {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).apply(configure))
        finish()
    }

    @Composable
    private fun Sheet() {
        val state by viewModel.session.state.collectAsStateWithLifecycle()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        val draft = viewModel.draft
        val resultShown = state.status != RunStatus.IDLE
        if (!resultShown && draft == null) return
        val actions = ResultActions(
            onStop = viewModel.session::stop,
            onRetry = viewModel.session::retry,
            onStopBack = viewModel.session::stopBackTranslation,
            onOpenSettings = { openApp { putExtra(MainActivity.EXTRA_OPEN_SETTINGS, true) } },
            backTranslationOn = settings.backTranslation,
            onToggleBack = viewModel::setBackTranslation,
            onShare = { shareText(this, it) },
            onOpenLink = { openLink(this, it) },
        )

        BackHandler(onBack = ::finish)
        SheetFrame(
            onDismiss = ::finish,
            bottomBar = {
                if (resultShown) {
                    ResultActionBar(
                        state = state,
                        actions = actions,
                        onOpenInApp = {
                            val finished = state.status == RunStatus.DONE
                            openApp {
                                putExtra(MainActivity.EXTRA_INPUT, state.request?.text)
                                if (finished) {
                                    putExtra(MainActivity.EXTRA_RESULT, state.text)
                                    putExtra(MainActivity.EXTRA_MODE, state.mode)
                                }
                            }
                        },
                    )
                }
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // Without the bar below, the content itself keeps clear of the navigation bar.
                    .then(if (resultShown) Modifier else Modifier.navigationBarsPadding())
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val label = stringResource(R.string.label_original)
                if (draft != null) {
                    SourceEditor(
                        label = label,
                        draft = draft,
                        onDraftChange = viewModel::onDraftChange,
                        onTranslate = { viewModel.translate(draft.text.trim()) },
                        onCancel = { if (resultShown) viewModel.cancelEdit() else finish() },
                        // Typing something to look up is mostly a word or a line.
                        enterTranslates = !resultShown,
                        onPaste = if (resultShown) null else viewModel::paste,
                    )
                } else {
                    val source = state.request?.text.orEmpty()
                    SourcePreview(label, source) {
                        CaptionAction(AppIcons.Edit, stringResource(R.string.action_edit)) { viewModel.edit(source) }
                        CaptionAction(AppIcons.Plus, stringResource(R.string.action_new_text), viewModel::typeNew)
                    }
                }
                if (resultShown) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(top = 4.dp, end = 8.dp),
                    )
                    ResultPane(state = state, actions = actions, showActions = false, modifier = Modifier.padding(end = 8.dp))
                }
            }
        }
    }

    companion object {
        const val ACTION_TRANSLATE_CLIPBOARD = "com.ymagenuz.snipdotranslate.TRANSLATE_CLIPBOARD"
    }
}
