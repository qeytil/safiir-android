package com.safiir.android.graphics.engine

import android.opengl.GLES30
import com.safiir.android.graphics.document.ParticleSpec
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer

object GlUtil {
    fun createProgram(vs: String, fs: String): Int {
        val v = compile(GLES30.GL_VERTEX_SHADER, vs)
        val f = compile(GLES30.GL_FRAGMENT_SHADER, fs)
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, v)
        GLES30.glAttachShader(p, f)
        GLES30.glLinkProgram(p)
        val status = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(p)
            GLES30.glDeleteProgram(p)
            throw IllegalStateException("Program link failed: " + log)
        }
        GLES30.glDeleteShader(v)
        GLES30.glDeleteShader(f)
        return p
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type)
        GLES30.glShaderSource(s, src)
        GLES30.glCompileShader(s)
        val status = IntArray(1)
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(s)
            GLES30.glDeleteShader(s)
            throw IllegalStateException("Shader compile failed: " + log)
        }
        return s
    }
}

object GlShaders {
    val MESH_VS = "#version 300 es\nlayout(location=0) in vec3 aPos;\nlayout(location=1) in vec3 aNormal;\nuniform mat4 uMVP;\nuniform mat4 uModel;\nout vec3 vNormal;\nout vec3 vWorldPos;\nvoid main(){ vec4 wp = uModel * vec4(aPos,1.0); vWorldPos = wp.xyz; vNormal = mat3(uModel) * aNormal; gl_Position = uMVP * vec4(aPos,1.0); }"
    val MESH_FS = "#version 300 es\\nprecision mediump float;\\nin vec3 vNormal;\\nin vec3 vWorldPos;\\nuniform vec4 uColor;\\nuniform vec3 uLightDir[4];\\nuniform vec3 uLightPos[4];\\nuniform vec3 uLightColor[4];\\nuniform float uLightRange[4];\\nuniform float uSpotCos[4];\\nuniform int uLightType[4];\\nuniform int uLightCount;\\nuniform vec3 uAmbient;\\nuniform vec3 uCamPos;\\nuniform vec3 uFogColor;\\nuniform float uFogStart;\\nuniform float uFogEnd;\\nuniform float uFogEnabled;\\nuniform float uEmissive;\\nuniform float uMetallic;\\nuniform float uRoughness;\\nout vec4 outColor;\\nvoid main(){ vec3 N = normalize(vNormal); vec3 V = normalize(uCamPos - vWorldPos); vec3 diffuse = uAmbient; vec3 specular = vec3(0.0); vec3 F0 = mix(vec3(0.04), uColor.rgb, clamp(uMetallic,0.0,1.0)); float shininess = mix(128.0, 4.0, clamp(uRoughness,0.0,1.0)); for(int i=0;i<4;i++){ if(i>=uLightCount) break; vec3 L; float attenuation = 1.0; if(uLightType[i]==0){ L = normalize(-uLightDir[i]); } else { vec3 toLight = uLightPos[i] - vWorldPos; float dist = length(toLight); L = toLight / max(dist,0.001); float rangeFade = clamp(1.0 - dist / max(uLightRange[i],0.001),0.0,1.0); attenuation = rangeFade*rangeFade / (1.0 + 0.06*dist + 0.02*dist*dist); if(uLightType[i]==2){ float cone = dot(normalize(vWorldPos-uLightPos[i]),normalize(uLightDir[i])); attenuation *= smoothstep(uSpotCos[i], min(1.0,uSpotCos[i]+0.08), cone); } } float ndotl = max(dot(N,L),0.0); diffuse += uLightColor[i] * ndotl * attenuation; vec3 H = normalize(L+V); float spec = pow(max(dot(N,H),0.0),shininess) * ndotl * attenuation; specular += uLightColor[i] * F0 * spec; } vec3 base = uColor.rgb * diffuse + specular + uColor.rgb * uEmissive; vec4 col = vec4(base, uColor.a); if(uFogEnabled > 0.5){ float dist = length(vWorldPos-uCamPos); float f = clamp((dist-uFogStart)/max(uFogEnd-uFogStart,0.001),0.0,1.0); col.rgb = mix(col.rgb,uFogColor,f); } outColor = col; }"
    val TEXT_VS = "#version 300 es\nlayout(location=0) in vec3 aPos;\nlayout(location=1) in vec2 aUV;\nuniform mat4 uMVP;\nout vec2 vUV;\nvoid main(){ vUV = aUV; gl_Position = uMVP * vec4(aPos,1.0); }"
    val TEXT_FS = "#version 300 es\nprecision mediump float;\nin vec2 vUV;\nuniform sampler2D uTex;\nuniform vec4 uColor;\nout vec4 outColor;\nvoid main(){ vec4 t = texture(uTex, vUV); outColor = vec4(uColor.rgb, uColor.a * t.a); }"
    val PARTICLE_VS = "#version 300 es\nlayout(location=0) in vec3 aPos;\nuniform mat4 uMVP;\nuniform float uSize;\nvoid main(){ gl_Position = uMVP * vec4(aPos,1.0); gl_PointSize = uSize; }"
    val PARTICLE_FS = "#version 300 es\\nprecision mediump float;\\nuniform vec4 uColor;\\nout vec4 outColor;\\nvoid main(){ vec2 d = gl_PointCoord - vec2(0.5); float r = length(d); float a = 1.0 - smoothstep(0.18,0.5,r); outColor = vec4(uColor.rgb, uColor.a * a); }"
}

object ParticleMath {
    fun compute(spec: ParticleSpec, timeMs: Int, world: FloatArray): FloatArray {
        val n = spec.count.coerceIn(0, 2000)
        if (n == 0) return FloatArray(0)
        val out = FloatArray(n * 3)
        val life = spec.lifetimeMs.coerceAtLeast(1).toFloat()
        for (i in 0 until n) {
            val s1 = hash(i.toLong() * 2654435761L)
            val s2 = hash(i.toLong() * 40503L + 17L)
            val s3 = hash(i.toLong() * 12289L + 97L)
            val offsetPhase = (s1 ushr 8) / 8388608f
            val age = ((timeMs / life) + offsetPhase) % 1f
            val tSec = age * life / 1000f
            val jitterX = (s2 ushr 8) / 8388608f - 0.5f
            val jitterZ = (s3 ushr 8) / 8388608f - 0.5f
            val x = spec.emitter.x + spec.velocity.x * tSec + jitterX * spec.spread
            val y = spec.emitter.y + spec.velocity.y * tSec
            val z = spec.emitter.z + spec.velocity.z * tSec + jitterZ * spec.spread
            out[i * 3] = world[0] * x + world[4] * y + world[8] * z + world[12]
            out[i * 3 + 1] = world[1] * x + world[5] * y + world[9] * z + world[13]
            out[i * 3 + 2] = world[2] * x + world[6] * y + world[10] * z + world[14]
        }
        return out
    }

    private fun hash(v: Long): Int {
        var x = v
        x = x * 6364136223846793005L + 1442695040888963407L
        x = (x xor (x ushr 33)) * -4417276706812531889L
        x = x xor (x ushr 29)
        return (x and 0x7FFFFFFFL).toInt()
    }
}

internal fun FloatArray.toFloatBuffer(): FloatBuffer {
    val bb = ByteBuffer.allocateDirect(size * 4).order(ByteOrder.nativeOrder())
    val fb = bb.asFloatBuffer()
    fb.put(this)
    fb.position(0)
    return fb
}

internal fun IntArray.toIntBuffer(): IntBuffer {
    val bb = ByteBuffer.allocateDirect(size * 4).order(ByteOrder.nativeOrder())
    val ib = bb.asIntBuffer()
    ib.put(this)
    ib.position(0)
    return ib
}
