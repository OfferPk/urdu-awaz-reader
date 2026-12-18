package pk.offer.urduawaz.core

enum class BubbleDirection { INCOMING, OUTGOING, UNKNOWN }

/**
 * Decides whether a WhatsApp bubble is Muse's (incoming) or babar's own
 * (outgoing). Babar's own messages must NEVER be read, so anything we
 * cannot classify with confidence is UNKNOWN and is ignored.
 *
 * Signals, strongest first:
 * 1. A delivery tick (✓ / "Read" / "Delivered" / "Sent" content
 *    description) exists only on babar's own messages -> OUTGOING.
 * 2. Alignment: incoming bubbles hug the start edge, outgoing bubbles hug
 *    the end edge. "Start" is the left in an English (LTR) WhatsApp and
 *    the right in an Urdu (RTL) WhatsApp, so the caller detects the layout
 *    direction from the header back-button position and passes [layoutRtl].
 *    A long bubble still leaves a clearly bigger gap on the opposite side
 *    because WhatsApp caps bubble width well below full screen width.
 * Colour is NEVER used: the accessibility tree does not expose bubble
 * colour, themes change it, and reading pixels would waste battery and
 * break easily. Position and tick only.
 * 3. Centered system notices (encryption banner, date pills) have big
 *    gaps on both sides -> UNKNOWN.
 */
object BubbleClassifier {

    fun classify(
        bubbleLeft: Int,
        bubbleRight: Int,
        screenWidth: Int,
        layoutRtl: Boolean,
        hasDeliveryTick: Boolean
    ): BubbleDirection {
        if (hasDeliveryTick) return BubbleDirection.OUTGOING
        if (screenWidth <= 0 || bubbleRight <= bubbleLeft) return BubbleDirection.UNKNOWN

        val leftGap = bubbleLeft
        val rightGap = screenWidth - bubbleRight
        val startGap = if (layoutRtl) rightGap else leftGap
        val endGap = if (layoutRtl) leftGap else rightGap

        // A bubble hugging neither edge is a centered system notice.
        val edgeLimit = screenWidth * 0.22
        val hugStart = startGap <= edgeLimit
        val hugEnd = endGap <= edgeLimit
        if (!hugStart && !hugEnd) return BubbleDirection.UNKNOWN

        // Require a clear winner; a near-full-width bubble is ambiguous.
        val margin = screenWidth * 0.06
        return when {
            startGap + margin < endGap -> BubbleDirection.INCOMING
            endGap + margin < startGap -> BubbleDirection.OUTGOING
            else -> BubbleDirection.UNKNOWN
        }
    }

    /**
     * Layout direction from the header: the back button sits at the start
     * edge. Back button in the left half -> LTR; right half -> RTL.
     * Returns null when there is no usable back-button position.
     */
    fun layoutRtlFromBackButton(backButtonCenterX: Int?, screenWidth: Int): Boolean? {
        if (backButtonCenterX == null || screenWidth <= 0) return null
        return backButtonCenterX > screenWidth / 2
    }

    /**
     * Empirical calibration: a ticked bubble is certainly babar's own, so
     * the side it hugs IS the outgoing side on this phone, whatever the
     * layout direction. This settles the RTL question from direct evidence
     * instead of an assumption: if WhatsApp mirrors bubbles in an Urdu UI,
     * ticked bubbles hug the left and incoming is read from the right; if
     * it does not mirror, ticked bubbles hug the right as usual.
     * Returns null when the ticked bubble is too wide/centered to tell.
     */
    fun outgoingSideFromTickedBubble(
        bubbleLeft: Int,
        bubbleRight: Int,
        screenWidth: Int
    ): ScreenSide? {
        if (screenWidth <= 0 || bubbleRight <= bubbleLeft) return null
        val leftGap = bubbleLeft
        val rightGap = screenWidth - bubbleRight
        val margin = screenWidth * 0.06
        return when {
            rightGap + margin < leftGap -> ScreenSide.RIGHT
            leftGap + margin < rightGap -> ScreenSide.LEFT
            else -> null
        }
    }

    /**
     * Is a stored side calibration still trustworthy? It was learned
     * under a particular header layout (back-button side). If the back
     * button has since moved to the other side, the phone UI language /
     * layout direction changed and the calibrated side may now be
     * flipped — drop it and re-derive rather than risk reading babar's
     * own bubble (v2.1 audit). A legitimate disagreement (RTL UI where
     * WhatsApp does not mirror bubbles: back right, outgoing right) is
     * preserved, because the pair was stored together. Unknown current
     * back side keeps the calibration: no evidence anything changed.
     */
    fun calibrationStillValid(
        backSideAtCalibration: ScreenSide?,
        currentBackSide: ScreenSide?
    ): Boolean =
        backSideAtCalibration == null || currentBackSide == null ||
            backSideAtCalibration == currentBackSide

    /** Which side is the header back button on? Null when unknown. */
    fun backButtonSide(backButtonCenterX: Int?, screenWidth: Int): ScreenSide? {
        val rtl = layoutRtlFromBackButton(backButtonCenterX, screenWidth) ?: return null
        return if (rtl) ScreenSide.RIGHT else ScreenSide.LEFT
    }

    /**
     * Classify once the outgoing side is known (calibrated from a ticked
     * bubble, or derived from the header back button). Hard rule: a bubble
     * on the outgoing side, or with a tick, is NEVER incoming. Only a
     * bubble clearly hugging the opposite side is incoming.
     */
    fun classifyByOutgoingSide(
        bubbleLeft: Int,
        bubbleRight: Int,
        screenWidth: Int,
        outgoingSide: ScreenSide,
        hasDeliveryTick: Boolean
    ): BubbleDirection {
        if (hasDeliveryTick) return BubbleDirection.OUTGOING
        if (screenWidth <= 0 || bubbleRight <= bubbleLeft) return BubbleDirection.UNKNOWN
        val leftGap = bubbleLeft
        val rightGap = screenWidth - bubbleRight
        val outgoingGap = if (outgoingSide == ScreenSide.RIGHT) rightGap else leftGap
        val incomingGap = if (outgoingSide == ScreenSide.RIGHT) leftGap else rightGap
        val edgeLimit = screenWidth * 0.22
        if (outgoingGap > edgeLimit && incomingGap > edgeLimit) return BubbleDirection.UNKNOWN
        val margin = screenWidth * 0.06
        return when {
            incomingGap + margin < outgoingGap -> BubbleDirection.INCOMING
            outgoingGap + margin < incomingGap -> BubbleDirection.OUTGOING
            else -> BubbleDirection.UNKNOWN
        }
    }

    /**
     * Exact tick descriptions WhatsApp puts on babar's own messages, in
     * the phone languages babar may meet. Only these exact forms may
     * CALIBRATE which side is outgoing: a false calibration could flip
     * who gets read, so calibration stays strict.
     */
    fun isStrictTickDescription(description: String?): Boolean {
        val d = TextLogic.normalize(description ?: "").lowercase()
        return d in setOf(
            "read", "delivered", "sent", "pending", "seen",
            "پڑھا گیا", "پہنچ گیا", "بھیجا گیا", "زیر التواء",
            "पढ़ा गया", "डिलीवर किया गया", "भेजा गया",
            "تمت القراءة", "تم التسليم", "تم الإرسال",
            "পড়া হয়েছে", "পৌঁছেছে", "পাঠানো হয়েছে"
        )
    }

    /**
     * Loose tick detection used only to SILENCE a bubble (safe direction:
     * a false positive merely stays quiet). Never used for calibration.
     */
    fun isDeliveryTickDescription(description: String?): Boolean {
        val d = TextLogic.normalize(description ?: "").lowercase()
        if (d.isEmpty()) return false
        if (isStrictTickDescription(d)) return true
        if (d.contains("✓") || d.contains("✔")) return true
        return listOf(
            "read ", "delivered ", "sent ", "message read",
            "message delivered", "message sent"
        ).any { d.startsWith(it) }
    }
}

enum class ScreenSide { LEFT, RIGHT }
