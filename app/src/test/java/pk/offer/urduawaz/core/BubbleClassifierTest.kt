package pk.offer.urduawaz.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The position/tick rule: babar's bubble is on the outgoing side (right in
 * an English WhatsApp) and/or carries a tick, and is NEVER read. Only a
 * bubble clearly on the incoming side is read. Ambiguous means silence.
 * Colour is never used.
 */
class BubbleClassifierTest {

    private val width = 1080

    @Test
    fun leftBubbleIsIncomingInLtr() {
        // Muse's short bubble hugging the left edge.
        assertEquals(
            BubbleDirection.INCOMING,
            BubbleClassifier.classify(40, 420, width, layoutRtl = false, hasDeliveryTick = false)
        )
    }

    @Test
    fun rightBubbleIsOutgoingInLtrAndNeverRead() {
        // Babar's short bubble hugging the right edge.
        assertEquals(
            BubbleDirection.OUTGOING,
            BubbleClassifier.classify(660, 1040, width, layoutRtl = false, hasDeliveryTick = false)
        )
    }

    @Test
    fun longBubblesStillClassifyByGap() {
        // Long incoming: left gap small, right gap ~22% of width.
        assertEquals(
            BubbleDirection.INCOMING,
            BubbleClassifier.classify(40, 840, width, layoutRtl = false, hasDeliveryTick = false)
        )
        // Long outgoing: right gap small, left gap ~22%.
        assertEquals(
            BubbleDirection.OUTGOING,
            BubbleClassifier.classify(240, 1040, width, layoutRtl = false, hasDeliveryTick = false)
        )
    }

    @Test
    fun tickAlwaysMeansOutgoingEvenOnLeft() {
        assertEquals(
            BubbleDirection.OUTGOING,
            BubbleClassifier.classify(40, 420, width, layoutRtl = false, hasDeliveryTick = true)
        )
        assertEquals(
            BubbleDirection.OUTGOING,
            BubbleClassifier.classifyByOutgoingSide(
                40, 420, width, ScreenSide.RIGHT, hasDeliveryTick = true
            )
        )
    }

    @Test
    fun centeredSystemNoticeIsUnknown() {
        // Encryption banner / date pill in the middle: silence.
        assertEquals(
            BubbleDirection.UNKNOWN,
            BubbleClassifier.classify(300, 780, width, layoutRtl = false, hasDeliveryTick = false)
        )
    }

    @Test
    fun nearFullWidthBubbleIsUnknown() {
        assertEquals(
            BubbleDirection.UNKNOWN,
            BubbleClassifier.classify(30, 1050, width, layoutRtl = false, hasDeliveryTick = false)
        )
    }

    @Test
    fun rtlLayoutFlipsSides() {
        // Urdu (RTL) WhatsApp: incoming hugs the right, outgoing the left.
        assertEquals(
            BubbleDirection.INCOMING,
            BubbleClassifier.classify(660, 1040, width, layoutRtl = true, hasDeliveryTick = false)
        )
        assertEquals(
            BubbleDirection.OUTGOING,
            BubbleClassifier.classify(40, 420, width, layoutRtl = true, hasDeliveryTick = false)
        )
    }

    @Test
    fun backButtonTellsLayoutDirection() {
        assertEquals(false, BubbleClassifier.layoutRtlFromBackButton(60, width))
        assertEquals(true, BubbleClassifier.layoutRtlFromBackButton(1020, width))
        assertNull(BubbleClassifier.layoutRtlFromBackButton(null, width))
    }

    @Test
    fun tickedBubbleCalibratesOutgoingSide() {
        // Ticked bubble on the right: outgoing is right (English UI).
        assertEquals(
            ScreenSide.RIGHT,
            BubbleClassifier.outgoingSideFromTickedBubble(660, 1040, width)
        )
        // Ticked bubble on the left: outgoing is left (mirrored RTL UI).
        assertEquals(
            ScreenSide.LEFT,
            BubbleClassifier.outgoingSideFromTickedBubble(40, 420, width)
        )
        // Too wide to tell: no calibration, caller must fail silent.
        assertNull(BubbleClassifier.outgoingSideFromTickedBubble(30, 1050, width))
    }

    @Test
    fun calibratedSideGovernsReading() {
        // Calibrated outgoing = LEFT (RTL phone): right bubble is Muse's.
        assertEquals(
            BubbleDirection.INCOMING,
            BubbleClassifier.classifyByOutgoingSide(
                660, 1040, width, ScreenSide.LEFT, hasDeliveryTick = false
            )
        )
        // ...and the left bubble is babar's, never read.
        assertEquals(
            BubbleDirection.OUTGOING,
            BubbleClassifier.classifyByOutgoingSide(
                40, 420, width, ScreenSide.LEFT, hasDeliveryTick = false
            )
        )
        // Ambiguous centre stays silent under either calibration.
        assertEquals(
            BubbleDirection.UNKNOWN,
            BubbleClassifier.classifyByOutgoingSide(
                300, 780, width, ScreenSide.LEFT, hasDeliveryTick = false
            )
        )
        assertEquals(
            BubbleDirection.UNKNOWN,
            BubbleClassifier.classifyByOutgoingSide(
                300, 780, width, ScreenSide.RIGHT, hasDeliveryTick = false
            )
        )
    }

    @Test
    fun tickDescriptionsRecognised() {
        assertTrue(BubbleClassifier.isDeliveryTickDescription("Read"))
        assertTrue(BubbleClassifier.isDeliveryTickDescription("Delivered"))
        assertTrue(BubbleClassifier.isDeliveryTickDescription("Sent"))
        assertEquals(false, BubbleClassifier.isDeliveryTickDescription("online"))
        assertEquals(false, BubbleClassifier.isDeliveryTickDescription(null))
    }
}
