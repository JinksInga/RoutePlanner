package com.routeplanner.app.services

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.LinearLayout
import kotlin.math.abs

class DraggableOverlayLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val touchSlop =
        ViewConfiguration.get(context).scaledTouchSlop

    private var initialRawX = 0f
    private var initialRawY = 0f
    private var isDragging = false
    var onDragStart: (() -> Unit)? = null
    var onDrag: ((Float, Float) -> Unit)? = null

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {

        when (event.actionMasked) {

            MotionEvent.ACTION_DOWN -> {
                initialRawX = event.rawX
                initialRawY = event.rawY
                isDragging = false
            }

            MotionEvent.ACTION_MOVE -> {
                val deltaX = event.rawX - initialRawX
                val deltaY = event.rawY - initialRawY

                if (
                    !isDragging &&
                    (abs(deltaX) > touchSlop ||
                            abs(deltaY) > touchSlop)
                ) {
                    isDragging = true
                    onDragStart?.invoke()
                    return true
                }
            }
        }

        return isDragging
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {

        when (event.actionMasked) {

            MotionEvent.ACTION_DOWN -> {
                return true
            }

            MotionEvent.ACTION_MOVE -> {

                val deltaX = event.rawX - initialRawX
                val deltaY = event.rawY - initialRawY

                if (
                    !isDragging &&
                    (abs(deltaX) > touchSlop ||
                            abs(deltaY) > touchSlop)
                ) {
                    isDragging = true
                    onDragStart?.invoke()
                }

                if (isDragging) {
                    onDrag?.invoke(deltaX, deltaY)
                }
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                isDragging = false
            }
        }

        return true
    }

}