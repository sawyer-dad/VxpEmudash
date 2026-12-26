package com.vxpemu.android.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.vxpemu.android.emulator.NativeBridge
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Presents the core's RGB565 frames and forwards touch as libretro pointer input. */
class EmulatorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private var bitmap: Bitmap? = null
    private var frameWidth = 0
    private var frameHeight = 0
    private var pixelBuffer: ByteBuffer? = null
    private val paint = android.graphics.Paint(
        android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.DITHER_FLAG,
    )
    private val imageRect = RectF()

    init {
        isFocusable = true
        isClickable = true
    }

    /** Must be called on the UI thread after a native frame has been produced. */
    fun updateFrame() {
        val width = NativeBridge.nativeFrameWidth()
        val height = NativeBridge.nativeFrameHeight()
        if (width <= 0 || height <= 0 || width > 4096 || height > 4096) return
        val count = width * height
        var buffer = pixelBuffer
        if (buffer == null || buffer.capacity() < count * 4) {
            buffer = ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder())
            pixelBuffer = buffer
        }
        if (!NativeBridge.nativeCopyFrame(buffer)) return
        if (bitmap == null || bitmap!!.width != width || bitmap!!.height != height) {
            bitmap?.recycle()
            bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            frameWidth = width
            frameHeight = height
        }
        val pixels = buffer.asIntBuffer()
        pixels.position(0)
        pixels.limit(count)
        bitmap?.copyPixelsFromBuffer(pixels)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(android.graphics.Color.BLACK)
        val current = bitmap ?: return
        updateImageRect(current)
        canvas.drawBitmap(current, null, Rect(
            imageRect.left.toInt(),
            imageRect.top.toInt(),
            imageRect.right.toInt(),
            imageRect.bottom.toInt(),
        ), paint)
    }

    private fun updateImageRect(current: Bitmap) {
        val scale = minOf(width.toFloat() / current.width, height.toFloat() / current.height)
        val drawnWidth = current.width * scale
        val drawnHeight = current.height * scale
        val left = (width - drawnWidth) / 2f
        val top = (height - drawnHeight) / 2f
        imageRect.set(left, top, left + drawnWidth, top + drawnHeight)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val current = bitmap ?: return true
        if (frameWidth == 0 || frameHeight == 0) return true
        updateImageRect(current)
        val inside = imageRect.contains(event.x, event.y)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                if (inside) {
                    val normalizedX = ((event.x - imageRect.left) / imageRect.width()) * 2f - 1f
                    val normalizedY = ((event.y - imageRect.top) / imageRect.height()) * 2f - 1f
                    NativeBridge.nativeSetPointer(
                        (normalizedX.coerceIn(-1f, 1f) * 32767f).toInt(),
                        (normalizedY.coerceIn(-1f, 1f) * 32767f).toInt(),
                        true,
                    )
                } else {
                    NativeBridge.nativeSetPointer(0, 0, false)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                NativeBridge.nativeSetPointer(0, 0, false)
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                NativeBridge.nativeSetPointer(0, 0, false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDetachedFromWindow() {
        NativeBridge.nativeSetPointer(0, 0, false)
        super.onDetachedFromWindow()
    }
}
