package com.babuai.app

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

/**
 * Real-time 3D companion rendered with OpenGL ES 2.0.
 * Six profiles have individual palettes and animated head/eye/mouth motion.
 */
class BabuAvatarView(context: Context) : GLSurfaceView(context) {
    @Volatile private var profile = 0
    @Volatile private var speaking = false
    @Volatile private var listening = false
    private val avatarRenderer = AvatarRenderer()
    init {
        setEGLContextClientVersion(2)
        setRenderer(avatarRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        setZOrderOnTop(false)
    }
    fun setProfile(value: Int) { profile = value.coerceIn(0, 5); avatarRenderer.profile = profile }
    fun setSpeaking(value: Boolean) { speaking = value; avatarRenderer.speaking = value }
    fun setListening(value: Boolean) { listening = value; avatarRenderer.listening = value }

    private class AvatarRenderer : Renderer {
        @Volatile var profile = 0
        @Volatile var speaking = false
        @Volatile var listening = false
        private val projection = FloatArray(16)
        private val view = FloatArray(16)
        private val model = FloatArray(16)
        private val mvp = FloatArray(16)
        private var program = 0
        private var positionHandle = 0
        private var normalHandle = 0
        private var matrixHandle = 0
        private var lightHandle = 0
        private lateinit var vertices: FloatBuffer
        private lateinit var normals: FloatBuffer
        private lateinit var indices: ShortBuffer
        private var indexCount = 0
        private val accents = intArrayOf(0xFF22D3EE.toInt(),0xFFF59E0B.toInt(),0xFF34D399.toInt(),0xFFA78BFA.toInt(),0xFFF472B6.toInt(),0xFF60A5FA.toInt())
        private val jackets = intArrayOf(0xFF202C62.toInt(),0xFF713B19.toInt(),0xFF14532D.toInt(),0xFF43206B.toInt(),0xFF70264F.toInt(),0xFF173B69.toInt())
        private val hairs = intArrayOf(0xFF21172C.toInt(),0xFF3A2118.toInt(),0xFF182B25.toInt(),0xFF21183B.toInt(),0xFF482039.toInt(),0xFF172A45.toInt())
        private val skins = intArrayOf(0xFFD8957F.toInt(),0xFFB97856.toInt(),0xFFE0A47F.toInt(),0xFF9E6658.toInt(),0xFFE8B18F.toInt(),0xFFC98970.toInt())

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            GLES20.glClearColor(0.035f,0.055f,0.10f,1f)
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA)
            val vs = """
                uniform mat4 uMvp;
                attribute vec3 aPosition;
                attribute vec3 aNormal;
                varying vec3 vNormal;
                void main(){ gl_Position=uMvp*vec4(aPosition,1.0); vNormal=aNormal; }
            """
            val fs = """
                precision mediump float;
                uniform vec3 uColor;
                uniform vec3 uLight;
                varying vec3 vNormal;
                void main(){
                  float d=max(dot(normalize(vNormal),normalize(uLight)),0.0);
                  float shade=0.48+0.52*d;
                  gl_FragColor=vec4(uColor*shade,1.0);
                }
            """
            program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER,vs))
            GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER,fs))
            GLES20.glLinkProgram(program)
            positionHandle=GLES20.glGetAttribLocation(program,"aPosition")
            normalHandle=GLES20.glGetAttribLocation(program,"aNormal")
            matrixHandle=GLES20.glGetUniformLocation(program,"uMvp")
            lightHandle=GLES20.glGetUniformLocation(program,"uLight")
            createSphere()
        }
        private fun shader(type:Int, source:String):Int {
            val id=GLES20.glCreateShader(type)
            GLES20.glShaderSource(id,source); GLES20.glCompileShader(id)
            return id
        }
        private fun createSphere() {
            val stacks=24; val slices=32
            val v=ArrayList<Float>(); val n=ArrayList<Float>(); val ix=ArrayList<Short>()
            for (i in 0..stacks) {
                val lat=Math.PI*(-0.5+i.toDouble()/stacks)
                val y=sin(lat).toFloat(); val ring=cos(lat).toFloat()
                for (j in 0..slices) {
                    val lon=2.0*Math.PI*j.toDouble()/slices
                    val x=(ring*cos(lon)).toFloat(); val z=(ring*sin(lon)).toFloat()
                    v.add(x);v.add(y);v.add(z); n.add(x);n.add(y);n.add(z)
                }
            }
            for (i in 0 until stacks) for (j in 0 until slices) {
                val a=(i*(slices+1)+j).toShort(); val b=(a.toInt()+slices+1).toShort()
                ix.add(a);ix.add(b);ix.add((a.toInt()+1).toShort())
                ix.add((a.toInt()+1).toShort());ix.add(b);ix.add((b.toInt()+1).toShort())
            }
            vertices=fb(v.toFloatArray()); normals=fb(n.toFloatArray())
            val ib=ByteBuffer.allocateDirect(ix.size*2).order(ByteOrder.nativeOrder()).asShortBuffer()
            ix.forEach{ib.put(it)};ib.position(0);indices=ib;indexCount=ix.size
        }
        private fun fb(a:FloatArray):FloatBuffer {
            val b=ByteBuffer.allocateDirect(a.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            b.put(a);b.position(0);return b
        }
        override fun onSurfaceChanged(gl:GL10?,width:Int,height:Int) {
            GLES20.glViewport(0,0,width,height)
            val ratio=width.toFloat()/height.coerceAtLeast(1)
            Matrix.frustumM(projection,0,-ratio,ratio,-1f,1f,2f,20f)
            Matrix.setLookAtM(view,0,0f,0f,6.6f,0f,0f,0f,0f,1f,0f)
        }
        private fun color(c:Int) {
            GLES20.glUniform3f(GLES20.glGetUniformLocation(program,"uColor"),
                ((c shr 16) and 255)/255f,((c shr 8) and 255)/255f,(c and 255)/255f)
        }
        private fun sphere(x:Float,y:Float,z:Float,sx:Float,sy:Float,sz:Float,c:Int,rot:Float=0f) {
            Matrix.setIdentityM(model,0)
            Matrix.translateM(model,0,x,y,z)
            if(rot!=0f) Matrix.rotateM(model,0,rot,0f,0f,1f)
            Matrix.scaleM(model,0,sx,sy,sz)
            val mv=FloatArray(16);Matrix.multiplyMM(mv,0,view,0,model,0)
            Matrix.multiplyMM(mvp,0,projection,0,mv,0)
            GLES20.glUniformMatrix4fv(matrixHandle,1,false,mvp,0);color(c)
            vertices.position(0);normals.position(0)
            GLES20.glVertexAttribPointer(positionHandle,3,GLES20.GL_FLOAT,false,0,vertices)
            GLES20.glVertexAttribPointer(normalHandle,3,GLES20.GL_FLOAT,false,0,normals)
            GLES20.glEnableVertexAttribArray(positionHandle);GLES20.glEnableVertexAttribArray(normalHandle)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES,indexCount,GLES20.GL_UNSIGNED_SHORT,indices)
        }
        override fun onDrawFrame(gl:GL10?) {
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            GLES20.glUseProgram(program)
            GLES20.glUniform3f(lightHandle,-0.4f,0.7f,1f)
            val t=System.nanoTime()/1_000_000_000f
            val p=profile.coerceIn(0,5);val accent=accents[p];val jacket=jackets[p]
            val bob=sin(t*1.6f)*0.045f
            val turn=sin(t*0.65f)*3.0f
            // shoulders, neck and torso
            sphere(0f,-0.92f+bob,0f,0.98f,0.55f,0.42f,jacket,turn)
            sphere(0f,-0.45f+bob,0.05f,0.28f,0.43f,0.28f,skins[p])
            sphere(0f,-0.78f+bob,0.40f,0.33f,0.38f,0.12f,accent)
            // ears and head
            sphere(-0.68f,0.35f+bob,0f,0.20f,0.28f,0.20f,skins[p])
            sphere(0.68f,0.35f+bob,0f,0.20f,0.28f,0.20f,skins[p])
            sphere(0f,0.35f+bob,0f,0.72f,0.92f,0.56f,skins[p],turn)
            // hair cap and side locks
            sphere(0f,0.91f+bob,-0.02f,0.74f,0.42f,0.57f,hairs[p],turn)
            sphere(-0.62f,0.48f+bob,0.02f,0.13f,0.48f,0.16f,hairs[p])
            sphere(0.62f,0.48f+bob,0.02f,0.13f,0.48f,0.16f,hairs[p])
            // eyes, pupils and highlights
            val gaze=if(listening) sin(t*2f)*0.035f else sin(t*.7f)*0.018f
            sphere(-0.27f,0.43f+bob,0.49f,0.15f,0.105f,0.07f,0xFFFFF8F1.toInt())
            sphere(0.27f,0.43f+bob,0.49f,0.15f,0.105f,0.07f,0xFFFFF8F1.toInt())
            sphere(-0.27f+gaze,0.42f+bob,0.55f,0.064f,0.075f,0.045f,0xFF38212B.toInt())
            sphere(0.27f+gaze,0.42f+bob,0.55f,0.064f,0.075f,0.045f,0xFF38212B.toInt())
            sphere(-0.29f+gaze,0.45f+bob,0.59f,0.022f,0.025f,0.018f,0xFFFFFFFF.toInt())
            sphere(0.25f+gaze,0.45f+bob,0.59f,0.022f,0.025f,0.018f,0xFFFFFFFF.toInt())
            sphere(0f,0.20f+bob,0.55f,0.075f,0.12f,0.08f,0xFFB96F68.toInt())
            val mouth=if(speaking) 0.045f+((sin(t*13f)+1f)*0.045f) else 0.018f
            sphere(0f,-0.02f+bob,0.55f,0.16f,mouth,0.055f,0xFF713044.toInt())
            // animated halo when listening
            if(listening) {
                val pulse=0.9f+sin(t*4f)*0.035f
                sphere(0f,0.30f+bob,-0.72f,pulse,1.05f,0.045f,accent)
            }
        }
    }
}
