package com.poohkids.calcime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputContentInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class CalculatorImeService :
    InputMethodService(),
    LifecycleOwner,
    SavedStateRegistryOwner,
    ViewModelStoreOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    private var selectedTranslation by mutableStateOf<String?>(null)
    private var resultPreview by mutableStateOf<String?>(null)
    private var symbolPage by mutableStateOf(SymbolPage.NONE)
    private var shiftMode by mutableStateOf(ShiftMode.AUTO_CAPS)
    private var showEmojiPicker by mutableStateOf(false)
    private var recentEmojis by mutableStateOf<List<String>>(emptyList())
    private var activeOtp by mutableStateOf<OtpEntry?>(null)
    private var forceOtpKeypad by mutableStateOf(false)

    private var currentWord = ""
    private var prevWord: String? = null
    private var lastAutoCorrectedWord: String? = null
    private var lastAutoCorrectedSentenceKey: String = ""
    private var deleteSameWordCount = 0
    private var lastSelectedText = ""
    private var lastSpaceTapTimeMs = 0L
    private var lastShiftTapTimeMs = 0L
    private var translateJob: Job? = null

    
    private val otpListener: (OtpEntry?) -> Unit = { entry ->
        activeOtp = entry
        if (entry != null) {
            forceOtpKeypad = true
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeOtp = OtpSmsStore.getActiveOtp(this)
        OtpSmsStore.addListener(otpListener)
        savedStateController.performRestore(null)
        recentEmojis = ClipboardManagerStore.loadEmojis(this)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    private fun attachOwners(view: View?) {
        view ?: return
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        window?.window?.decorView?.let { decor ->
            attachOwners(decor)
        }

        return ComposeView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            attachOwners(this)
            setContent {
                OrderCalcKeyboard(
                    selectedTranslation = selectedTranslation,
                    onApplyTranslation = { applyTranslation(it) },
                    resultPreview = resultPreview,
                    shiftMode = shiftMode,
                    onToggleShift = { cycleShiftMode() },
                    symbolPage = symbolPage,
                    onCycleSymbolPage = {
                        symbolPage = when (symbolPage) {
                            SymbolPage.NONE -> SymbolPage.PAGE_1
                            SymbolPage.PAGE_1 -> SymbolPage.PAGE_2
                            SymbolPage.PAGE_2 -> SymbolPage.NONE
                        }
                    },
                    onBackToQwerty = { symbolPage = SymbolPage.NONE },
                    onCommitResult = { commitCalculationResult() },
                    onKeyPress = { ch -> handleKeyPress(ch) },
                    onSpace = { handleSpace() },
                    onBackspaceStep = { handleBackspace() },
                    onEnter = { handleEnter() },
                    showEmojiPicker = showEmojiPicker,
                    recentEmojis = recentEmojis,
                    onOpenEmojiPicker = { showEmojiPicker = true },
                    onCloseEmojiPicker = { showEmojiPicker = false },
                    onSelectEmoji = { emoji -> insertEmoji(emoji) },
                    onSwitchIme = { switchBackToLabanKey() }
                )
            }
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        val variation = (info?.inputType ?: 0) and InputType.TYPE_MASK_VARIATION
        val cls = (info?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
        val hint = info?.hintText?.toString()?.lowercase().orEmpty()
        val isOtpOrNumeric = cls == InputType.TYPE_CLASS_NUMBER ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD ||
            hint.contains("otp") || hint.contains("mã xác") || hint.contains("pin")
        forceOtpKeypad = isOtpOrNumeric || (activeOtp != null && isOtpOrNumeric)

        super.onStartInputView(info, restarting)
        ClipboardManagerStore.captureFromSystemClipboard(this)
        window?.window?.decorView?.let { attachOwners(it) }
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        currentWord = ""
        prevWord = null
        lastAutoCorrectedWord = null
        lastAutoCorrectedSentenceKey = ""
        deleteSameWordCount = 0
        lastSpaceTapTimeMs = 0L
        currentWord = extractWordBeforeCursor()
        syncAutoCapsFromContext()
        refreshPreview()
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        currentWord = extractWordBeforeCursor()
        syncAutoCapsFromContext()
        refreshPreview()
    }

    private fun cycleShiftMode() {
        val now = SystemClock.elapsedRealtime()
        val isDoubleTap = (now - lastShiftTapTimeMs) in 1..380L
        lastShiftTapTimeMs = now
        shiftMode = when {
            isDoubleTap -> ShiftMode.LOCKED
            shiftMode == ShiftMode.LOCKED -> ShiftMode.OFF
            shiftMode == ShiftMode.AUTO_CAPS -> ShiftMode.OFF
            else -> ShiftMode.AUTO_CAPS
        }
    }

    private fun currentSentenceKey(): String {
        val before = currentInputConnection?.getTextBeforeCursor(160, 0)?.toString().orEmpty()
        val sentence = before.substringAfterLast('.').substringAfterLast('!').substringAfterLast('?').substringAfterLast('\n')
        return TextShortcutsAndSuggest.normalizeSentenceKey(sentence)
    }

    private fun shouldAutoCapitalize(): Boolean {
        val before = currentInputConnection?.getTextBeforeCursor(8, 0)?.toString().orEmpty()
        if (before.isEmpty()) return true
        val trimmed = before.trimEnd()
        if (trimmed.isEmpty()) return true
        val lastChar = trimmed.last()
        return lastChar in listOf('.', '!', '?', '\n')
    }

    private fun extractWordBeforeCursor(): String {
        val before = currentInputConnection?.getTextBeforeCursor(32, 0)?.toString().orEmpty()
        if (before.isEmpty()) return ""
        val lastToken = before.takeLastWhile { !it.isWhitespace() && it !in listOf('.', ',', '!', '?', ':', ';', '"', '\'', '(', ')', '[', ']', '{', '}') }
        return lastToken
    }

    private fun syncAutoCapsFromContext() {
        if (shiftMode == ShiftMode.LOCKED) return
        shiftMode = if (shouldAutoCapitalize()) ShiftMode.AUTO_CAPS else ShiftMode.OFF
    }

    private fun handleKeyPress(ch: String) {
        val ic = currentInputConnection ?: return
        val shouldApplyCaps = shiftMode != ShiftMode.OFF
        val normalizedInput = if (ch.length == 1 && ch[0].isLetter()) {
            if (shouldApplyCaps) ch.uppercase() else ch.lowercase()
        } else {
            ch
        }

        if (symbolPage == SymbolPage.NONE && normalizedInput.length == 1 && normalizedInput[0].isLetter()) {
            if (currentWord.isEmpty()) currentWord = extractWordBeforeCursor()
            val updated = VietnameseTelexEngine.processKey(currentWord, normalizedInput)
            if (currentWord.isNotEmpty()) {
                ic.deleteSurroundingText(currentWord.length, 0)
            }
            ic.commitText(updated, 1)
            currentWord = updated
        } else {
            if (normalizedInput in listOf(".", ",", "!", "?", ":", ";")) {
                flushWordOnPunctuation(ic, normalizedInput)
            } else {
                currentWord = ""
                ic.commitText(normalizedInput, 1)
            }
        }

        if (shiftMode == ShiftMode.AUTO_CAPS) {
            shiftMode = ShiftMode.OFF
        }
        lastSpaceTapTimeMs = 0L
        refreshPreview()
    }

    private fun flushWordOnPunctuation(ic: android.view.inputmethod.InputConnection, punct: String) {
        val wordToCheck = currentWord
        val sentenceKey = currentSentenceKey()
        val corrected = if (wordToCheck.isNotEmpty()) {
            TextShortcutsAndSuggest.autoCorrectWord(this, prevWord, wordToCheck, sentenceKey)
        } else null

        if (corrected != null && wordToCheck.isNotEmpty()) {
            ic.deleteSurroundingText(wordToCheck.length, 0)
            ic.commitText(corrected, 1)
            lastAutoCorrectedWord = corrected.lowercase()
            lastAutoCorrectedSentenceKey = sentenceKey
            TextShortcutsAndSuggest.recordUsage(this, prevWord, corrected)
            prevWord = corrected
        } else if (wordToCheck.isNotEmpty()) {
            TextShortcutsAndSuggest.recordUsage(this, prevWord, wordToCheck)
            prevWord = wordToCheck
        }

        ic.commitText("$punct ", 1)
        currentWord = ""
        if (punct in listOf(".", "!", "?")) {
            shiftMode = ShiftMode.AUTO_CAPS
        }
    }

    private fun handleSpace() {
        val ic = currentInputConnection ?: return
        val now = SystemClock.elapsedRealtime()
        val before = ic.getTextBeforeCursor(8, 0)?.toString().orEmpty()

        val canDoubleSpaceDot = (now - lastSpaceTapTimeMs) in 1..420L &&
            before.endsWith(" ") &&
            before.trimEnd().lastOrNull()?.let { it.isLetterOrDigit() || it == ')' || it == 'k' } == true

        if (canDoubleSpaceDot) {
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
            currentWord = ""
            lastSpaceTapTimeMs = 0L
            shiftMode = ShiftMode.AUTO_CAPS
            refreshPreview()
            return
        }

        val lookupKey = currentWord.trim().lowercase()
        val entry = if (lookupKey.isNotEmpty()) ShortcutStore.getAllMergedEntries(this)[lookupKey] else null
        if (entry != null && currentWord.isNotEmpty()) {
            ic.deleteSurroundingText(currentWord.length, 0)
            if (entry.text.isNotEmpty()) {
                ic.commitText("${entry.text} ", 1)
            }
            entry.imageUri?.let { imagePath ->
                insertShortcutImageIntoEditor(ic, imagePath)
            }
            currentWord = ""
            lastSpaceTapTimeMs = now
            syncAutoCapsFromContext()
            refreshPreview()
            return
        }

        val sentenceKey = currentSentenceKey()
        val corrected = if (currentWord.isNotEmpty()) {
            val engineFixed = AutoCorrectionEngine.processSentence(this, currentWord, shouldAutoCapitalize())
            if (engineFixed != currentWord) engineFixed
            else TextShortcutsAndSuggest.autoCorrectWord(this, prevWord, currentWord, sentenceKey)
        } else null

        if (corrected != null && currentWord.isNotEmpty()) {
            ic.deleteSurroundingText(currentWord.length, 0)
            ic.commitText("$corrected ", 1)
            lastAutoCorrectedWord = corrected.lowercase()
            lastAutoCorrectedSentenceKey = sentenceKey
            TextShortcutsAndSuggest.recordUsage(this, prevWord, corrected)
            prevWord = corrected
        } else {
            if (currentWord.isNotEmpty()) {
                TextShortcutsAndSuggest.recordUsage(this, prevWord, currentWord)
                prevWord = currentWord
            }
            ic.commitText(" ", 1)
        }

        currentWord = ""
        lastSpaceTapTimeMs = now
        currentWord = extractWordBeforeCursor()
        syncAutoCapsFromContext()
        refreshPreview()
    }

    private fun insertShortcutImageIntoEditor(ic: android.view.inputmethod.InputConnection, imagePath: String) {
        val file = File(imagePath)
        if (!file.exists()) return
        try {
            val authority = "${packageName}.fileprovider"
            val uri: Uri = FileProvider.getUriForFile(this, authority, file)
            grantUriPermission(currentInputEditorInfo?.packageName ?: "", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)

            val contentInfo = InputContentInfo(
                uri,
                android.content.ClipDescription("Keyboard Tan shortcut image", arrayOf("image/jpeg", "image/png", "image/webp")),
                null
            )
            val committed = ic.commitContent(contentInfo, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null)
            if (!committed) {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newUri(contentResolver, "shortcut_image", uri))
            }
        } catch (_: Exception) {
        }
    }

    private fun handleEnter() {
        val ic = currentInputConnection ?: return
        if (currentWord.isNotEmpty()) {
            TextShortcutsAndSuggest.recordUsage(this, prevWord, currentWord)
        }
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        currentWord = ""
        prevWord = null
        lastAutoCorrectedWord = null
        lastAutoCorrectedSentenceKey = ""
        deleteSameWordCount = 0
        lastSpaceTapTimeMs = 0L
        if (shiftMode != ShiftMode.LOCKED) {
            shiftMode = ShiftMode.AUTO_CAPS
        }
        refreshPreview()
    }

    private fun handleBackspace() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString().orEmpty()
        if (selected.isNotEmpty()) {
            ic.commitText("", 1)
            currentWord = ""
            return
        }

        val sentenceKey = currentSentenceKey()
        val deletedWordKey = currentWord.lowercase()
        if (
            lastAutoCorrectedWord != null &&
            sentenceKey == lastAutoCorrectedSentenceKey &&
            (deletedWordKey == lastAutoCorrectedWord || currentWord.isEmpty())
        ) {
            deleteSameWordCount += 1
            if (deleteSameWordCount >= 2) {
                TextShortcutsAndSuggest.suppressSentence(this, sentenceKey)
                lastAutoCorrectedWord = null
                deleteSameWordCount = 0
                if (deletedWordKey.isNotEmpty()) {
                    AutoCorrectionEngine.recordRejection(this, deletedWordKey)
                }
            }
        }

        ic.deleteSurroundingText(1, 0)
        if (currentWord.isNotEmpty()) {
            currentWord = currentWord.dropLast(1)
        }
        lastSpaceTapTimeMs = 0L
        currentWord = extractWordBeforeCursor()
        syncAutoCapsFromContext()
        refreshPreview()
    }

    private fun refreshPreview() {
        val ic = currentInputConnection
        val selected = ic?.getSelectedText(0)?.toString()?.trim().orEmpty()
        if (selected != lastSelectedText) {
            lastSelectedText = selected
            translateJob?.cancel()
            if (selected.isEmpty()) {
                selectedTranslation = null
            } else {
                translateJob = serviceScope.launch {
                    delay(220)
                    selectedTranslation = EnglishTranslateHelper.translateDynamic(selected)
                }
            }
        }

        val before = ic?.getTextBeforeCursor(200, 0)?.toString().orEmpty()
        val calc = SmartOrderCalculator.evaluateAuto(before)
        resultPreview = calc?.textToInsert
    }

    private fun applyTranslation(translated: String) {
        val ic = currentInputConnection ?: return
        ic.commitText(translated, 1)
        currentWord = ""
        lastSelectedText = ""
        selectedTranslation = null
        refreshPreview()
    }

    private fun commitCalculationResult() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(200, 0)?.toString().orEmpty()
        val calc = SmartOrderCalculator.evaluateAuto(before) ?: return
        val lastLine = before.substringAfterLast('\n')
        val prefix = if (!lastLine.trimEnd().endsWith("=")) " = " else " "
        ic.commitText(prefix + calc.textToInsert, 1)
        currentWord = ""
        refreshPreview()
    }

    private fun insertEmoji(emoji: String) {
        val ic = currentInputConnection ?: return
        ic.commitText(emoji, 1)
        currentWord = ""
        recentEmojis = ClipboardManagerStore.recordEmoji(this, emoji)
        refreshPreview()
    }

    private fun switchBackToLabanKey() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                switchToPreviousInputMethod()
                return
            } catch (_: Exception) {
            }
        }
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showInputMethodPicker()
    }

    override fun onDestroy() {
        OtpSmsStore.removeListener(otpListener)
        super.onDestroy()
    }

    private fun unusedOnDestroyPlaceholder() {
        translateJob?.cancel()
        serviceScope.cancel()
        EnglishTranslateHelper.close()
        store.clear()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }
}
