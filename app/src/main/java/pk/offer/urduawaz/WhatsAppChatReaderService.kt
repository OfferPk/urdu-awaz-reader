package pk.offer.urduawaz

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import pk.offer.urduawaz.core.BubbleCandidate
import pk.offer.urduawaz.core.BubbleClassifier
import pk.offer.urduawaz.core.ChatHeaderLogic
import pk.offer.urduawaz.core.ChatReadingLogic
import pk.offer.urduawaz.core.ScreenSide
import pk.offer.urduawaz.core.SharedDedupe
import pk.offer.urduawaz.core.TextLogic

/**
 * Reads the open WhatsApp Muse chat and speaks only Muse's new messages.
 *
 * Identification is by POSITION and TICK, never by bubble colour: the
 * accessibility tree does not expose colour, themes change it, and reading
 * pixels would waste battery and break easily. Babar's own bubble hugs
 * the outgoing side and carries a delivery tick next to the time; Muse's
 * bubble hugs the opposite side with no tick. Hard rule: a bubble on the
 * outgoing side, or with a tick, is NEVER read. Only a new bubble clearly
 * on the incoming side is read. If in doubt, stay silent.
 *
 * Which side is "outgoing" is not assumed: it is calibrated from direct
 * evidence — a ticked bubble is certainly babar's own, so the side it
 * hugs is the outgoing side on this phone (this settles RTL mirroring
 * either way). If no ticked bubble is visible, the header back-button
 * side is used (back sits at the start edge, outgoing at the end edge).
 * If neither signal is available, nothing is read.
 *
 * Privacy: this service is limited to the WhatsApp package in its config,
 * returns immediately for any other package or any chat whose title is
 * not the configured Muse chat, never stores or logs message text, and
 * the app has no INTERNET permission so text cannot leave the phone.
 */
class WhatsAppChatReaderService : AccessibilityService() {

    private val logic = ChatReadingLogic(sharedDedupe = SharedDedupe.instance)
    private val handler = Handler(Looper.getMainLooper())
    private var scanScheduled = false

    // Calibrated outgoing side for this phone; learned from ticked bubbles.
    private var calibratedOutgoingSide: ScreenSide? = null

    // Header back-button side when that calibration was learned. If the
    // back button later sits on the other side, the UI language/layout
    // changed and the calibration may be flipped: drop it (v2.1 audit).
    private var backSideAtCalibration: ScreenSide? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        SpeechEngine.init(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.packageName?.toString() != WhatsAppNotificationListener.WHATSAPP_PACKAGE) {
            logic.onLeaveChat()
            return
        }
        if (!Settings.isEnabled(this)) {
            // Re-enabling later must re-baseline, not read messages that
            // arrived while the app was off.
            logic.onLeaveChat()
            return
        }
        // WhatsApp fires floods of events; scan at most ~3 times a second,
        // always trailing so the final state is the one we read.
        if (scanScheduled) return
        scanScheduled = true
        handler.postDelayed({
            scanScheduled = false
            scanChat()
        }, SCAN_DEBOUNCE_MS)
    }

    override fun onInterrupt() {
        SpeechEngine.stop()
    }

    private data class NodeInfo(
        val text: String?,
        val description: String?,
        val className: String?,
        val bounds: Rect,
        val editable: Boolean,
        val ancestors: List<Rect>
    )

    private fun collect(
        node: AccessibilityNodeInfo,
        ancestors: List<Rect>,
        out: MutableList<NodeInfo>,
        depth: Int = 0
    ) {
        // Cap the walk: a huge tree must never hang or overflow the stack.
        if (depth > 40 || out.size >= 2500) return
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        out.add(
            NodeInfo(
                text = node.text?.toString(),
                description = node.contentDescription?.toString(),
                className = node.className?.toString(),
                bounds = bounds,
                editable = node.isEditable,
                ancestors = ancestors
            )
        )
        val childAncestors = ancestors + bounds
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collect(child, childAncestors, out, depth + 1)
        }
    }

    private fun scanChat() {
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != WhatsAppNotificationListener.WHATSAPP_PACKAGE) {
            logic.onLeaveChat()
            return
        }
        val rootBounds = Rect()
        root.getBoundsInScreen(rootBounds)
        val screenWidth = rootBounds.width()
        val screenHeight = rootBounds.height()
        if (screenWidth <= 0 || screenHeight <= 0) return

        val nodes = mutableListOf<NodeInfo>()
        collect(root, emptyList(), nodes)

        // Header: top strip holding back button + chat title.
        val headerLimit = (screenHeight * 0.14).toInt()
        val headerNodes = nodes.filter { it.bounds.top < headerLimit && it.bounds.bottom <= headerLimit + screenHeight / 20 }
        val configuredName = Settings.chatName(this)
        // Title match alone is not proof of the open Muse chat: a pinned
        // "Muse" row on the chat list or a "Muse" bubble atop another
        // chat sits in this same strip. ChatHeaderLogic also requires a
        // header back button (real chat screens have one, the list does
        // not) or the title inside the true toolbar strip. Doubt = silence.
        val titleMatchBottomFraction = headerNodes.filter {
            TextLogic.isChatTitleMatch(it.text, configuredName) ||
                TextLogic.isChatTitleMatch(it.description, configuredName)
        }.minOfOrNull { it.bounds.bottom }
            ?.let { it.toDouble() / screenHeight.toDouble() }
        val hasBackButton = headerNodes.any {
            ChatHeaderLogic.isBackDescription(it.description)
        }
        if (!ChatHeaderLogic.isOpenClaudeChat(titleMatchBottomFraction, hasBackButton)) {
            // Some other chat or screen: touch nothing.
            logic.onLeaveChat()
            return
        }

        val headerBottom = headerNodes.maxOfOrNull { it.bounds.bottom } ?: headerLimit
        // Input box top bounds the chat area from below.
        val inputTop = nodes.filter { it.editable && it.bounds.top > headerBottom }
            .minOfOrNull { it.bounds.top } ?: screenHeight

        // Outgoing side: calibrate from ticked bubbles first.
        val tickNodes = nodes.filter {
            BubbleClassifier.isDeliveryTickDescription(it.description)
        }
        // Calibration trusts only EXACT tick descriptions; loose matches
        // may silence a bubble but never flip the believed outgoing side.
        val strictTickNodes = nodes.filter {
            BubbleClassifier.isStrictTickDescription(it.description)
        }
        val bubbleCandidates = extractBubbles(
            nodes, headerBottom, inputTop, screenWidth, tickNodes, strictTickNodes
        )

        val back = headerNodes.firstOrNull {
            ChatHeaderLogic.isBackDescription(it.description)
        }
        val currentBackSide = BubbleClassifier.backButtonSide(
            back?.bounds?.centerX(), screenWidth
        )
        if (!BubbleClassifier.calibrationStillValid(
                backSideAtCalibration, currentBackSide
            )
        ) {
            calibratedOutgoingSide = null
            backSideAtCalibration = null
        }
        for (bubble in bubbleCandidates) {
            if (bubble.strictTick) {
                BubbleClassifier.outgoingSideFromTickedBubble(
                    bubble.bounds.left, bubble.bounds.right, screenWidth
                )?.let {
                    calibratedOutgoingSide = it
                    backSideAtCalibration = currentBackSide
                }
            }
        }
        val outgoingSide = calibratedOutgoingSide ?: run {
            when (currentBackSide) {
                ScreenSide.RIGHT -> ScreenSide.LEFT  // RTL: back right, outgoing left
                ScreenSide.LEFT -> ScreenSide.RIGHT  // LTR: back left, outgoing right
                null -> null
            }
        }
        // No trustworthy signal for which side is babar's: stay silent.
        if (outgoingSide == null) return

        val candidates = bubbleCandidates.map { bubble ->
            BubbleCandidate(
                text = bubble.text,
                direction = BubbleClassifier.classifyByOutgoingSide(
                    bubble.bounds.left, bubble.bounds.right, screenWidth,
                    outgoingSide, bubble.hasTick
                ),
                bottomFraction = bubble.bounds.bottom.toDouble() / screenHeight.toDouble()
            )
        }.sortedBy { it.bottomFraction }

        if (!logic.isInChat()) {
            // First sight of the Muse chat: baseline only, read no history.
            logic.onEnterChat(candidates)
        } else {
            logic.onScreenChanged(candidates).forEach { text ->
                SpeechEngine.speakMessage(this, text)
            }
        }
    }

    private data class Bubble(val text: String, val bounds: Rect, val hasTick: Boolean, val strictTick: Boolean)

    /**
     * Group visible text leaves into bubbles. The bubble is the smallest
     * ancestor container of plausible bubble width; the longest text leaf
     * inside it is the message (quoted text and link previews are shorter
     * and are not spoken). A tick inside the bubble marks it as babar's.
     */
    private fun extractBubbles(
        nodes: List<NodeInfo>,
        headerBottom: Int,
        inputTop: Int,
        screenWidth: Int,
        tickNodes: List<NodeInfo>,
        strictTickNodes: List<NodeInfo>
    ): List<Bubble> {
        val leaves = nodes.filter { node ->
            val text = node.text?.trim().orEmpty()
            text.length >= 2 &&
                !node.editable &&
                node.bounds.bottom > headerBottom &&
                node.bounds.bottom <= inputTop + 4 &&
                node.bounds.width() > 0 &&
                !TextLogic.isClockLabel(text) &&
                !TextLogic.isDatePill(text) &&
                !TextLogic.isSystemPlaceholder(text) &&
                !TextLogic.isBubbleChromeLabel(text) &&
                TextLogic.normalize(text).lowercase() !in UI_STRINGS
        }

        val byBubble = LinkedHashMap<String, MutableList<NodeInfo>>()
        val bubbleBounds = HashMap<String, Rect>()
        for (leaf in leaves) {
            val bubble = leaf.ancestors
                .filter { it.width() in (screenWidth / 8)..(screenWidth * 23 / 25) && it.height() > 0 }
                .minByOrNull { it.width().toLong() * it.height().toLong() }
                ?: leaf.bounds
            val key = "${bubble.left},${bubble.top},${bubble.right},${bubble.bottom}"
            byBubble.getOrPut(key) { mutableListOf() }.add(leaf)
            bubbleBounds[key] = bubble
        }

        return byBubble.map { (key, bubbleLeaves) ->
            val bounds = bubbleBounds.getValue(key)
            // Bottom-most real leaf, NOT the longest: a quoted block sits
            // at the top and may be babar's own quoted words.
            val mainText = TextLogic.chooseBubbleText(
                bubbleLeaves.map {
                    TextLogic.BubbleLeaf(
                        it.text?.trim().orEmpty(), it.bounds.top, it.bounds.bottom
                    )
                }
            )
            val tickSearchBox = Rect(
                bounds.left - 8, bounds.top - 8,
                bounds.right + 8, bounds.bottom + bounds.height() / 2 + 24
            )
            val hasTick = tickNodes.any { tick ->
                tickSearchBox.contains(tick.bounds.centerX(), tick.bounds.centerY())
            }
            // Calibration trusts only a tick strictly inside the bubble;
            // a loose tick match may only silence a bubble, never flip
            // which side we believe is babar's.
            val strictTick = strictTickNodes.any { tick ->
                bounds.contains(tick.bounds.centerX(), tick.bounds.centerY())
            }
            Bubble(mainText, bounds, hasTick, strictTick)
        }.filter { it.text.length >= 2 }
    }

    companion object {
        private const val SCAN_DEBOUNCE_MS = 350L

        // WhatsApp chrome that is not a message, English and Urdu.
        private val UI_STRINGS = setOf(
            "online", "typing…", "typing...", "message", "messages",
            "آن لائن", "لکھ رہا ہے…", "لکھ رہی ہے…", "پیغام",
            "today", "yesterday", "آج", "کل",
            "messages are end-to-end encrypted",
            "پیغامات اینڈ ٹو اینڈ خفیہ ہیں"
        )
    }
}
