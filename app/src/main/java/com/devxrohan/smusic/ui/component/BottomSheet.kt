package com.devxrohan.smusic.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.devxrohan.smusic.constants.NavigationBarAnimationSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.pow

/**
 * Bottom Sheet
 */
@Composable
fun BottomSheet(
    state: BottomSheetState,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(
        topStart = if (!state.isExpanded) 16.dp else 0.dp,
        topEnd = if (!state.isExpanded) 16.dp else 0.dp
    ),
    background: @Composable BoxScope.() -> Unit = { },
    onDismiss: (() -> Unit)? = null,
    // Lets the host slide the collapsed content (mini player) down/up, e.g. when the navigation bar hides.
    collapsedContentOffsetY: () -> Dp = { 0.dp },
    collapsedContent: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    if (state.isHidden) return

    Box(
        modifier = modifier
            .graphicsLayer {
                // background fades during about 10%-61% progress
                alpha = (1.4f * (state.progress.coerceAtLeast(0.1f) - 0.1f).pow(0.5f)).coerceIn(0f, 1f)
            }
            .fillMaxSize(),
        content = background
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .offset {
                val y = (state.expandedBound - state.value)
                    .roundToPx()
                    .coerceAtLeast(0)
                IntOffset(x = 0, y = y)
            }
            .clip(shape)
            // While collapsed the host may slide the mini player down (nav bar hidden). The touch area of the
            // sheet must follow it, otherwise the strip above the mini player swallows every tap / drag meant
            // for the page underneath. The strip is cut out of the measured area, so it is never hit-tested.
            .layout { measurable, constraints ->
                val deadZone =
                    if (state.isCollapsed) collapsedContentOffsetY().roundToPx().coerceAtLeast(0) else 0
                val placeable = measurable.measure(constraints.offset(vertical = -deadZone))
                layout(placeable.width, placeable.height + deadZone) {
                    placeable.place(0, deadZone)
                }
            }
            .pointerInput(state) {
                val velocityTracker = VelocityTracker()

                detectVerticalDragGestures(
                    onVerticalDrag = { change, dragAmount ->
                        velocityTracker.addPointerInputChange(change)
                        state.dispatchRawDelta(dragAmount)
                    },
                    onDragCancel = {
                        velocityTracker.resetTracking()
                        state.snapTo(state.collapsedBound)
                    },
                    onDragEnd = {
                        val velocity = -velocityTracker.calculateVelocity().y
                        velocityTracker.resetTracking()
                        state.performFling(velocity, onDismiss)
                    }
                )
            }
    ) {
        if (state.isExpandedOrExpanding) {
            BackHandler(onBack = state::collapseSoft)
        }

        if (state.isAboveCollapsed) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = ((state.progress - 0.25f) * 4).coerceIn(0f, 1f)
                    },
                content = content
            )
        }

        if (!state.isExpanded && (onDismiss == null || !state.isDismissed)) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        alpha = 1f - (state.progress * 4).coerceAtMost(1f)
                    }
                    .fillMaxWidth()
                    // The touch area is cut by the dead zone above, but this slot keeps its full height.
                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                    .height(state.collapsedBound),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset {
                            // When collapsed the sheet itself is already moved down by this amount (see above).
                            val shift = collapsedContentOffsetY().roundToPx()
                            val moved = if (state.isCollapsed) shift.coerceAtLeast(0) else 0
                            IntOffset(0, shift - moved)
                        }
                        .fillMaxWidth()
                        // Restrict collapsed hit targets to the visible peek strip so they cannot intercept
                        // content above it.
                        .height(com.devxrohan.smusic.constants.MiniPlayerHeight.coerceAtMost(state.collapsedBound))
                        .pointerInput(state) {
                            detectTapGestures(onTap = { state.expandSoft() })
                        },
                    content = collapsedContent
                )
            }
        }
    }
}

@Stable
class BottomSheetState(
    draggableState: DraggableState,
    private val coroutineScope: CoroutineScope,
    private val animatable: Animatable<Dp, AnimationVector1D>,
    private val onAnchorChanged: (Int) -> Unit,
    val collapsedBound: Dp,
    initialAnchor: Int = dismissedAnchor,
) : DraggableState by draggableState {
    val dismissedBound: Dp
        get() = animatable.lowerBound!!

    val expandedBound: Dp
        get() = animatable.upperBound!!

    val value by animatable.asState()

    // Track requested sheet anchors synchronously; settled-state flags update after animation completes.
    var targetAnchor by mutableIntStateOf(initialAnchor)
        private set

    val isExpandedOrExpanding: Boolean
        get() = targetAnchor == expandedAnchor

    val isDismissed by derivedStateOf {
        value == animatable.lowerBound!!
    }

    val isCollapsed by derivedStateOf {
        value == collapsedBound
    }

    val isExpanded by derivedStateOf {
        value == animatable.upperBound
    }

    internal val isHidden by derivedStateOf { value <= 0.dp }
    internal val isAboveCollapsed by derivedStateOf { value > collapsedBound }

    val progress by derivedStateOf {
        val travel = expandedBound - collapsedBound
        if (travel > 0.dp) (value - collapsedBound) / travel
        else if (isExpandedOrExpanding) 1f else 0f
    }

    private fun updateAnchor(anchor: Int) {
        targetAnchor = anchor
        onAnchorChanged(anchor)
    }

    fun collapse(animationSpec: AnimationSpec<Dp>) {
        updateAnchor(collapsedAnchor)
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            animatable.animateTo(collapsedBound, animationSpec)
        }
    }

    fun expand(animationSpec: AnimationSpec<Dp>) {
        updateAnchor(expandedAnchor)
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            animatable.animateTo(animatable.upperBound!!, animationSpec)
        }
    }

    private fun collapse() {
        collapse(SpringSpec())
    }

    private fun expand() {
        expand(SpringSpec())
    }

    fun collapseSoft() {
        collapse(spring(stiffness = Spring.StiffnessMediumLow))
    }

    fun expandSoft() {
        expand(spring(stiffness = Spring.StiffnessMediumLow))
    }

    fun dismiss() {
        updateAnchor(dismissedAnchor)
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            animatable.animateTo(animatable.lowerBound!!)
        }
    }

    fun snapTo(value: Dp) {
        updateAnchor(
            when (value) {
                expandedBound -> expandedAnchor
                collapsedBound -> collapsedAnchor
                dismissedBound -> dismissedAnchor
                else -> collapsedAnchor
            },
        )
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            animatable.snapTo(value)
        }
    }

    fun performFling(velocity: Float, onDismiss: (() -> Unit)?) {
        if (velocity > 250) {
            expand()
        } else if (velocity < -250) {
            if (value <= collapsedBound) {
                dismiss()
                onDismiss?.invoke()
            } else {
                collapse()
            }
        } else {
            val l0 = dismissedBound
            val l1 = (collapsedBound - dismissedBound) / 2 + dismissedBound
            val l2 = (expandedBound - collapsedBound) / 2 + collapsedBound

            when {
                value <= l1 -> {
                    dismiss()
                    onDismiss?.invoke()
                }
                value <= l2 -> collapse()
                else -> expand()
            }
        }
    }

    val preUpPostDownNestedScrollConnection
        get() = object : NestedScrollConnection {
            var isTopReached = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val isSheetDragging = value < expandedBound
                if (isSheetDragging && source == NestedScrollSource.UserInput) {
                    dispatchRawDelta(available.y)
                    return available
                }

                if (isExpanded && available.y < 0) {
                    isTopReached = false
                }

                return if (isTopReached && available.y < 0 && source == NestedScrollSource.UserInput) {
                    dispatchRawDelta(available.y)
                    available
                } else {
                    Offset.Zero
                }
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (!isTopReached) {
                    isTopReached = consumed.y == 0f && available.y > 0
                }

                return if (isTopReached && source == NestedScrollSource.UserInput) {
                    dispatchRawDelta(available.y)
                    available
                } else {
                    Offset.Zero
                }
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val isSheetDragging = value < expandedBound
                return if (isSheetDragging || isTopReached) {
                    val velocity = -available.y
                    performFling(velocity, null)
                    available
                } else {
                    Velocity.Zero
                }
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                isTopReached = false
                return Velocity.Zero
            }
        }
}

const val expandedAnchor = 2
const val collapsedAnchor = 1
const val dismissedAnchor = 0

@Composable
fun rememberBottomSheetState(
    dismissedBound: Dp,
    expandedBound: Dp,
    collapsedBound: Dp = dismissedBound,
    initialAnchor: Int = dismissedAnchor,
): BottomSheetState {
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    var previousAnchor by rememberSaveable {
        mutableIntStateOf(initialAnchor)
    }
    val lowerBound = dismissedBound.coerceAtMost(expandedBound)
    val peekBound = collapsedBound.coerceIn(lowerBound, expandedBound)
    fun anchorPosition(anchor: Int): Dp = when (anchor) {
        expandedAnchor -> expandedBound
        collapsedAnchor -> peekBound
        dismissedAnchor -> lowerBound
        else -> error("Unknown BottomSheet anchor")
    }

    val animatable = remember {
        Animatable(anchorPosition(previousAnchor), Dp.VectorConverter)
    }
    val state = remember(lowerBound, expandedBound, peekBound, density, coroutineScope) {
        animatable.updateBounds(lowerBound, expandedBound)

        BottomSheetState(
            draggableState = DraggableState { delta ->
                coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                    animatable.snapTo(animatable.value - with(density) { delta.toDp() })
                }
            },
            onAnchorChanged = { previousAnchor = it },
            coroutineScope = coroutineScope,
            animatable = animatable,
            collapsedBound = peekBound,
            initialAnchor = previousAnchor,
        )
    }
    LaunchedEffect(state) {
        val position = anchorPosition(state.targetAnchor)
        if (animatable.value != position) {
            animatable.animateTo(position, NavigationBarAnimationSpec)
        }
    }
    return state
}

@Composable
fun Modifier.bottomSheetDraggable(
    state: BottomSheetState,
    onDismiss: (() -> Unit)? = null
): Modifier {
    val playerConnection = com.devxrohan.smusic.LocalPlayerConnection.current
    val actualOnDismiss: () -> Unit = onDismiss ?: {
        playerConnection?.service?.clearAutomix()
        playerConnection?.player?.stop()
        playerConnection?.player?.clearMediaItems()
    }
    return this.pointerInput(state) {
        val velocityTracker = VelocityTracker()

        detectVerticalDragGestures(
            onVerticalDrag = { change, dragAmount ->
                velocityTracker.addPointerInputChange(change)
                state.dispatchRawDelta(dragAmount)
            },
            onDragCancel = {
                velocityTracker.resetTracking()
                state.snapTo(state.collapsedBound)
            },
            onDragEnd = {
                val velocity = -velocityTracker.calculateVelocity().y
                velocityTracker.resetTracking()
                state.performFling(velocity, actualOnDismiss)
            }
        )
    }
}
