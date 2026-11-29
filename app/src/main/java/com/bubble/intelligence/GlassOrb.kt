package com.bubble.intelligence

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.view.Choreographer
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal class GlassOrb(context: Context) : View(context), Choreographer.FrameCallback {
    var frameLimit = 60
    var working = false
    var interactive = false
    var reducedMotion = false
    var particles = 48
    var signal = 0f
    var intensity = .85f
    private var lastTap = 0L
    private var energy = 0f
    private var callbackPosted = false

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (!interactive) return super.onTouchEvent(event)
        if (event.actionMasked != android.view.MotionEvent.ACTION_DOWN) return true
        lastTap = android.os.SystemClock.uptimeMillis()
        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        performClick()
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
    var navigation: Navigation? = null
    private var navigationBlend = 0f
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
    }
    var voiceStudio = false
    var accent = Color.rgb(0, 255, 225)
    var measuredFps: Int? = null
        private set
    var renderer = "Canvas"
        private set
    private val shader = if (Build.VERSION.SDK_INT >= 33)
        runCatching { RuntimeShader(SHADER) }.getOrNull() else null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private var lens: RadialGradient? = null
    private var ribbon: LinearGradient? = null
    private var rim: LinearGradient? = null
    private var lastFrame = 0L
    private var windowStart = 0L
    private var samples = 0
    private var seconds = 0f

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimation()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateAnimation()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        updateAnimation()
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        super.onDetachedFromWindow()
    }

    private fun updateAnimation() {
        if (isAttachedToWindow && isShown && windowVisibility == VISIBLE) {
            if (!callbackPosted) {
                callbackPosted = true
                Choreographer.getInstance().postFrameCallback(this)
            }
        } else stopAnimation()
    }

    private fun stopAnimation() {
        Choreographer.getInstance().removeFrameCallback(this)
        callbackPosted = false
        measuredFps = null
        windowStart = 0
        samples = 0
    }

    override fun doFrame(frameTimeNanos: Long) {
        callbackPosted = false
        if (!isAttachedToWindow) return
        val visible = isShown && windowVisibility == VISIBLE
        val displayLimit = display?.refreshRate?.toInt()?.coerceIn(30, 120) ?: 60
        val interval = 1_000_000_000L / minOf(displayLimit, if (reducedMotion) 30 else frameLimit)
        if (visible && frameTimeNanos - lastFrame >= interval - 1_000_000L) {
            val delta = if (lastFrame == 0L) 0L else frameTimeNanos - lastFrame
            lastFrame = frameTimeNanos
            val step = (delta / 210_000_000f).coerceIn(0f, 1f)
            navigationBlend = (navigationBlend + if (navigation?.maneuver != null) step else -step).coerceIn(0f, 1f)
            val touch = (1f - (android.os.SystemClock.uptimeMillis() - lastTap) / 450f).coerceIn(0f, 1f)
            energy += (maxOf(signal, touch, if (working) .27f else 0f) - energy) * .19f
            seconds = if (reducedMotion) 0f else (frameTimeNanos % 240_000_000_000L) / 1_000_000_000f
            invalidate()
        }
        if (!visible) {
            measuredFps = null
            windowStart = 0
            samples = 0
        }
        updateAnimation()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val r = (minOf(w, h) * .42f).coerceAtLeast(1f)
        val cx = w / 2f
        val cy = h / 2f
        lens = RadialGradient(cx - r * .2f, cy - r * .5f, r * 1.6f,
            intArrayOf(0xff303453.toInt(), 0xe9121525.toInt(), 0xff070810.toInt()),
            floatArrayOf(0f, .56f, 1f), Shader.TileMode.CLAMP)
        ribbon = LinearGradient(cx-r, cy, cx+r, cy,
            intArrayOf(0xff1a7df7.toInt(), 0xff77ebfd.toInt(), Color.WHITE, 0xffaa7ff4.toInt(), 0xffff9870.toInt()),
            floatArrayOf(0f, .27f, .48f, .72f, 1f), Shader.TileMode.CLAMP)
        rim = LinearGradient(cx-r, cy-r, cx+r, cy+r,
            intArrayOf(0xffdbedff.toInt(), 0xff5d74b4.toInt(), 0xff28263d.toInt(), 0xffa79bfc.toInt()),
            null, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.nanoTime()
        if (windowStart == 0L) windowStart = now
        samples++
        if (now - windowStart >= 1_000_000_000L) {
            measuredFps = (samples * 1_000_000_000L / (now - windowStart)).toInt()
            windowStart = now
            samples = 0
        }
        if (Build.VERSION.SDK_INT >= 33 && shader != null && canvas.isHardwareAccelerated) {
            shader.setFloatUniform("res", width.toFloat(), height.toFloat())
            shader.setFloatUniform("t", seconds)
            shader.setFloatUniform("activity", if (reducedMotion) 0f else energy)
            shader.setFloatUniform("glowLevel", intensity)
            shader.setFloatUniform("nav", navigationBlend)
            shader.setFloatUniform("studio", if (voiceStudio) 1f else 0f)
            shader.setFloatUniform("accent", Color.red(accent)/255f, Color.green(accent)/255f, Color.blue(accent)/255f)
            paint.reset()
            paint.isAntiAlias = true
            paint.shader = shader
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            renderer = "AGSL"
            drawParticles(canvas)
            drawManeuver(canvas)
            return
        }

        renderer = "Canvas"
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(cx, cy) * .84f
        paint.style = Paint.Style.FILL
        paint.shader = lens
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null
        paint.color = Color.argb(95, Color.red(accent), Color.green(accent), Color.blue(accent))
        if (voiceStudio) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = r * .012f
            for (i in 1..6) {
                val ring = r * (.23f + i * .095f + .018f * sin(seconds + i))
                canvas.drawOval(cx-ring, cy-ring*.90f, cx+ring, cy+ring*.90f, paint)
            }
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            canvas.drawCircle(cx, cy, r*.20f, paint)
        } else {
            canvas.save()
            path.rewind()
            path.addCircle(cx, cy, r, Path.Direction.CW)
            canvas.clipPath(path)
            paint.style = Paint.Style.STROKE
            for (layer in 0..12) {
                path.rewind()
                for (step in 0..60) {
                    val x = step / 30f - 1f
                    val speed = if (working) 2.9f else 1.55f
                    val phase = x*4.1f + seconds*speed + layer*.31f
                    val y = cy + r*(.2f*sin(phase) + .10f*sin(x*9f-seconds*1.9f) +
                        (layer-6)*.016f + (x*x-.4f)*.10f)
                    if (step == 0) path.moveTo(cx+r*x, y) else path.lineTo(cx+r*x, y)
                }
                paint.shader = ribbon
                paint.alpha = ((62 + (layer % 4) * 22) * (1f - navigationBlend)).toInt()
                paint.strokeWidth = (0.009f + (layer % 3) * .004f) * r
                canvas.drawPath(path, paint)
            }
            canvas.restore()
        }
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.shader = rim
        paint.alpha = 215
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * .015f
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null
        paint.color = Color.argb(164, 247, 249, 255)
        paint.strokeWidth = r * .024f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawArc(cx-r*.962f, cy-r*.962f, cx+r*.962f, cy+r*.962f,
            (PI * 70).toFloat(), 34f, false, paint)
        drawParticles(canvas)
        drawManeuver(canvas)
    }

    private fun drawParticles(canvas: Canvas) {
        val radius = minOf(width, height) * .405f
        if (radius <= 0f || navigationBlend > .5f) return
        val cx = width * .5f
        val cy = height * .5f
        val count = if (reducedMotion) minOf(particles, 20) else particles
        paint.shader = null
        paint.style = Paint.Style.FILL
        for (index in 0 until count) {
            val y = 1f - 2f * (index + .5f) / count
            val circle = kotlin.math.sqrt(1f - y * y)
            val angle = index * 2.399963f + seconds * .45f
            val z = circle * sin(angle)
            val x = circle * cos(angle)
            val depth = .86f + z * .14f
            val spread = 1f + if (reducedMotion) 0f else energy * .065f
            val brightness = ((60f + 120f * (z + 1f) / 2f) * intensity).toInt().coerceIn(0, 255)
            paint.color = Color.argb(brightness, (Color.red(accent) + 160) / 2, 255, 242)
            canvas.drawCircle(cx + x * radius * depth * spread, cy + y * radius * depth * spread,
                (.9f + depth * .95f) * resources.displayMetrics.density, paint)
        }
    }

    private fun drawManeuver(canvas: Canvas) {
        val step = navigation ?: return
        val arrow = step.maneuver ?: return
        val d = minOf(width, height).toFloat()
        if (d <= 0f) return
        val x = width / 2f
        val center = height / 2f
        val hasDistance = step.distance != null
        val glyphCenter = center - if (hasDistance) d * .10f else 0f
        glyph.color = Color.rgb(177, 238, 255)
        glyph.alpha = (navigationBlend * 255f).toInt()
        glyph.setShadowLayer(d * .065f, 0f, 0f, 0xff547dff.toInt())
        glyph.style = Paint.Style.STROKE
        glyph.strokeWidth = d * .038f
        glyph.strokeCap = Paint.Cap.ROUND
        glyph.strokeJoin = Paint.Join.ROUND
        if (arrow == Maneuver.Roundabout || arrow == Maneuver.Arrive) {
            canvas.drawCircle(x, glyphCenter, .145f * d, glyph)
            if (arrow == Maneuver.Arrive) canvas.drawCircle(x, glyphCenter, .055f * d, glyph)
        } else {
            val turnLeft = arrow in setOf(Maneuver.Left, Maneuver.SlightLeft, Maneuver.SharpLeft)
            val side = if (turnLeft) -1f else 1f
            val endX = if (arrow == Maneuver.Straight) 0f else .17f * side
            val endY = when (arrow) {
                Maneuver.Left, Maneuver.Right -> -.09f
                Maneuver.SharpLeft, Maneuver.SharpRight -> .045f
                else -> -.17f
            }
            val bendX = if (arrow == Maneuver.Straight) 0f else -.09f * side
            val bendY = when (arrow) {
                Maneuver.SlightLeft, Maneuver.SlightRight, Maneuver.Straight -> .055f
                else -> -.09f
            }
            val heading = kotlin.math.atan2(endY - bendY, endX - bendX)
            path.rewind()
            path.moveTo(x + bendX*d, glyphCenter + .15f*d)
            path.lineTo(x + bendX*d, glyphCenter + bendY*d)
            path.lineTo(x + endX*d, glyphCenter + endY*d)
            for (angle in listOf(heading - .66f, heading + .66f)) {
                path.moveTo(x + (endX - .099f*cos(angle))*d, glyphCenter + (endY - .099f*sin(angle))*d)
                path.lineTo(x + endX*d, glyphCenter + endY*d)
            }
            canvas.drawPath(path, glyph)
        }
        glyph.style = Paint.Style.FILL
        step.distance?.let {
            glyph.textSize = d * .145f
            glyph.clearShadowLayer()
            canvas.drawText(it, x, center + .23f*d, glyph)
        }
    }

    companion object {
        private const val SHADER = """
            uniform float2 res;
            uniform float t;
            uniform float activity;
            uniform float glowLevel;
            uniform float studio;
            uniform float nav;
            uniform float3 accent;

            half4 main(float2 pixel) {
                float2 p = (pixel - res * .5) / (min(res.x,res.y) * .42);
                float r = length(p);
                float theta = atan(p.y,p.x);
                float mask = 1.0 - smoothstep(.983, 1.01, r);
                float z = sqrt(max(0.0,1.0-r*r));
                float3 c = float3(.017,.022,.048) + float3(.029,.037,.063)*z;
                c += float3(.15,.19,.30)*exp(-8.0*length(p+float2(.33,.62)));
                float2 q = p * (1.0 + .12*(1.0-z));
                float clock = t*(1.0 + activity*.45);
                float sway = sin(q.x*4.4 + clock*1.65) + .42*cos(q.x*8.0-clock*1.34);
                float waveform = q.y - (.22 + activity*.15)*sway + .17*q.x;
                float3 spectrum = .52 + .47*cos(6.283*(float3(.02,.25,.57) + .42*q.x + .21*q.y + .022*t));
                spectrum = mix(spectrum, accent, .78);
                float taper = smoothstep(0.0,.26,z);
                float3 wave = float3(0.0);
                for (int i=0; i<8; ++i) {
                    float k = float(i)-3.5;
                    float d = abs(waveform + k*.042 + .074*sin(k*.43 + q.x*3.2 - clock*1.35));
                    wave += spectrum * (.065*exp(-10.0*d) + .23*exp(-92.0*d));
                }
                c += wave*(.25+.75*glowLevel)*taper*(1.0 - studio)*(1.0-nav);
                c += float3(.66,.83,1.0)*exp(-105.0*abs(waveform+.022))*.66*taper*(1.0-studio)*(1.0-nav);
                float2 key = float2(theta*2.25, r);
                float aura = exp(-17.0*abs(r-.24))*.75;
                float rings = 0.0;
                for (int j=1; j<7; ++j) {
                    float b = float(j);
                    float d = abs(r - (.26+b*.098 + .018*cos(theta*(b+2.0)-t*.83+b)));
                    rings += exp(-85.0*d)*(.38-b*.04);
                }
                float3 core = mix(float3(1.0),accent,smoothstep(.15,.34,r)) *
                    (1.0-smoothstep(.17,.28,r) + aura + rings);
                c = mix(c, c*.44+core, studio);
                float2 uv = p*21.0;
                float2 cell = floor(uv);
                float star = fract(sin(dot(cell,float2(47.3,104.6)))*43758.5453);
                float starDot = 1.0-smoothstep(.021,.085,length(fract(uv)-.5));
                c += float3(.73,.81,1.0)*starDot*step(.91,star)*(.38+.22*sin(t*2.3+star*70.0));
                float edge = exp(-102.0*abs(r-.978));
                float top = pow(max(0.0,cos(theta+2.00)),12.0);
                float lower = pow(max(0.0,cos(theta-.95)),9.0);
                c += edge*(float3(.19,.28,.46) + top*float3(.65,.72,.8) + lower*float3(.30,.16,.48));
                c += float3(.64,.77,.92) * top * exp(-180.0*abs(r-.927))*.58;
                c += float3(.16,.38,.61)*exp(-38.0*abs(r-.912))*.27;
                float glow = smoothstep(.96,1.0,r)*(1.0-smoothstep(1.0,1.18,r))*.17;
                return half4(half3(min(c,float3(1.0))*mask + accent*glow*glowLevel), half(max(mask,glow)));
            }
        """
    }
}
