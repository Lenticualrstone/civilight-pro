package app.civilight.pro.effectslab

import android.graphics.RuntimeShader
import android.os.Build

/** AGSL 제약 확인용 작은 셰이더들 — 컴파일만 해 보고 결과(성공 / 오류 글)를 돌려준다. */
object ShaderProbe {
    private val cases = listOf(
        "uniform float4 배열 + 고리 변수 색인" to """
            uniform float uN; uniform float4 uR[22];
            half4 main(float2 c){ float s=0.; for(int i=0;i<22;i++){ if(float(i)>=uN) break; s+=uR[i].x; } return half4(half(s),0.,0.,1.); }""",
        "const 아닌 전역 변수" to """
            float G; float K=0.;
            half4 main(float2 c){ G=c.x; K+=1.; return half4(half(G*K),0.,0.,1.); }""",
        "out 매개변수" to """
            float f(float a, out float h){ h=a*2.; return a; }
            half4 main(float2 c){ float h; float a=f(c.x,h); return half4(half(a+h),0.,0.,1.); }""",
        "float3(equal(...))" to """
            half4 main(float2 c){ float3 a=float3(c,0.); float3 e=float3(equal(a,float3(0.))); return half4(half3(e),1.); }""",
        "refract · reflect · inversesqrt · atan2 · mod" to """
            half4 main(float2 c){ float3 n=normalize(float3(c,1.)); float3 r=refract(float3(0,0,-1),n,1./1.5); float3 q=reflect(r,n);
              return half4(half(inversesqrt(2.)+atan(c.y,c.x)+mod(c.x,3.)),half(q.x),half(r.y),1.); }""",
        "continue" to """
            half4 main(float2 c){ float s=0.; for(int i=0;i<8;i++){ if(i==2) continue; s+=1.; } return half4(half(s),0.,0.,1.); }""",
        "struct" to """
            struct H { float d; float id; };
            H mk(float a){ H h; h.d=a; h.id=1.; return h; }
            half4 main(float2 c){ H h=mk(c.x); return half4(half(h.d),half(h.id),0.,1.); }""",
        "uniform 배열을 함수 인자로" to """
            uniform float4 uR[4];
            float g(float4 r){ return r.x+r.y; }
            half4 main(float2 c){ float s=0.; for(int i=0;i<4;i++) s+=g(uR[i]); return half4(half(s),0.,0.,1.); }""",
        "while 고리" to """
            half4 main(float2 c){ float s=0.; while(s<3.) s+=1.; return half4(half(s),0.,0.,1.); }""",
        "100번 고리 안 함수 호출(큰 고리)" to """
            uniform float uSteps;
            float m(float3 p){ return length(p)-1.; }
            half4 main(float2 c){ float t=0.; for(int i=0;i<100;i++){ if(float(i)>=uSteps) break; t+=m(float3(c,t))*.5; } return half4(half(t),0.,0.,1.); }""",
        "mat2 → float2x2 곱" to """
            float2x2 rot(float a){ float c=cos(a),s=sin(a); return float2x2(c,-s,s,c); }
            half4 main(float2 c){ float2 p=rot(.3)*c; p*=rot(.2); return half4(half2(p),0.,1.); }""",
    )

    fun run(): List<Pair<String, String?>> {
        if (Build.VERSION.SDK_INT < 33) return listOf("API ${Build.VERSION.SDK_INT}" to "RuntimeShader 없음(API 33 미만)")
        return cases.map { (name, src) ->
            name to try {
                val s = RuntimeShader(src.trimIndent())
                if (name.startsWith("uniform float4 배열")) {
                    s.setFloatUniform("uN", 3f); s.setFloatUniform("uR", FloatArray(88))
                }
                null
            } catch (e: Throwable) { e.message ?: e.toString() }
        }
    }
}
