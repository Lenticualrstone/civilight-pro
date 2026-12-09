package app.civilight.pro.core.effects.liquid

/**
 * 2D 액체 은(순간 효과 · 화면 전환) — AGSL. 원본: `design/detective-motion/gen/liquid.py` LIQ(덮개 모드 uMode = 0만).
 * - smooth min · 2D 거리 함수 = Inigo Quilez(MIT 기법 조각) https://iquilezles.org/articles/smin/ · /distfunctions2d/
 * - 박막 간섭 = IQ 코사인 팔레트(MIT) https://iquilezles.org/articles/palettes/
 * - 톤 매핑 = Krzysztof Narkowicz ACES 근사(공개 글의 수식)
 * - 아틀라스 거리장 = Felzenszwalb · Huttenlocher 거리 변환(논문 알고리즘, Kotlin에서 계산)
 * 좌표: p = 화면 dp(왼쪽 위 원점, 아래로 +). 조각은 [LiqParts]가 채운다.
 * 원본에서 뺀 것: 무대 모드(uMode 1) · 바닥 · 금 먼지 · 별 · 타원 철사 · 소용돌이(이번 범위의 효과가 쓰지 않음).
 */
internal const val LIQ_AGSL = """
uniform float2 uRes; uniform float uScale; uniform float uT; uniform float uDark; uniform float uIr;
uniform float3 uK1; uniform float3 uK2; uniform float3 uInk; uniform float3 uShc;
uniform float uN; uniform float4 uR[48]; uniform float4 uP[48]; uniform float4 uQ[48];
uniform float4 uRip; uniform float uEnc; uniform float uGold;
uniform shader uAtlas;
const float TAU=6.2831853;
float h21(float2 p){return fract(sin(dot(p,float2(12.9898,78.233)))*43758.5453);}
// 2차 smooth min + 섞임 비율 — IQ (MIT)
float smw(float a,float b,float k,out float h){if(k<=0.){h=step(a,b);return min(a,b);}h=clamp(.5+.5*(b-a)/k,0.,1.);return mix(b,a,h)-k*h*(1.-h);}
// 2D 거리 함수 — IQ distfunctions2d (MIT)
float sdBox(float2 p,float2 b,float r){r=min(r,min(b.x,b.y));float2 q=abs(p)-b+r;return length(max(q,0.))+min(max(q.x,q.y),0.)-r;}
float sdSeg(float2 p,float2 a,float2 b,float ra,float rb){float2 pa=p-a,ba=b-a;float h=clamp(dot(pa,ba)/max(dot(ba,ba),1e-4),0.,1.);return length(pa-ba*h)-mix(ra,rb,h);}
// 아틀라스: 칸 192px — 0 물방울 · 1 「C」, 15 = 「Civilight」 글자(768×192, 둘째 줄). 8비트에 ±uEnc px로 담음
float atl(float idx,float2 q){
  float2 o,s;if(idx>14.5){o=float2(0.,192.);s=float2(768.,192.);}else{o=float2(idx*192.,0.);s=float2(192.);}
  float2 l=q+s*.5;float2 lc=clamp(l,float2(2.),s-2.);
  float v=uAtlas.eval(o+lc).r;v=(v-.5)*2.*uEnc;
  return v+length(l-lc);
}
float wave(float x,float4 k){return k.y*(sin(x*k.z+k.w)+.45*sin(x*k.z*2.3-k.w*1.7));}
float part(float2 p,float4 r,float4 k){
  float t=k.x;
  if(t<1.5){float2 c=p-r.xy;c*=float2(1.-.06*k.z,1.+.1*k.z);return sdBox(c,r.zw,k.y);}
  if(t<2.5)return abs(sdBox(p-r.xy,r.zw,k.y))-k.z;
  if(t<3.5)return length(p-r.xy)-r.z;
  if(t<4.5)return sdSeg(p,r.xy,r.zw,k.y,k.z);
  if(t>5.5&&t<6.5){
    float2 c=(p-r.xy)/r.z;float m=k.w,wb=sin(3.14159*m);
    c+=6.*wb*float2(sin(c.y*.045+uT*3.1),cos(c.x*.05-uT*2.7));
    float d=(mix(atl(k.y,c),atl(k.z,c),smoothstep(0.,1.,m))-5.*wb)*r.z;
    if(r.w!=0.)d=max(d,r.w*(p.x-r.x));
    return d;
  }
  if(t>7.5&&t<8.5){
    float2 c=p-r.xy;float rr=length(c),sec=TAU/k.y,an=atan(c.y,c.x)+k.w,id=floor(an/sec+.5),a=an-id*sec;
    float L=r.w*(.4+.6*h21(float2(id,4.1))),m=r.z+L*.5;
    return sdSeg(float2(rr*cos(a)-m,rr*sin(a)),float2(-L*.5,0.),float2(L*.5,0.),k.z,k.z*.35);
  }
  float w=wave(p.x,k);
  return max(r.y+w-p.y,p.y-(r.z+w*.8))/sqrt(1.+k.y*k.y*k.z*k.z*1.3);
}
float3 scene(float2 p){
  float d=1e5,W=1.,F=0.;
  for(int i=0;i<48;i++){
    if(float(i)>=uN)break;
    float4 q=uQ[i];float h;float di=part(p,uR[i],uP[i]);
    if(q.w>.5&&di<0.){d=di;W=q.x;F=q.z;}
    else{d=smw(di,d,q.y,h);W=mix(W,q.x,h);F=mix(F,q.z,h);}
  }
  return float3(d,W,F);
}
float rip(float2 p){if(uRip.w<=0.)return 0.;
  if(uRip.w>=10.){float a=uRip.z,A=uRip.w-10.;return A*(sin(p.x*.02+p.y*.03-a*6.)+.6*sin(p.x*.034-p.y*.016+a*4.)+.4*sin(length(p-uRip.xy)*.03-a*8.));}
  float r=length(p-uRip.xy),a=uRip.z;return uRip.w*exp(-a*3.4)*sin(r*.42-a*17.)*exp(-r/40.)*smoothstep(0.,.06,a);}
float sbox(float3 r,float3 dir,float2 sz,float sf){float d=dot(r,dir);if(d<=0.)return 0.;float3 rp=r/d;
  float3 rt=normalize(cross(dir,float3(.001,0.,1.)));float3 up=cross(rt,dir);float2 q=float2(dot(rp,rt),dot(rp,up));float2 e=abs(q)-sz;return 1.-smoothstep(-sf,sf,max(e.x,e.y));}
float3 envL(float3 r){
  float y=r.y;
  float3 c=mix(float3(.58,.59,.62),float3(1.),smoothstep(-.04,.62,y));
  c=mix(c,uInk*.5+.012,smoothstep(.02,-.1,y)*smoothstep(-.66,-.26,y));
  c=mix(c,float3(.36,.365,.38),smoothstep(-.42,-.9,y));
  c+=float3(1.)*2.4*sbox(r,normalize(float3(.3,1.,.62)),float2(.8,.3),.22);
  c+=float3(1.)*1.3*sbox(r,normalize(float3(-1.,.3,.55)),float2(.06,.8),.05);
  c+=uK1*1.3*sbox(r,normalize(float3(1.,.1,.4)),float2(.05,.85),.04);
  return c;
}
float3 envD(float3 r){
  float y=r.y;
  float3 c=float3(.006,.0065,.009)+float3(.03,.031,.04)*smoothstep(-.1,.8,y);
  c+=float3(.9,.92,1.)*.4*exp(-abs(y+.05)*22.);
  c+=float3(.2,.205,.22)*smoothstep(-.1,.95,r.z)*smoothstep(-.7,.8,y);
  c+=float3(1.,.985,.96)*3.*sbox(r,normalize(float3(.3,1.,.6)),float2(.85,.32),.22);
  c+=float3(.62,.82,1.)*1.6*sbox(r,normalize(float3(-1.,.22,.45)),float2(.06,1.),.08);
  c+=uK1*2.8*sbox(r,normalize(float3(1.,.08,.32)),float2(.05,.9),.035);
  c+=uK2*.16*smoothstep(-.1,-.7,y);
  c+=float3(1.)*9.*smoothstep(.9962,.9995,dot(r,normalize(float3(-.45,.62,.75))));
  return c;
}
float3 chromeAt(float2 p,float3 s,float2 g){
  float W=max(s.y,.5);
  float a=clamp(-s.x/W,0.,1.),b=clamp(-s.x/(W*3.2),0.,1.);
  float t=(1.-a)/sqrt(max(a*(2.-a),.002))+.24*(1.-b)/sqrt(max(b*(2.-b),.002));
  float2 gr=float2(rip(p+float2(.7,0.))-rip(p),rip(p+float2(0.,.7))-rip(p))/.7;
  float2 sl=g*t-gr;
  float3 n=normalize(float3(sl.x,-sl.y,1.));
  float2 cc=uRes/uScale*.5;
  float3 v=normalize(float3((p.x-cc.x)/(max(cc.x,cc.y)*7.),-(p.y-cc.y)/(max(cc.x,cc.y)*7.),-1.));
  float an=.18*sin(uT*.35);v.xz=float2x2(cos(an),-sin(an),sin(an),cos(an))*v.xz;
  float3 r=reflect(v,n);float ct=clamp(dot(n,-v),0.,1.);
  float3 F0=mix(float3(.78,.79,.82),float3(1.,.77,.33),uGold);float3 Fr=F0+(1.-F0)*pow(1.-ct,5.);
  float3 env=uDark>.5?envD(r):envL(r);
  float th=.5+.5*sin(p.x*.031+p.y*.023-uT*.5)*sin(p.y*.027-p.x*.012+uT*.35);
  float3 film=.5+.5*cos(TAU*(float3(0.,.33,.67)+th*.85+(1.-ct)*1.15));
  float3 c=env*Fr*mix(float3(1.),film*1.3,(.06+.42*pow(1.-ct,1.6))*uIr*(1.-.65*uGold));
  float pm=smoothstep(.55,.97,a)*s.z;
  if(pm>0.){float fs=.04+.96*pow(1.-ct,5.);c=mix(c,uInk*(1.-fs)+env*fs*.8,pm);}
  return c;
}
float3 tone(float3 c){c*=1.05;c=clamp((c*(2.51*c+.03))/(c*(2.43*c+.59)+.14),0.,1.);return pow(c,float3(1./2.2));}
half4 main(float2 fragCoord){
  float2 p=fragCoord/uScale;
  float3 s0=scene(p);
  float3 ss=scene(p-float2(0.,3.5));
  float ba=(1.-smoothstep(-3.,10.,ss.x))*(uDark>.5?.5:.17)+(1.-smoothstep(0.,2.2,s0.x))*(uDark>.5?.3:.12);
  float3 base=pow(uShc,float3(1./2.2));
  float cov=clamp(.5-s0.x*uScale,0.,1.);
  float3 col=base;float al=ba;
  if(cov>0.){
    float e=.6;float2 g=float2(scene(p+float2(e,0.)).x-s0.x,scene(p+float2(0.,e)).x-s0.x)/e;g/=max(length(g),.2);
    float3 c=tone(chromeAt(p,s0,g));
    al=cov+ba*(1.-cov);col=(c*cov+base*ba*(1.-cov))/max(al,1e-4);
  }
  col+=(h21(fragCoord+fract(uT))-.5)/255.;
  return half4(half3(col*al),half(al));
}
"""
