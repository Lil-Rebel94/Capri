package dev.capri.companion

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Relic 1's work-mode identity: a continuously forming red/green digital core.
 * It is deliberately independent of the portrait assets used by Relic 2–5.
 */
internal class CapriDigitalCoreView(context: Context) : View(context), SensorEventListener {
    private data class Point3(val x: Float, val y: Float, val z: Float)

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val red = Color.rgb(255, 69, 107)       // Capri HUD red: #ff456b
    private val green = Color.rgb(36, 232, 121)    // Capri HUD green: #24e879
    private val paleGreen = Color.rgb(154, 255, 181)
    private val nodeCount =  forty
    private val sourcePoints = List(nodeCount) { index ->
        val a = index * 2.3999632f
        val r = 0.28f + ((index * 37 % 67) / 100f)
        Point3(cos(a) * r, sin(a) * r, (((index * 19) % 31) - 15) / 28f)
    }
    private val tiltMatrix = FloatArray(9)
    private val orientation = FloatArray(3)
    private var tiltX = 0f
    private var tiltY = 0f
    private var targetTiltX = 0f
    private var targetTiltY = 0f
    private var sensorRegistered = false
    private var startedAt = System.nanoTime()

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setBackgroundColor(Color.TRANSPARENT)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startedAt = System.nanoTime()
        registerSensorIfNeeded()
        postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        unregisterSensor()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) {
            registerSensorIfNeeded()
            postInvalidateOnAnimation()
        } else {
            unregisterSensor()
        }
    }

    private fun registerSensorIfNeeded() {
        if (!sensorRegistered && isShown && rotationSensor != null) {
            sensorRegistered = sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    private fun unregisterSensor() {
        if (sensorRegistered) sensorManager.unregisterListener(this)
        sensorRegistered = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
        SensorManager.getRotationMatrixFromVector(tiltMatrix, event.values)
        SensorManager.getOrientation(tiltMatrix, orientation)
        // Small, clamped perspective shifts feel holographic without making the UI swim.
        targetTiltY = orientation[1].coerceIn(-0.30f, 0.30f)
        targetTiltX = orientation[2].coerceIn(-0.30f, 0.30f)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (visibility != VISIBLE || width == 0 || height == 0) return

        tiltX += (targetTiltX - tiltX) * 0.10f
        tiltY += (targetTiltY - tiltY) * 0.10f

        val cx = width * 0.5f
        val cy = height * 0.485f
        val rx = width * 0.405f
        val ry = min(width * 0.285f, height * 0.165f)
        val time = (System.nanoTime() - startedAt) / 1_000_000_000f
        val cycle = (time % 16f) / 16f
        val morph = when {
            cycle < 0.21875f -> smooth(cycle / 0.21875f)
            cycle < 0.65625f -> 1f
            cycle < 0.875f -> 1f - smooth((cycle - 0.65625f) / 0.21875f)
            else -> 0f
        }
        val orbital = morph > 0.02f
        val spin = time * 0.24f
        val maskRadius = maxOf(rx * 1.16f, ry * 1.55f)
        maskPaint.shader = RadialGradient(
            cx, cy, maskRadius,
            intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT),
            floatArrayOf(0f, 0.73f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, maskRadius, maskPaint)
        maskPaint.shader = null

        val projected = sourcePoints.mapIndexed { index, source ->
            val target = orbitalPoint(index, rx, ry, spin)
            val p = Point3(
                mix(source.x * rx, target.x, morph),
                mix(source.y * ry, target.y, morph),
                mix(source.z * rx * 0.48f, target.z, morph)
            )
            project(p, cx, cy, rx)
        }

        // The network begins as loose red connections, then its points become orbital paths.
        val connectionAlpha = (255f * (1f - morph * 0.72f)).toInt().coerceIn(55, 255)
        for (i in projected.indices) {
            val a = projected[i]
            val b = projected[(i + 1) % projected.size]
            val c = projected[(i + 5) % projected.size]
            linePaint.color = withAlpha(if (i % 4 == 0) green else red, connectionAlpha)
            linePaint.strokeWidth = if (i % 4 == 0) 1.45f else 1.0f
            canvas.drawLine(a.x, a.y, b.x, b.y, linePaint)
            if (i % 3 == 0) canvas.drawLine(a.x, a.y, c.x, c.y, linePaint)
        }

        // Three independently tilted orbital tracks form the second state.
        val ringAlpha = (255f * morph).toInt().coerceIn(0, 255)
        if (ringAlpha > 0) {
            drawOrbit(canvas, cx, cy, rx, ry, spin, 1.00f, 0.00f, red, ringAlpha)
            drawOrbit(canvas, cx, cy, rx, ry, spin + 0.9f, 0.76f, 0.72f, green, ringAlpha)
            drawOrbit(canvas, cx, cy, rx, ry, spin - 0.65f, 0.52f, -0.88f, red, ringAlpha)
            drawAxis(canvas, cx, cy, rx, ry, spin, ringAlpha)
        }

        // A concentrated mixed-color nucleus ties the two visual states together.
        val pulse = 0.78f + 0.22f * sin(time * 2.4f)
        dotPaint.color = withAlpha(red, 210)
        canvas.drawCircle(cx, cy, 5.5f * pulse, dotPaint)
        dotPaint.color = withAlpha(green, 210)
        canvas.drawCircle(cx + 5f * sin(time), cy - 3f * cos(time * 0.8f), 3.2f * pulse, dotPaint)
        dotPaint.color = withAlpha(paleGreen, 150)
        canvas.drawCircle(cx, cy, 1.7f, dotPaint)

        // Fine particles drift around the structure in both states.
        for (i in 0 until 18) {
            val angle = i * (2f * PI.toFloat() / 18f) + time * (0.10f + (i % 3) * 0.025f)
            val distance = 0.82f + 0.10f * sin(time * 0.7f + i)
            val p = project(Point3(cos(angle) * rx * distance, sin(angle) * ry * distance, sin(angle * 2f) * rx * 0.12f), cx, cy, rx)
            dotPaint.color = withAlpha(if (i % 3 == 0) green else red, (90 + 100 * (0.5f + 0.5f * sin(time + i))).toInt())
            canvas.drawCircle(p.x, p.y, if (i % 4 == 0) 2.2f else 1.3f, dotPaint)
        }
        postInvalidateOnAnimation()
    }

    private fun orbitalPoint(index: Int, rx: Float, ry: Float, spin: Float): Point3 {
        val ring = index % 3
        val step = index / 3
        val angle = step * (2f * PI.toFloat() / 14f) + spin
        return when (ring) {
            0 -> Point3(cos(angle) * rx * 0.96f, sin(angle) * ry * 0.60f, 0f)
            1 -> Point3(cos(angle) * rx * 0.73f, sin(angle) * ry * 0.30f + cos(angle) * ry * 0.18f, sin(angle) * rx * 0.34f)
            else -> Point3(cos(angle) * rx * 0.49f, sin(angle) * ry * 0.88f, -cos(angle) * rx * 0.24f)
        }
    }

    private fun drawOrbit(canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, spin: Float, scale: Float, tilt: Float, color: Int, alpha: Int) {
        val points = 96
        path.reset()
        for (i in 0..points) {
            val a = i * (2f * PI.toFloat() / points) + spin
            val x = cos(a) * rx * scale
            val baseY = sin(a) * ry * scale
            val z = sin(a) * rx * tilt
            val p = project(Point3(x, baseY + z * 0.20f, z), cx, cy, rx)
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        linePaint.color = withAlpha(color, (alpha * 0.22f).toInt())
        linePaint.strokeWidth = 6f
        canvas.drawPath(path, linePaint)
        linePaint.color = withAlpha(color, alpha)
        linePaint.strokeWidth = 1.8f
        canvas.drawPath(path, linePaint)
        // Short orbital ticks add the mechanical HUD character without labels or numerals.
        for (i in 0 until 12) {
            val a = i * (2f * PI.toFloat() / 12f) + spin
            val x = cos(a) * rx * scale * 1.04f
            val y = sin(a) * ry * scale * 1.04f
            val p = project(Point3(x, y, sin(a) * rx * tilt), cx, cy, rx)
            dotPaint.color = withAlpha(color, alpha)
            canvas.drawCircle(p.x, p.y, 1.8f, dotPaint)
        }
    }

    private fun drawAxis(canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, spin: Float, alpha: Int) {
        val start = project(Point3(-rx * 0.82f, -ry * 0.92f, -rx * 0.18f), cx, cy, rx)
        val end = project(Point3(rx * 0.82f, ry * 0.92f, rx * 0.18f), cx, cy, rx)
        linePaint.color = withAlpha(green, (alpha * 0.65f).toInt())
        linePaint.strokeWidth = 1.5f
        linePaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(9f, 11f), spin * 5f)
        canvas.drawLine(start.x, start.y, end.x, end.y, linePaint)
        linePaint.pathEffect = null
    }

    private data class Point2(val x: Float, val y: Float)

    private fun project(point: Point3, cx: Float, cy: Float, focal: Float): Point2 {
        val cyaw = cos(tiltY)
        val syaw = sin(tiltY)
        val cp = cos(tiltX)
        val sp = sin(tiltX)
        val x1 = point.x * cyaw + point.z * syaw
        val z1 = -point.x * syaw + point.z * cyaw
        val y2 = point.y * cp - z1 * sp
        val z2 = point.y * sp + z1 * cp
        val perspective = (focal * 2.8f / (focal * 2.8f + z2)).coerceIn(0.72f, 1.32f)
        return Point2(cx + x1 * perspective, cy + y2 * perspective)
    }

    private fun smooth(value: Float): Float {
        val v = value.coerceIn(0f, 1f)
        return v * v * (3f - 2f * v)
    }

    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00ffffff) or (alpha.coerceIn(0, 255) shl 24)

    companion object { private const val forty = 42 }
}
