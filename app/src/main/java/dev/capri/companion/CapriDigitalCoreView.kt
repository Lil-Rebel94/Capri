package dev.capri.companion

import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import android.view.View
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Relic 1: an alien, living volumetric phenomenon.
 *
 * This is a full-screen OpenGL ES 2.0 ray-marched volume, not a portrait,
 * SVG, bitmap, or collection of Canvas strokes. The fragment shader builds
 * turbulent, intertwined organic filaments with internal light and depth.
 */
internal class CapriDigitalCoreView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {

    private val sceneRenderer = LivingMistRenderer()

    init {
        setEGLContextClientVersion(2)
        setZOrderMediaOverlay(true)
        // Transparent outside the ray-marched volume; Relic 1 uses a portrait-free black SVG underneath.
        setBackgroundColor(0x00000000)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        setEGLConfigChooser(8, 8, 8, 8, 0, 0)
        setRenderer(sceneRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        isClickable = false
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onPause() {
        super.onPause()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) holder.setFixedSize((w / 2).coerceAtLeast(1), (h / 2).coerceAtLeast(1))
    }

    private class LivingMistRenderer : Renderer {
        private var program = 0
        private var positionHandle = 0
        private var timeHandle = 0
        private var resolutionHandle = 0
        private var surfaceWidth = 1
        private var surfaceHeight = 1
        private lateinit var vertices: FloatBuffer
        private val startNanos = System.nanoTime()

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            GLES20.glClearColor(0f, 0f, 0f, 0f)
            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            GLES20.glEnable(GLES20.GL_BLEND)
            // Shader outputs premultiplied color; avoid multiplying its already-integrated light by alpha twice.
            GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            val vertex = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
            val fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
            program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, vertex)
            GLES20.glAttachShader(program, fragment)
            GLES20.glLinkProgram(program)
            val status = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
            if (status[0] == 0) {
                val message = GLES20.glGetProgramInfoLog(program)
                GLES20.glDeleteProgram(program)
                program = 0
                throw IllegalStateException("Capri living-mist shader link failed: $message")
            }
            positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
            timeHandle = GLES20.glGetUniformLocation(program, "uTime")
            resolutionHandle = GLES20.glGetUniformLocation(program, "uResolution")
            val data = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
            vertices = ByteBuffer.allocateDirect(data.size * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer()
            vertices.put(data).position(0)
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            surfaceWidth = width.coerceAtLeast(1)
            surfaceHeight = height.coerceAtLeast(1)
            GLES20.glViewport(0, 0, width.coerceAtLeast(1), height.coerceAtLeast(1))
        }

        override fun onDrawFrame(gl: GL10?) {
            if (program == 0) return
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glUseProgram(program)
            vertices.position(0)
            GLES20.glEnableVertexAttribArray(positionHandle)
            GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, vertices)
            val elapsed = (System.nanoTime() - startNanos) / 1_000_000_000f
            GLES20.glUniform1f(timeHandle, elapsed)
            GLES20.glUniform2f(resolutionHandle, surfaceWidth.toFloat(), surfaceHeight.toFloat())
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glDisableVertexAttribArray(positionHandle)
        }

        private fun compileShader(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            if (status[0] == 0) {
                val message = GLES20.glGetShaderInfoLog(shader)
                GLES20.glDeleteShader(shader)
                throw IllegalStateException("Capri living-mist shader compile failed: $message")
            }
            return shader
        }

        companion object {
            private const val VERTEX_SHADER = """
                attribute vec2 aPosition;
                varying vec2 vUv;
                void main() {
                    vUv = aPosition * 0.5 + 0.5;
                    gl_Position = vec4(aPosition, 0.0, 1.0);
                }
            """

            private const val FRAGMENT_SHADER = """
                precision highp float;
                varying vec2 vUv;
                uniform float uTime;
                uniform vec2 uResolution;

                const float PI = 3.14159265359;

                float hash31(vec3 p) {
                    p = fract(p * 0.1031);
                    p += dot(p, p.yzx + 33.33);
                    return fract((p.x + p.y) * p.z);
                }

                float noise3(vec3 x) {
                    vec3 i = floor(x);
                    vec3 f = fract(x);
                    f = f * f * (3.0 - 2.0 * f);
                    return mix(
                        mix(mix(hash31(i), hash31(i+vec3(1,0,0)),f.x),
                            mix(hash31(i+vec3(0,1,0)),hash31(i+vec3(1,1,0)),f.x),f.y),
                        mix(mix(hash31(i+vec3(0,0,1)),hash31(i+vec3(1,0,1)),f.x),
                            mix(hash31(i+vec3(0,1,1)),hash31(i+vec3(1,1,1)),f.x),f.y),
                        f.z);
                }

                float fbm(vec3 p) {
                    float v = 0.0;
                    float a = 0.5;
                    for (int i=0; i<2; i++) {
                        v += a * noise3(p);
                        p = p * 2.03 + vec3(7.1, 3.7, 5.3);
                        a *= 0.5;
                    }
                    return v;
                }

                mat2 rotate2(float a) {
                    float c = cos(a), s = sin(a);
                    return mat2(c,-s,s,c);
                }

                // Layered, asymmetrical bio-membranes with branching vascular folds.
                // The fourth coordinate bends the structure through a projected hyper-rotation.
                float livingDensity(vec3 p, float t) {
                    float slow = t * 0.16;
                    vec3 q = p;
                    float w = 0.48*sin(q.x*1.45 + q.y*1.8 + q.z*1.55 + t*0.27);
                    float angleXW = 0.58*sin(t*0.15 + q.y*0.82 + q.z*0.24);
                    float oldX = q.x;
                    q.x = oldX*cos(angleXW) - w*sin(angleXW);
                    w = oldX*sin(angleXW) + w*cos(angleXW);
                    float angleYW = 0.49*cos(t*0.12 + q.z*0.72 + q.x*0.2);
                    float oldY = q.y;
                    q.y = oldY*cos(angleYW) - w*sin(angleYW);
                    w = oldY*sin(angleYW) + w*cos(angleYW);
                    q /= (1.0 + 0.24*w);
                    q.xz = rotate2(slow + q.y*0.52 + w*0.52) * q.xz;
                    q.xy = rotate2(sin(t*0.11)*0.34 + q.z*0.38 + w*0.22) * q.xy;

                    float warpA = noise3(q*2.2 + vec3(0.0,t*0.10,2.0));
                    float warpB = noise3(q*3.1 - vec3(t*0.08,1.7,0.0));
                    q += 0.22 * vec3(
                        sin(q.y*2.8 + t*0.26 + warpA*3.2),
                        cos(q.z*3.0 - t*0.21 + warpB*2.9),
                        sin(q.x*2.7 + q.y*1.7 + t*0.19)
                    );

                    float radial = length(q.xy);
                    float angle = atan(q.y, q.x);
                    float breath = 0.10*sin(t*0.62 + angle*2.0 + q.z*2.4 + w*2.8);
                    float fold = sin(angle*2.7 + q.z*2.5 + t*0.20 + w*2.1);
                    float asym = sin(angle*5.0 - q.z*2.2 + t*0.13);
                    float shellRadius = 0.49 + 0.13*fold + 0.065*asym + breath;
                    float innerRadius = 0.27 + 0.075*sin(angle*3.4 - q.z*2.8 + t*0.17 + w);
                    float outerRadius = 0.78 + 0.12*sin(angle*3.0 + q.z*2.0 - t*0.16);
                    float axialFold = q.z + 0.19*sin(angle*2.0 + q.z*2.3 + t*0.18 + w*2.0);
                    float membraneA = exp(-abs(radial-shellRadius)*19.0) *
                        (0.58 + 0.42*sin(axialFold*4.2 + angle*2.0)*sin(axialFold*4.2 + angle*2.0));
                    float membraneB = exp(-abs(radial-innerRadius)*24.0) *
                        (0.50 + 0.50*sin(axialFold*5.4 - angle*3.0)*sin(axialFold*5.4 - angle*3.0));
                    float membraneC = exp(-abs(radial-outerRadius)*27.0) *
                        (1.0-smoothstep(0.22,0.92,abs(q.z)));
                    float branchWave = sin(angle*3.0 + q.z*4.4 + t*0.24 + w*2.4);
                    float branches = exp(-abs(radial-(0.43 + 0.18*branchWave + 0.06*asym))*31.0) *
                        smoothstep(0.92,0.28,abs(q.z + 0.16*sin(angle*4.0+t*0.2)));
                    float vascular = exp(-abs(radial-(0.60 + 0.08*sin(angle*7.0+q.z*3.0+t*0.18)))*42.0) *
                        (0.35 + 0.65*abs(sin(angle*4.0 + q.z*5.0 + w*3.0)));
                    float turbulence = fbm(q*3.5 + vec3(0.0,t*0.12,w));
                    float pores = 0.72 + 0.62*turbulence;
                    return (membraneA*0.95 + membraneB*0.70 + membraneC*0.46 +
                        branches*0.54 + vascular*0.28) * pores;
                }

                void main() {
                    vec2 uv = vUv*2.0-1.0;
                    float aspect = uResolution.x/uResolution.y;
                    uv.x *= aspect;
                    float t = uTime;

                    // Slow, irregular drift: the shape never repeats like a stock loop.
                    vec3 ro = vec3(0.0, 0.0, -2.65);
                    vec3 rd = normalize(vec3(uv*1.05, 1.55));
                    float yaw = 0.16*sin(t*0.11) + 0.09*sin(t*0.047+1.4);
                    float pitch = 0.13*cos(t*0.083);
                    ro.xz = rotate2(yaw) * ro.xz;
                    rd.xz = rotate2(yaw) * rd.xz;
                    ro.yz = rotate2(pitch) * ro.yz;
                    rd.yz = rotate2(pitch) * rd.yz;

                    vec3 color = vec3(0.0);
                    float transmittance = 1.0;
                    float glow = 0.0;

                    // Integrate light through the volume instead of drawing a surface.
                    for (int i=0; i<24; i++) {
                        float travel = float(i)/23.0 * 5.25;
                        vec3 p = ro + rd*travel;
                        p.y *= 1.12;
                        p.x *= 0.93;
                        float density = livingDensity(p, t);
                        float wisps = noise3(p*7.5 + vec3(t*0.12,0.0,-t*0.08));
                        density *= smoothstep(0.02,0.24,density + wisps*0.10);
                        float absorption = 1.0-exp(-density*0.30);
                        float filament = pow(max(0.0,1.0-abs(wisps-0.52)*3.8),5.0);
                        float phase = sin(p.z*2.4 + atan(p.y,p.x)*2.0 + t*0.22);
                        vec3 red = vec3(1.0,0.10,0.22);
                        vec3 green = vec3(0.12,1.0,0.56);
                        float bioShift = smoothstep(-0.45,0.62,phase + (wisps-0.5)*0.8);
                        vec3 energy = mix(red,green,bioShift);
                        energy = mix(energy,vec3(1.0,0.42,0.50),filament*0.42);
                        float depthLight = 0.48 + 0.52*exp(-abs(travel-2.8)*0.8);
                        color += transmittance * absorption * energy * (1.28+filament*2.35) * depthLight;
                        glow += transmittance * absorption * (0.22+filament*0.7);
                        transmittance *= (1.0-absorption*0.72);
                        if (transmittance < 0.035) break;
                    }

                    // Fine suspended motes, sparse enough to preserve the black void.
                    float moteNoise = noise3(vec3(uv*27.0, t*0.035));
                    float motes = smoothstep(0.965,0.995,moteNoise) * 0.22;
                    vec3 moteColor = mix(vec3(1.0,0.04,0.16),vec3(0.06,1.0,0.48),
                        smoothstep(0.35,0.75,noise3(vec3(uv*11.0,2.0))));
                    color += moteColor*motes;

                    // Soft optical bloom is kept local to the phenomenon.
                    color += vec3(0.42,0.025,0.075)*glow*glow*0.62;
                    color = 1.0-exp(-color*1.92);
                    float opacity = clamp((1.0-transmittance) + motes*0.45, 0.0, 0.985);
                    // Premultiply once; the renderer uses ONE / ONE_MINUS_SRC_ALPHA.
                    gl_FragColor = vec4(color*opacity,opacity);
                }
            """
        }
    }
}
