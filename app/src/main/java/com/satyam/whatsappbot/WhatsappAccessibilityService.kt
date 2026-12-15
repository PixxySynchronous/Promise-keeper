package com.satyam.whatsappbot

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.satyam.whatsappbot.data.ReminderRepository
import com.satyam.whatsappbot.domain.CommitmentMatch
import com.satyam.whatsappbot.domain.ManualReminder
import com.satyam.whatsappbot.domain.OnDeviceSemanticClassifier
import com.satyam.whatsappbot.domain.RuleBasedCommitmentDetector
import com.satyam.whatsappbot.domain.SelfNote
import java.time.LocalDateTime
import java.util.concurrent.Executors

/**
 * Reads only WhatsApp (com.whatsapp and com.whatsapp.w4b in accessibility_service_config.xml), for messages the
 * user sends, and suggests a reminder when one is a promise. Nothing is logged or stored except detected reminders.
 * Unless switched off in Settings, Android also tells it when a payment app opens, so it can switch itself off; see
 * [PaymentApps]. Nothing in those apps is read.
 */
class WhatsappAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var lastInputText = ""
    private var currentContact = ""
    private var lastSendClickAt = 0L
    private var lastSendClickContact = ""
    private var fallbackCandidate: String? = null
    private var fallbackContact = ""
    private var fallbackField = ""
    // Text per editable field, so another field (e.g. the emoji search box) going empty isn't mistaken for a send.
    private val fieldText = HashMap<String, String>()
    // contact + message -> when it was last processed; the same message is handled at most once per 10 minutes.
    private val recentlyProcessed = HashMap<String, Long>()
    private var paymentApps = emptySet<String>()
    private val detector = RuleBasedCommitmentDetector()
    private val semanticClassifier by lazy { OnDeviceSemanticClassifier(this) }
    private fun timeParser() = MessageReminder.timeParser(this)
    // Detection may load the ONNX model and tokenizer, so keep it off the main thread.
    private val detectionExecutor = Executors.newSingleThreadExecutor()
    private lateinit var reminderRepository: ReminderRepository

    override fun onServiceConnected() {
        super.onServiceConnected()
        reminderRepository = ReminderRepository(this)
        running = this
        AccessibilityNudge.clear(this)
        updateWatchedApps()
        // A good moment to pick up waiting place reminders again if the phone stopped the watcher.
        PlaceWatcher.sync(this)
        // Loading the model takes ~15 s on a phone; do it now so the first message is not delayed.
        detectionExecutor.execute { semanticClassifier.warmUp() }
    }

    private fun updateWatchedApps() {
        val info = serviceInfo ?: return
        paymentApps = if (PaymentApps.isOn(this)) PaymentApps.packages(this) else emptySet()
        info.packageNames = (WHATSAPP + paymentApps).toTypedArray()
        serviceInfo = info
    }

    private fun processCapturedMessage(message: String, contact: String) {
        val now = System.currentTimeMillis()
        recentlyProcessed.entries.removeAll { now - it.value > DUPLICATE_WINDOW_MS }
        val key = contact + "\u0000" + message.trim()
        if (key in recentlyProcessed) return
        recentlyProcessed[key] = now
        detectionExecutor.execute { detectAndSuggest(message, contact) }
    }

    private fun detectAndSuggest(message: String, contact: String) {
        val safeContact = contact.ifBlank { "Unknown contact" }
        val parsed = timeParser().parse(message, LocalDateTime.now())
        val place = MessageReminder.placeIn(this, message, parsed != null)
        ManualReminder.extract(message)?.let { text ->
            suggest(message, safeContact, ManualReminder.MATCHED_PHRASE, MessageReminder.plan(this, text, place), title = text)
            return
        }

        // A note in your own chat with a time, a repeat or a saved place is a reminder, whatever its wording.
        if (SelfNote.isSelfChat(contact)) {
            if (place != null || parsed != null || timeParser().parseRecurrence(message, LocalDateTime.now()) != null) {
                suggest(message, safeContact, SelfNote.MATCHED_PHRASE, MessageReminder.plan(this, message, place))
                return
            }
        }

        // Phrase list first; the on-device model only sees messages without a clear "not a promise" signal.
        val match = detector.detect(message, atPlace = place != null)
            ?: semanticClassifier
                .takeIf { !detector.rejects(message) && (detector.hasCommitmentCue(message) || parsed != null || place != null) }
                ?.classify(message)
                ?.takeIf { it.isCommitment }
                ?.let { CommitmentMatch(message, "semantic AI (${"%.2f".format(it.confidence)})") }
            ?: return
        suggest(message, safeContact, match.matchedPhrase, MessageReminder.plan(this, message, place))
    }

    private fun suggest(message: String, contact: String, matchedPhrase: String, plan: MessageReminder.Plan, title: String = message) {
        reminderRepository.insertPending(
            message, contact, matchedPhrase, plan.time, title = title, alarm = ReminderSettings.alarmByDefault(this), recurrence = plan.repeat,
            placeId = plan.place?.placeId ?: 0L, leaving = plan.place?.leaving ?: false
        ) { reminder -> ReminderNotifications.showConfirmation(this, reminder) }
    }

    override fun onDestroy() {
        if (running === this) running = null
        // Switched off (by the user, "Turn off for now", or Android): remind once shortly, then the daily check.
        AccessibilityNudge.checkSoon(this)
        detectionExecutor.shutdown()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val app = event.packageName?.toString()
        if (app in paymentApps) {
            // Only that it opened matters; its screen and typing are never looked at.
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                AccessibilityNudge.showOffForPayment(this)
                disableSelf()
            }
            return
        }
        if (app !in WHATSAPP) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val contact = findContact(event.source)
                if (contact.isNotEmpty()) currentContact = contact
            }
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> handleTextChanged(event)
            AccessibilityEvent.TYPE_VIEW_CLICKED -> handleClicked(event)
        }
    }

    private fun handleTextChanged(event: AccessibilityEvent) {
        val source = event.source ?: return
        if (!source.isEditable) return
        val field = fieldKey(source)
        val text = if (source.isShowingHintText) "" else event.text.joinToString("")
        val previous = fieldText[field].orEmpty()
        fieldText[field] = text
        if (text.isNotEmpty()) lastInputText = text
        // This same field emptied: usually a send. Used if no send-button click is seen (see captureFallbackIfEligible).
        if (previous.isNotEmpty() && text.isEmpty()) {
            fallbackCandidate = previous
            fallbackContact = currentContact
            fallbackField = field
            handler.postDelayed({ captureFallbackIfEligible() }, 1000L)
        }
    }

    private fun fieldKey(node: AccessibilityNodeInfo) = node.viewIdResourceName ?: "${node.windowId}:${node.hashCode()}"

    private fun handleClicked(event: AccessibilityEvent) {
        val isSend = event.contentDescription?.toString().orEmpty().contains("send", ignoreCase = true)
        if (!isSend || lastInputText.isEmpty()) return
        lastSendClickAt = System.currentTimeMillis()
        lastSendClickContact = currentContact
        processCapturedMessage(lastInputText, currentContact)
        fallbackCandidate = null
        fallbackContact = ""
        lastInputText = ""
    }

    private fun captureFallbackIfEligible() {
        val candidate = fallbackCandidate ?: return
        val elapsed = System.currentTimeMillis() - lastSendClickAt
        val sameContact = fallbackContact == currentContact
        val sendWasRecentForSameContact = elapsed <= 1000L && lastSendClickContact == fallbackContact
        // Only a real send leaves the field empty a second later; opening the emoji panel or switching fields doesn't.
        if (!sendWasRecentForSameContact && sameContact && fieldIsEmptyNow(fallbackField)) {
            processCapturedMessage(candidate, fallbackContact)
        }
        fallbackCandidate = null
        fallbackContact = ""
    }

    /** True only if the field can still be found on screen and holds no text (a placeholder like "Message" counts as empty). */
    private fun fieldIsEmptyNow(field: String): Boolean {
        val node = findField(rootInActiveWindow ?: return false, field) ?: return false
        return node.isShowingHintText || node.text.isNullOrEmpty()
    }

    private fun findField(node: AccessibilityNodeInfo, field: String): AccessibilityNodeInfo? {
        if (node.isEditable && fieldKey(node) == field) return node
        for (index in 0 until node.childCount) {
            findField(node.getChild(index) ?: continue, field)?.let { return it }
        }
        return null
    }

    // The chat title: the first short text near the top of the screen.
    private fun findContact(root: AccessibilityNodeInfo?): String {
        if (root == null) return ""
        for (index in 0 until root.childCount) {
            val result = findContact(root.getChild(index) ?: continue)
            if (result.isNotEmpty()) return result
        }
        return shortTopText(root)
    }

    private fun shortTopText(node: AccessibilityNodeInfo): String {
        val text = node.text?.toString().orEmpty()
        if (text.isEmpty() || text.length > 80 || node.className?.toString() != "android.widget.TextView") return ""
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        return if (bounds.top <= 240) text else ""
    }

    override fun onInterrupt() = Unit

    companion object {
        private val WHATSAPP = setOf("com.whatsapp", "com.whatsapp.w4b")
        private const val DUPLICATE_WINDOW_MS = 10 * 60 * 1000L

        @Volatile private var running: WhatsappAccessibilityService? = null

        /** After the setting changes, or a new payment app may have been installed. */
        fun refreshWatchedApps() {
            running?.updateWatchedApps()
        }

        /**
         * Really switches the service off in Android's Accessibility settings, so banking and UPI apps that refuse to
         * run next to an enabled accessibility service stop complaining. The user turns it back on in Accessibility.
         * Returns false if the service isn't connected right now.
         */
        fun turnOff(): Boolean {
            val service = running ?: return false
            service.disableSelf()
            return true
        }
    }
}
