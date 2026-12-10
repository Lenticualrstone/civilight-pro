package app.civilight.pro.core.effects.card

/**
 * 현상 액자(맑은 아크릴 두 장 사이의 표지 그림) — AGSL. 원본: `design/detective-motion/gen/card.py` SRC(8판 다시).
 * - 무지개 = 코사인 팔레트(Inigo Quilez 「palettes」, MIT 기법 조각) https://iquilezles.org/articles/palettes/
 * - 톤 매핑 = Krzysztof Narkowicz ACES 근사(공개 글의 수식)
 * - 판 모양 = 둥근 상자 거리(IQ distfunctions2d, MIT)에서 네 꼭지점을 45°로 깎음(판 다리 = 짧은 변의 8%)
 * 바탕은 투명 — 뒤의 무대(실 · 번짐 · 먼지)가 비친다. 그림은 `uniform shader`(BitmapShader)의 eval, 좌표는 그림 px.
 * 「녹아 다시 굳음」은 새 시안을 기다리는 중이라 uFx는 늘 다 굳은 카드(x = 1, w = 1)로 쓴다. y = 누름 반응의 무지개 한 번.
 */
internal const val CARD_AGSL = """
uniform float2 uRes; uniform float uScale; uniform float uT; uniform float uOff;
uniform float4 uRot;    // x 세로축(yaw) · y 가로축(pitch) · z 쉬는 자세로 가는 정도 · w 안 씀
uniform float4 uHue;    // 광원 색(밝기 1), w 쓰는 양
uniform float4 uGt;     // 유리 색(곱하는 색, w>0이면 씀)
uniform shader uImgA; uniform shader uImgB; uniform float2 uSzA; uniform float2 uSzB; uniform float uMix;
uniform float4 uKnd;    // x/y = A/B가 아이콘 각인(1)인지 · z = 모래시계 영역 폭 비율 · w = 카드 크기
uniform float4 uShp;    // y 그림 안쪽 테 · z 동작 줄이기 · w 무지개 세기(2 = 약하게)
uniform float4 uFx;     // x 굳음 · y 무지개 한 번 지나감 · w 1이면 씀

float CF=1.;
const float CP=.105,PM=.08;
float3x3 rY(float a){float c=cos(a),s=sin(a);return float3x3(c,0.,-s,0.,1.,0.,s,0.,c);}
float3x3 rX(float a){float c=cos(a),s=sin(a);return float3x3(1.,0.,0.,0.,c,s,0.,-s,c);}
float3x3 rZ(float a){float c=cos(a),s=sin(a);return float3x3(c,s,0.,-s,c,0.,0.,0.,1.);}
float2x2 r2(float a){float c=cos(a),s=sin(a);return float2x2(c,-s,s,c);}
// 판 모양: 둥근 네모(IQ, MIT)에서 네 꼭지점을 45°로 깎은 팔각형. c = 깎는 다리 길이
float sdPlate(float2 p,float2 b,float c){
  float r=mix(.12,.02,CF);float2 q=abs(p)-b+r;float d=length(max(q,0.))+min(max(q.x,q.y),0.)-r;
  return max(d,(abs(p.x)+abs(p.y)-(b.x+b.y-c*CF))*.70711);}
float3 aces(float3 x){return clamp((x*(2.51*x+.03))/(x*(2.43*x+.59)+.14),0.,1.);}
float3 L(float3 c){return pow(c,float3(2.2));}
float lum(float3 c){return dot(c,float3(.3,.6,.1));}
float3 tA(float2 u){return uImgA.eval(float2(clamp(u.x,0.,1.),clamp(1.-u.y,0.,1.))*uSzA).rgb;}
float3 tB(float2 u){return uImgB.eval(float2(clamp(u.x,0.,1.),clamp(1.-u.y,0.,1.))*uSzB).rgb;}
// 그림: 사진은 그대로, 아이콘만인 표지는 맑은 아크릴에 새긴 서리 선(밝기를 새김 깊이로)
float4 picA(float2 u,float2 ld){
  float3 c=L(tA(u));
  if(uKnd.x<.5)return float4(c,1.);
  float e=1./360.,m=smoothstep(.16,.55,lum(tA(u)));
  float hx=lum(tA(u+float2(e,0.)))-lum(tA(u-float2(e,0.))),hy=lum(tA(u+float2(0.,e)))-lum(tA(u-float2(0.,e)));
  float lit=.45+.9*max(dot(normalize(float2(hx,hy)+1e-5),ld),0.)*min(1.,length(float2(hx,hy))*6.);
  return float4(float3(.82,.84,.86)*lit,m*.85);}
float4 picB(float2 u,float2 ld){
  float3 c=L(tB(u));
  if(uKnd.y<.5)return float4(c,1.);
  float e=1./360.,m=smoothstep(.16,.55,lum(tB(u)));
  float hx=lum(tB(u+float2(e,0.)))-lum(tB(u-float2(e,0.))),hy=lum(tB(u+float2(0.,e)))-lum(tB(u-float2(0.,e)));
  float lit=.45+.9*max(dot(normalize(float2(hx,hy)+1e-5),ld),0.)*min(1.,length(float2(hx,hy))*6.);
  return float4(float3(.82,.84,.86)*lit,m*.85);}
float4 pic(float2 u,float2 ld){float4 a=picA(u,ld);if(uMix<=0.)return a;return mix(a,picB(u,ld),uMix);}
// 무지개(박막 간섭 근사): 코사인 팔레트(IQ, MIT)
float3 irid(float ph){return .5+.5*cos(6.2832*(ph+float3(0.,.33,.67)));}
half4 main(float2 fragCoord){
  float2 fc=float2(fragCoord.x,uRes.y-fragCoord.y);
  float aw=uKnd.z>0.?uKnd.z:1.,sc=uKnd.w>0.?uKnd.w:.64;float nr=min(uRes.x*aw*1.55,uRes.y)*sc;
  float2 cen=float2(.5*uRes.x+uOff*uScale,.53*uRes.y);float2 uv=(fc-cen)/nr;float ps=1./nr;
  float k=uRot.z,still=uShp.z;
  float hd=uFx.w>0.?uFx.x:1.;CF=smoothstep(.45,1.,hd);float sp2=smoothstep(.15,.85,hd);
  float T=1.;float3 E=float3(0.);
  float3 ro=float3(0.,0.,6.),rd=normalize(float3(uv,-2.45));
  float yaw=uRot.x-.26*k,pit=uRot.y+.05*k,rol=.045*k;   // 쉬는 자세: 세로축 약 15° · 평면 안 약 2.5°
  float3x3 R=rY(yaw)*rX(pit)*rZ(rol),Ri=rZ(-rol)*rX(-pit)*rY(-yaw);
  float3 lo=Ri*ro,ld=Ri*rd,nW=R*float3(0.,0.,1.);
  float ct=abs(dot(nW,rd)),F=.04+.96*pow(1.-ct,5.);
  float2 tl=float2(-uRot.x-.26*k,uRot.y);
  float2 L2=normalize(float2(-.55,.85)+tl*1.6);   // 판 위 빛 방향 — 기울이면 돌아 모서리 빛이 변을 따라 흐름
  float3 gt=uGt.w>0.?uGt.rgb:float3(1.);
  float3 ec=mix(float3(1.),uHue.rgb,.14*uHue.w)*mix(float3(1.),gt,.22);
  float2 B=float2(.66,.96);float zs=.1*sp2+.004,th=.022;
  float2 BO=float2(.055,-.065)*sp2;float BR=-.05*sp2;   // 뒤판: 아래 · 오른쪽으로 밀리고 약 3° 돎
  float lv=uShp.w,amt=lv<.5?0.:lv<1.5?.01:lv<2.5?.02:.036;if(still>.5)amt*=.6;
  for(int pl=0;pl<2;pl++){
    bool back=pl==0;float zp=back?-zs:zs;float2 bb=back?B*1.015:B;
    float t1=(zp-lo.z)/ld.z,t2=(zp-th-lo.z)/ld.z;float2 q1=(lo+ld*t1).xy,q2=(lo+ld*t2).xy;
    if(back){q1=r2(-BR)*(q1-BO);q2=r2(-BR)*(q2-BO);}
    float d1=sdPlate(q1,bb,CP),d2=sdPlate(q2,bb,CP);
    float2 e=float2(.004,0.);float2 gn=normalize(float2(sdPlate(q1+e.xy,bb,CP)-sdPlate(q1-e.xy,bb,CP),sdPlate(q1+e.yx,bb,CP)-sdPlate(q1-e.yx,bb,CP))+1e-6);
    float an=atan(q1.y,q1.x),la=atan(L2.y,L2.x);
    float lit=(.18+.82*smoothstep(-.2,1.,dot(gn,L2))+.9*pow(.5+.5*cos(an-la),14.))*(.25+.75*CF);
    float3 tint=ec*(1.+.07*float3(sin(an*2.+1.),0.,-sin(an*2.+1.)));
    if(d1<0.){
      float2 fq=q1-float2(-bb.x,bb.y);float fs=dot(fq,normalize(float2(1.,-1.3)))-(.55+.55*tl.x+.4*tl.y);
      float fr=exp(-fs*fs*5.)*smoothstep(1.6,.2,length(fq))*(back?.35:1.)*hd;
      T*=.93-.05*F;E=E*(.93-.05*F)+float3(.9,.92,.95)*(back?F*.05+fr*.05:.012);
      if(!back){   // 앞판: 그림을 품음 — 맑은 아크릴 여백 안쪽에 꽉 참
        float2 pb=bb-float2(PM);float t3=(zp-th*.5-lo.z)/ld.z;float2 q3=(lo+ld*t3).xy;float dp=sdPlate(q3,pb,CP-PM*.5858);
        float pl3=0.;
        if(dp<0.){float2 u=q3/(2.*pb)+.5;float4 pc=pic(u,L2);float pa=pc.a*smoothstep(.1,.9,hd);pl3=lum(pc.rgb)*pa;
          T*=1.-pa;E=E*(1.-pa)+pc.rgb*pa*(.6+.4*hd);}
        E+=float3(.6)*smoothstep(ps*1.5,0.,abs(dp))*.18*hd;
        E+=float3(.9,.92,.95)*(F*.07+fr*.16);
        // 무지개 띠: 기울기로 자리가 옮겨 가는 얇은 비스듬한 띠 — 빛 받는 각도에서만. 광원 색 25%
        float sb=dot(q1,normalize(float2(.8,.6)))-(1.8*tl.x+1.3*tl.y-.1);
        float wb=exp(-sb*sb*55.)*(1.-.65*pl3);
        float3 rb=irid(sb*1.6+q1.y*.35+.15);rb=mix(rb,rb*uHue.rgb*1.15,.25*uHue.w);
        E+=rb*wb*amt*hd;
        if(uFx.w>0.){float sw=dot(q1,normalize(float2(.8,.6)))-mix(-1.7,1.7,uFx.y);E+=rb*exp(-sw*sw*40.)*.05*sin(3.1416*clamp(uFx.y,0.,1.))*(1.-.5*pl3);}
      }
    }
    float side=(d1<0.)!=(d2<0.)?1.:0.;
    E+=tint*side*lit*(back?.06:.1);
    E+=tint*smoothstep(ps*1.6,0.,abs(d1))*lit*(back?.55:.85)+tint*smoothstep(ps*1.3,0.,abs(d2))*lit*(back?.25:.4);
    if(!back){float2 cq=q1-float2(bb.x-.03,bb.y-.18);float sp=exp(-dot(cq,cq)*900.)*pow(.5+.5*cos(an-la),4.)*smoothstep(ps*2.,0.,abs(d1))*CF;
      E+=irid(q1.x*3.+uRot.x*2.)*sp*.5;}   // 분산: 오른쪽 변 위쪽 한 점
  }
  float3 Eo=pow(aces(E*1.05),float3(1./2.2));
  float a=clamp(max(1.-T,max(Eo.r,max(Eo.g,Eo.b))),0.,1.);
  return half4(half3(Eo),half(a));   // 미리 곱한 알파(원본은 Eo/a, a)
}
"""
