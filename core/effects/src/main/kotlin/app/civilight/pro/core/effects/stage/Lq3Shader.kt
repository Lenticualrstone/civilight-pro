package app.civilight.pro.core.effects.stage

/**
 * 3D 레이마칭 무대 — 유리 모래시계 · 금 리본이 같이 쓰는 AGSL 셰이더.
 *
 * 원본: 아티팩트 저장소 `design/detective-motion/gen/liquid3d.py`(LQ3)를 AGSL로 옮김.
 * - smin · 둥근 상자 · 타원체 · 사면체 법선 · 코사인 팔레트 = Inigo Quilez 글의 기술 코드 조각(MIT)
 *   https://iquilezles.org/articles/smin/ · /distfunctions/ · /normalsSDF/ · /palettes/
 * - 톤 매핑 = Krzysztof Narkowicz 「ACES Filmic Tone Mapping Curve」(공개 글의 수식)
 *   https://knarkowicz.wordpress.com/2016/01/06/aces-filmic-tone-mapping-curve/
 * - 프레넬 = Schlick 근사(수식), 유리 굴절 · 세 파장 분산 · 두께 흡수(Beer–Lambert)는 원본에서 직접 쓴 식
 *
 * AGSL로 옮기며 바꾼 것:
 * - 진입점 `half4 main(float2 fragCoord)` — 좌표는 왼쪽 위가 원점이라 y를 뒤집어 GLSL의 gl_FragCoord와 맞춘다.
 * - 화소마다 같은 값(CC · KK · 카메라 틀 · 광원 자리 · 회전 cos/sin)은 Kotlin에서 계산해 uniform으로 넘긴다
 *   (원본은 main 첫머리에서 전역 변수에 담았다).
 * - out 매개변수 대신 float2를 돌려준다(smw).
 * - 금 먼지는 현상 액자 면의 일곱 점만(모래시계 보기는 0, 9판 사용자 결정).
 * - 9판 보충에서 뺀 것(금 먼지 · 반짝임 · 꼭짓점 별 글린트 · 가로 렌즈 줄기 · 광원 가운데 네 갈래 별)은 옮기지 않았다.
 * - 「녹아 다시 굳음」(uMl · uMs) · 「홈 열기 녹음」(uOp · uOq)은 9판 보충 3 확정 시안 그대로. 열기 카메라 내려봄은 Kotlin(Lq3Frame)에서 계산.
 * - 2D 부품은 원(3) · 선분(4)만 — 모래시계 속 액체 · 줄기 · 방울. 아틀라스 모양은 쓰지 않는다.
 *
 * 디버그 색(uDbg, 디버그 빌드 `--ef civDbg N`) — 실기기 「우윳빛 유리 + 점무늬」 원인 가르기용. 해당 없는 화소는 원래 그림을 어둡게(×0.2).
 * - 1 유리 뒤 2차 걷기 결과: 자홍 출발 즉시 맞힘(t = 0, 지금 식은 빗나감으로 처리) · 파랑 빗나감 · 청록 걸음 소진
 *   · 빨강 빠져나온 같은 면을 2dp 안에서 다시 맞힘(빠져나감으로 셈) · 붉은 회색 이웃 면을 2dp 안에서 맞힘 · 회색 유리 뒷벽(정상) · 주황 / 초록 액체(가까움 / 멂) · 분홍 / 노랑 크롬(가까움 / 멂)
 * - 2 벽 안 · 출구: 파랑 벽 안 출발점이 벽 밖 · 노랑 벽 안 걷기 소진 · 빨강 출구 전반사 · 초록 정상 굴절(밝기 = 1 − 안쪽 프레넬)
 * - 3 NaN: 평소 그림, 톤 매핑 앞 색이 NaN이면 자홍 · 무한대면 청록 · 유리 중간값(법선 · 굴절 방향)이 NaN이면 주황
 * - 4 1차 걸음 히트맵(밝기 = 걸음 / 상한, 소진 빨강) · 5 2차 걸음 히트맵(유리 화소)
 * - 6 유리 투과분(뒤 · envT 포함, 톤 매핑) · 7 유리 겉 반사분 · 8 1차 법선(n·½+½) · 9 출구 법선 · 10 출구 방향의 envT 그대로
 */
internal const val LQ3_AGSL = """
uniform float2 uRes; uniform float uScale; uniform float uT; uniform float uIr; uniform float uGold;
uniform float3 uK1; uniform float3 uK2; uniform float3 uBg;
uniform float uN; uniform float4 uR[48]; uniform float4 uP[48]; uniform float4 uQ[48];
uniform float4 uCam; uniform float4 uGl; uniform float4 uOrb; uniform float uZb;
uniform float4 uQ4;
uniform float4 uLt; uniform float4 uLA; uniform float4 uLB;
uniform float4 uHue; uniform float4 uMt; uniform float4 uGt; uniform float4 uLq; uniform float4 uFoc;
uniform float4 uB0; uniform float4 uB1;
uniform float4 uDust;    // 현상 액자 먼지: x 세기 · y 점 수 · z 퍼짐(dp) · w 안 씀
uniform float4 uMl; uniform float4 uMs;   // 녹아 다시 굳음: uMl x 녹음 · y 퍼짐 · z 굳음 · w 1이면 씀 / uMs x · y 판 반폭 · 반높이(px) · z 가장자리 출렁임 · w 위상
uniform float4 uOp; uniform float4 uOq;   // 홈 「열기」 녹음: uOp x 녹음 · y 퍼짐 · z 카메라 내려봄 · w 1이면 씀 / uOq x 밀려 올라가는 끝(무대 dp, 1e4 넘으면 없음) · y 물결 세기 · z 위상 · w 너울
// Kotlin이 미리 계산한 값
uniform float2 uCC; uniform float uKK; uniform float uNM; uniform float uNr; uniform float uOffPx;
uniform float4 uCs;      // cos/sin(uCam.x), cos/sin(uCam.y)
uniform float2 uGr;      // cos/sin(uGl.y)
uniform float3 uRO; uniform float3 uUU; uniform float3 uVV; uniform float3 uWW;
uniform float3 uLC; uniform float3 uLAw; uniform float3 uLBw; uniform float2 uLCs;
uniform float uDbg;      // 디버그 색 번호(0이면 끔) — 머리 주석의 표
// 평소 모래시계 빠른 길(Kotlin Lq3Frame.fast): 1차 걷기 = 유리만(uB 상자 안) + 매달린 실은 실마다 자기 상자 안에서만, 2차 = 유리 + 속 액체
uniform float uNm;       // 실 앞까지의 부품 수(실 부품은 목록 맨 뒤)
uniform float uNS; uniform float4 uSA[4]; uniform float4 uSB[4];   // 실 수 · 실마다 상자(무대 dp) 아래 끝 xyz + 첫 부품 번호 / 위 끝 xyz + 끝 부품 번호
uniform float4 uStp;     // x 걸음 계수(유리 · 띠 조각 — 액체는 늘 .72) · y 2차 걸음 상한 · z 실 걸음 상한 · w 1이면 빠른 길

const float TAU=6.2831853;
// 디버그 색에 쓰는 값(main 첫머리에서 0으로 둠). DG 유리 경로 · DH 2차 걷기(t, id) · DH0 2차가 출발 즉시 맞힘 · DX2 2차 걸음 소진
// DTIR 출구 전반사 · DPO 벽 안 출발점이 벽 밖 · DWX 벽 안 걷기 소진 · DS1 · DS2 걸음 수 · DX1 1차 걸음 소진 · DNAN 중간값 NaN
float DG,DSF,DH0,DX2,DTIR,DPO,DWX,DS1,DS2,DX1,DNAN,DSC,DXH,DFI;float2 DH;float3 DN1,DNE,DTR,DREF,DENV;
float bad3(float3 v){return (v.x==v.x&&v.y==v.y&&v.z==v.z&&abs(v.x)<1e30&&abs(v.y)<1e30&&abs(v.z)<1e30)?0.:1.;}
float h21(float2 p){return fract(sin(dot(p,float2(12.9898,78.233)))*43758.5453);}   // 작은 인자(부채꼴 · 먼지 번호)에만 — 큰 인자에선 sin 정밀도가 무너짐
// 화면 디더용 사인 없는 해시 — Dave Hoskins 「Hash without Sine」(MIT) https://www.shadertoy.com/view/4djSRW
// 화소 좌표(수천)를 sin에 넣지 않는다(기기마다 sin 범위 축소 정밀도가 달라 점무늬가 될 수 있음, AOSP 날씨 효과 bb2cb72 선례)
float hd(float2 p){float3 q=fract(float3(p.xyx)*.1031);q+=dot(q,q.yzx+33.33);return fract((q.x+q.y)*q.z);}
float3 TN(float3 c){if(uHue.w<=0.)return c;float l=dot(c,float3(.299,.587,.114));return mix(c,uHue.rgb*l,uHue.w);}
float3 TL(float3 c){if(uLq.w<=0.)return TN(c);float l=dot(c,float3(.299,.587,.114));return mix(c,uLq.rgb*l,uLq.w);}
float3 OBJ(float3 p){
  p.xz=float2(uCs.x*p.x-uCs.y*p.z,uCs.y*p.x+uCs.x*p.z);
  p.yz=float2(uCs.z*p.y-uCs.w*p.z,uCs.w*p.y+uCs.z*p.z);
  return p;}
// 월드 → 무대 dp. 가운데(uCC) 기준이라 값이 작다(부품 · 상자 자리도 Kotlin이 같은 기준으로 옮겨 넘김) — 큰 좌표의 정밀도 손실을 줄임
float3 PX(float3 p){return float3(p.x*uKK,-p.y*uKK,p.z*uKK);}
// 2차 smooth min — Inigo Quilez, MIT (iquilezles.org/articles/smin)
float smin3(float a,float b,float k){if(k<=0.)return min(a,b);float h=max(k-abs(a-b),0.)/k;return min(a,b)-h*h*k*.25;}
// 섞임 비율을 함께 돌려줌(x = 거리, y = 비율) — 같은 출처
float2 smw(float a,float b,float k){if(k<=0.)return float2(min(a,b),step(a,b));float h=clamp(.5+.5*(b-a)/k,0.,1.);return float2(mix(b,a,h)-k*h*(1.-h),h);}
// 2D 선분(두 반지름) — IQ distfunctions2d (MIT)
float sdSeg(float2 p,float2 a,float2 b,float ra,float rb){float2 pa=p-a,ba=b-a;float h=clamp(dot(pa,ba)/max(dot(ba,ba),1e-4),0.,1.);return length(pa-ba*h)-mix(ra,rb,h);}
float part(float2 p,float4 r,float4 k){
  if(k.x<3.5)return length(p-r.xy)-r.z;
  return sdSeg(p,r.xy,r.zw,k.y,k.z);}
// 3D 띠 조각(금 리본 · 매달린 실): 둥근 상자 거리(IQ distfunctions, MIT)를 띠 조각 틀에 맞춰 씀
float sdRib(float3 q,float4 r,float4 k,float4 s){
  float3 a=r.xyz,b=k.yzw,ba=b-a;float L=max(length(ba),1e-3);float3 e=ba/L;
  float u=dot(q-a,e),h=clamp(u,0.,L);float3 c=q-a-e*h;
  float3 n1=normalize(cross(e,float3(0.,0.,1.))+float3(0.,0.,1e-4));float3 n2=cross(e,n1);
  float ph=mix(r.w,s.w,h/L);float3 wd=cos(ph)*n1+sin(ph)*n2,td=cross(e,wd);
  float rr=s.z*.85;
  float3 bb=float3(abs(u-h),abs(dot(c,wd))-(s.x-rr),abs(dot(c,td))-(s.z-rr));
  return length(max(bb,0.))+min(max(bb.y,bb.z),0.)-rr;}
float hexr0(float2 p){p=abs(p);return max(p.x*.8660254+p.y*.5,p.y);}
float hexr(float2 p,float rn){return rn>0.?mix(hexr0(p),length(p)*.94,rn):hexr0(p);}
float sdS(float2 p,float2 a,float2 b){float2 pa=p-a,ba=b-a;float h=clamp(dot(pa,ba)/dot(ba,ba),0.,1.);return length(pa-ba*h);}
// 각진 수정 모래시계(육각 단면 회전체, 속 빈 껍질 + 위 · 아래 육각 판), 단위 dp, y 위
// 녹는 동안: rn 육각 → 둥근 단면 · so 속 빈 껍질 → 꽉 찬 덩이(예전엔 전역 변수 — 기기 컴파일러 차이를 피해 매개변수로)
float sdGlassM(float3 p,float rn,float so){
  float H=uGl.z;float hx=hexr(p.xz,rn);float2 q=float2(hx,abs(p.y));
  float nk=H*.1,B=H*.5,y1=H*.62,tp=H*.9;
  float2 a0=float2(nk,0.),a1=float2(B,y1),a2=float2(B*.9,tp),a3=float2(0.,tp);
  float d=min(min(sdS(q,a0,a1),sdS(q,a1,a2)),sdS(q,a2,a3));
  float R=q.y<y1?mix(nk,B,q.y/y1):mix(B,B*.9,(q.y-y1)/(tp-y1));
  if(q.x<R&&q.y<tp)d=-d;
  float sh=so>0.?mix(abs(d),d,so)-H*.024:abs(d)-H*.024;
  float pt=H*.045,Pr=B*1.1,rr=1.4;
  float2 e=float2(hx-Pr+rr,abs(abs(p.y)-tp-pt)-pt+rr);
  float pl=length(max(e,0.))+min(max(e.x,e.y),0.)-rr;
  return min(sh,pl);}
float sdGlass(float3 p){return sdGlassM(p,0.,0.);}
float3 GLQ(float3 p){float3 q=p-float3(0.,uGl.w,0.);q.y=-q.y;q.xy=float2(uGr.x*q.x+uGr.y*q.y,-uGr.y*q.x+uGr.x*q.y);return q;}
// ── 녹음(9판 보충): 한 덩이 액체(거리장 하나로 잇기). 타원체 거리 · 부드러운 합집합 = Inigo Quilez(MIT) ──
float sdEll(float3 p,float3 r){float k0=length(p/r),k1=length(p/(r*r));return k0*(k0-1.)/max(k1,1e-5);}
// op: 1이면 열기 녹음 모양 갈래
float sdSlump(float3 q0,float m,float yF,float op){
  float H=uGl.z,U0=H-yF,u=q0.y-yF,fh=U0*(1.-m),C=1.+5.*m;
  float an=atan(q0.z,q0.x),lb=1.+.5*sin(an*5.+.4)+.3*sin(an*3.-1.1);
  bool OP=op>.5;
  u+=(OP?H*.42*sin(3.1416*min(m*1.3,1.))*pow(clamp(length(q0.xz)/(H*.66),0.,1.3),3.)*lb:H*.32*sin(3.1416*min(m*1.4,1.))*pow(length(q0.xz)/(H*.62),2.))*step(fh,u);
  bool ab=u>fh;float u0=ab?fh+(u-fh)*C:u;
  float sx=ab&&OP?1.-.3*smoothstep(.1,.6,m):1.+.28*m*(ab?1.:1.-u/max(fh,1.));
  float3 sp=float3(q0.x/sx,yF+u0,q0.z/sx);sp.xy=float2(uGr.x*sp.x+uGr.y*sp.y,-uGr.y*sp.x+uGr.x*sp.y);
  float g=sdGlassM(sp,m,smoothstep(0.,.45,m))/(sx*(ab?C:1.));
  g-=H*(.03*m+(ab?.07*smoothstep(0.,.5,m):0.));
  g+=H*.012*m*(1.-m)*sin(q0.y*.09+uT*2.4+atan(q0.z,q0.x)*3.);
  if(OP){float w=smoothstep(.1,.45,m);
    float3 dq=q0-float3(0.,yF,0.);dq.xz*=1.+.06*sin(an*5.+.4+q0.y*.02);
    float dl=sdEll(dq,float3(H*(.62+.1*m),fh+H*(.12+.22*smoothstep(.1,.5,m)),H*(.62+.1*m)));
    g=mix(g,smin3(g,dl,H*.14),w);}
  float mo=sdEll(q0-float3(0.,yF,0.),float3(H*(.42+.5*m),H*(.08+.4*m),H*(.42+.5*m)));
  return mix(smin3(g,mo,H*(.04+.2*m)),mo,.7*smoothstep(.5,.95,m));}
// 흘러내리는 줄기 다섯: 덩이 겉을 타고 — 위가 굵고 아래로 가늘어짐, 끝에 방울, 줄기마다 시작 시각이 다름. fr = 덩이 앞머리 높이
float sdDrips(float3 q0,float m,float yF,float fr){
  float H=uGl.z,d=1e5;
  float fh=fr-yF,Rx=H*(.62+.1*m),Ry=fh+H*(.12+.22*smoothstep(.1,.5,m));
  for(int i=0;i<5;i++){float fi=float(i),hs=fract(sin(fi*91.7)*437.5),a=fi*1.2566+.234+.15*(hs-.5);
    float st=.16+.3*hs,g=clamp((m-st)/(.38+.16*hs),0.,1.);if(g<=0.)continue;
    float gt=clamp((m-st-.42)/.3,0.,1.);gt=gt*gt*(3.-2.*gt);g=g*(2.-g);
    float yT=yF+Ry*.8,L=(yT-yF)*g*mix(.5+.5*hs,1.,smoothstep(.6,.9,m)),yB=yT-L,yA=max(yT-(yT-yF)*gt*.97,yB);
    float hy=clamp((yT-q0.y)/max(L,1.),0.,1.);
    float aw=a+(.12*sin(hy*2.6+fi*2.1)+.06*hy*sin(uT*2.2+fi*1.9))*hy;
    float yc=clamp(q0.y,yB,yA),ey=(yc-yF)/Ry,rc=Rx*sqrt(max(1.-ey*ey,0.))*(1.+.06*sin(aw*5.+.4));
    float rr=H*mix(.06,.014,pow(hy,.55))*(1.-.15*g);
    float2 dir=float2(cos(aw),sin(aw));
    float c=length(float3(q0.x-dir.x*rc,q0.y-yc,q0.z-dir.y*rc))-rr;
    float eb=(yB-yF)/Ry,rb=Rx*sqrt(max(1.-eb*eb,0.))+H*.02;
    float bl=length((q0-float3(dir.x*rb,yB-H*.015,dir.y*rb))*float3(1.,.8,1.))-H*.05*(1.-.55*smoothstep(.85,1.,g));
    d=min(d,smin3(c,bl,H*.04));}
  return d;}
// 고인 웅덩이 → 화면을 덮는 얇은 막(둥근 가장자리, 부피 = 녹은 양)
float sdPool(float3 q0,float m,float s,float yF){
  float H=uGl.z,V=.6*H*H*H*smoothstep(.12,.95,m),hp0=H*.07;
  float R0=sqrt(V/(6.2832*hp0)),R=mix(R0,5.6*uKK,s*s*(3.-2.*s));
  float hp=max(mix(hp0,V/(6.2832*R*R),s),6.);
  if(R<1.)return 1e5;
  float an=atan(q0.z,q0.x),ph=uT*2.2;R*=1.+(.05*sin(an*5.+ph)+.03*sin(an*9.-ph*1.3))*(.4+s);
  float ry=(2.2*s+1.4*uOq.w)*(sin(q0.x*.052+q0.z*.031+uT*1.7)+.7*sin(q0.z*.067-q0.x*.029-uT*1.3)+.5*sin(q0.x*.09+q0.z*.083+uT*2.1));
  float2 e=float2(length(q0.xz)-R+hp,abs(q0.y-yF-hp-ry));
  return length(max(e,0.))+min(max(e.x,e.y),0.)-hp;}
float2 opLG(float3 p){float3 q0=p-float3(0.,uGl.w,0.);q0.y=-q0.y;float yF=-uGl.z*.99,m=uOp.x,s=uOp.y;
  float m1=min(m+.1*s,1.);float g=sdSlump(q0,m1,yF,1.)+uGl.z*.9*s*s;
  float l=smin3(sdDrips(q0,m,yF,yF+(uGl.z-yF)*(1.-m1))+uGl.z*.3*s,sdPool(q0,m,s,yF),uGl.z*.05);
  return float2(g,l);}
float sdMl(float3 p){
  float g=sdGlass(GLQ(p));
  float H=uGl.z,m=uMl.x,s=uMl.y;
  float3 q0=p-float3(0.,uGl.w,0.);q0.y=-q0.y;
  float bs=sdEll(q0-float3(0.,-H*.24,0.),float3(H*.78,H*.66,H*.62)*mix(.25,1.,smoothstep(.1,.85,m)));
  float gs=sdSlump(q0,m,-H*.5,0.)+H*.5*smoothstep(.55,1.,m);
  float b=smin3(gs,bs,H*.12);
  float an=atan(q0.y,q0.x);
  float3 sr=float3(uMs.x,uMs.y,H*.035);float3 bq=abs(q0)-sr+H*.03;
  float sl=length(max(bq,0.))+min(max(bq.x,max(bq.y,bq.z)),0.)-H*.03+uMs.z*sin(an*5.+uMs.w)*.5+uMs.z*sin(an*9.-uMs.w*1.3)*.3;
  return mix(m>0.?b:g,sl,smoothstep(0.,1.,s));}
float sdObj(float3 p){
  if(uOp.w>0.){float2 d=opLG(p);float o=smin3(d.x,d.y,uGl.z*.07*(.3+uOp.x));
    if(uOp.w<1.&&uMl.w>0.)o=mix(sdMl(p),o,uOp.w);   // 액자 보기에서 열기(근사): 녹아 다시 굳음의 덩이 → 열기 웅덩이를 거리값 자체로 섞어 이음(튀지 않게)
    return o;}
  if(uMl.w<=0.)return sdGlass(GLQ(p));
  return sdMl(p);}
float gl3(float3 pw){return sdObj(PX(OBJ(pw)))/uKK;}
// 띠 조각 경계: 축 선분까지 거리 − 단면 반대각 √(반너비² + 반두께²). sdRib의 아래 한계라 이것이 지금 가장 가까운 것보다 k 넘게 멀면 결과가 같다
float ribB(float3 q,float4 r,float4 k,float4 s){float3 pa=q-r.xyz,ba=k.yzw-r.xyz;float h=clamp(dot(pa,ba)/max(dot(ba,ba),1e-6),0.,1.);return length(pa-ba*h)-length(s.xz);}
float rib3(float d3,float3 p,float4 R,float4 P,float4 Q){
  if(P.x>10.5)return smin3(d3,length(p-R.xyz)-R.w,Q.y);
  float bnd=ribB(p,R,P,Q);return bnd>d3+Q.y?d3:smin3(d3,sdRib(p,R,P,Q),Q.y);}
// 부품 [0, i1) + 유리(무대 dp). 예전 map3과 같은 식
float2 mapP(float3 p,float i1){
  float d=1e5,W=1.,d3=1e5;
  for(int i=0;i<48;i++){
    if(float(i)>=i1)break;
    float4 R=uR[i],P=uP[i],Q=uQ[i];
    if(P.x>9.5)d3=rib3(d3,p,R,P,Q);
    else{float di=part(p.xy,R,P);float2 sh=smw(di,d,Q.y);d=sh.x;W=mix(W,Q.x,sh.y);}
  }
  float e=d+W;
  float dm=min(length(float2(max(e,0.),p.z))-W,d3);   // 2D 거리장을 둥근 두께 W로 부풀림
  float id=d3<=dm+1e-3?2.:0.;
  if(uGl.x>.5){float g=sdObj(p)*(uMl.w>0.||uOp.w>0.?.75:1.);if(g<dm){dm=g;id=1.;}}
  return float2(dm,id);}
float2 map3(float3 pw){float2 h=mapP(PX(OBJ(pw)),uN);return float2(h.x/uKK,h.y);}
// 실 하나(부품 [i0, i1))만 — 3D 부품끼리의 합(실은 k = 0이라 min)
float strD(float3 p,float i0,float i1){float d3=1e5;
  for(int i=0;i<48;i++){if(float(i)<i0)continue;if(float(i)>=i1)break;d3=rib3(d3,p,uR[i],uP[i],uQ[i]);}
  return d3;}
// 거리장 고르기(월드 단위): k 0 장면 전체 · 1 유리만 · 2 유리 + 실 앞 부품(속 액체)
float2 mapK(float3 pw,float k){float3 p=PX(OBJ(pw));
  if(k<.5){float2 h=mapP(p,uN);return float2(h.x/uKK,h.y);}
  if(k<1.5)return float2(sdObj(p)/uKK,1.);
  float2 h=mapP(p,uNm);return float2(h.x/uKK,h.y);}
// 0에 가까운 벡터도 NaN 없이(normalize(0)은 정의되지 않음 — 기기마다 다름)
float3 nz(float3 v){return v*inversesqrt(max(dot(v,v),1e-24));}
// 굴절 — GLSL refract와 같은 식. 전반사면 w = 0(기기마다 다른 처리를 피해 직접 계산)
float4 rfr(float3 I,float3 N,float eta){float d=dot(N,I);float k=1.-eta*eta*(1.-d*d);return k<0.?float4(0.):float4(eta*I-(eta*d+sqrt(k))*N,1.);}
// 사면체 법선 — Inigo Quilez, MIT (iquilezles.org/articles/normalsSDF)
// f: 거리장(mapK) — 맞힌 물체에 필요한 것만(유리를 맞혔으면 유리만, 비용)
float3 nrm(float3 p,float f){const float2 k=float2(1.,-1.);float h=(1.4+2.2*uGold)/uKK;
  return nz(k.xyy*mapK(p+k.xyy*h,f).x+k.yyx*mapK(p+k.yyx*h,f).x+k.yxy*mapK(p+k.yxy*h,f).x+k.xxx*mapK(p+k.xxx*h,f).x);}
float3 nrmG(float3 p){const float2 k=float2(1.,-1.);float h=.5/uKK;
  return nz(k.xyy*gl3(p+k.xyy*h)+k.yyx*gl3(p+k.yyx*h)+k.yxy*gl3(p+k.yxy*h)+k.xxx*gl3(p+k.xxx*h));}
float2 slab(float3 ro,float3 rd,float zb,float tm){
  if(abs(rd.z)<1e-4)return abs(ro.z)<=zb?float2(0.,tm):float2(1.,0.);
  float a=(-zb-ro.z)/rd.z,b=(zb-ro.z)/rd.z;return float2(max(min(a,b),0.),min(max(a,b),tm));}
// 광선 · 상자(무대 dp) 교차 — 들어가는 t · 나가는 t
float2 bxT(float3 q0,float3 iq,float3 b0,float3 b1){float3 a=(b0-q0)*iq,b=(b1-q0)*iq,lo=min(a,b),hi=max(a,b);
  return float2(max(max(lo.x,lo.y),lo.z),min(min(hi.x,hi.y),hi.z));}
float3 iqOf(float3 rd){float3 dq=OBJ(rd)*float3(uKK,-uKK,uKK);dq+=(1.-step(1e-9,abs(dq)))*1e-6;return 1./dq;}
// [t, t1]을 거리장 k로 걷기(ns 걸음까지). 걸음 계수: 액체 .72(두께 W가 곳곳에서 달라 거리장이 정확하지 않음) · 그 밖 uStp.x
float2 marchK(float3 ro,float3 rd,float t,float t1,float k,float ns){
  for(int i=0;i<100;i++){if(float(i)>=ns){DXH=1.;break;}float2 h=mapK(ro+rd*t,k);DSC+=1.;if(h.x<.0007+.0009*t)return float2(t,h.y);t+=h.x*(h.y<.5?.72:uStp.x);if(t>t1)break;}
  return float2(-1.,0.);}
// 두께 판(uZb) · 감싸는 상자(uB, 밖의 광선은 걷지 않음) 안에서 걷기
float2 march(float3 ro,float3 rd,float tm,float k,float ns){
  float2 r=slab(ro,rd,uZb/uKK,tm);
  if(uB0.w>0.){float2 b=bxT(PX(OBJ(ro)),iqOf(rd),uB0.xyz,uB1.xyz);r=float2(max(r.x,b.x),min(r.y,b.y));}
  if(r.x>=r.y)return float2(-1.,0.);
  return marchK(ro,rd,r.x,r.y,k,ns);}
// 실 하나를 자기 상자 구간 [t, t1]에서만
float2 marchS(float3 ro,float3 rd,float t,float t1,float i0,float i1){
  for(int i=0;i<48;i++){if(float(i)>=uStp.z){DXH=1.;break;}float h=strD(PX(OBJ(ro+rd*t)),i0,i1)/uKK;DSC+=1.;if(h<.0007+.0009*t)return float2(t,2.);t+=h*uStp.x;if(t>t1)break;}
  return float2(-1.,0.);}
// 실들: 지금 맞힘 hm보다 가까운 실을 실마다 자기 상자 구간 [t0, 맞힘 또는 t1]에서만 찾음
float2 strands(float3 ro,float3 rd,float t0,float t1,float2 hm){
  float3 q0=PX(OBJ(ro)),iq=iqOf(rd);float te=hm.x>0.?hm.x:t1;
  for(int k=0;k<4;k++){if(float(k)>=uNS)break;
    float2 b=bxT(q0,iq,uSA[k].xyz,uSB[k].xyz);b=float2(max(b.x,t0),min(b.y,te));
    if(b.x<b.y){float2 hs=marchS(ro,rd,b.x,b.y,uSA[k].w,uSB[k].w);if(hs.x>0.){hm=hs;te=hs.x;}}}
  return hm;}
// 1차 걷기. 빠른 길: 유리 상자 안은 유리만(속 액체는 유리 벽 안이라 밖에서 먼저 맞을 수 없음), 실은 실마다 자기 상자 안에서만
float2 prim(float3 ro,float3 rd){
  if(uStp.w<.5)return march(ro,rd,12.,0.,uQ4.x);
  float2 rs=slab(ro,rd,uZb/uKK,12.);if(rs.x>=rs.y)return float2(-1.,0.);
  float2 r=rs;if(uB0.w>0.){float2 b=bxT(PX(OBJ(ro)),iqOf(rd),uB0.xyz,uB1.xyz);r=float2(max(r.x,b.x),min(r.y,b.y));}
  float2 hm=r.x<r.y?marchK(ro,rd,r.x,r.y,1.,uQ4.x):float2(-1.,0.);
  return strands(ro,rd,rs.x,rs.y,hm);}
// 스튜디오 환경(소프트박스 · 띠 조명 · 점광)
float sbox(float3 r,float3 dir,float2 sz,float sf){float d=dot(r,dir);if(d<=0.)return 0.;float3 rp=r/d;
  float3 rt=normalize(cross(dir,float3(0.,0.,1.)+float3(.001,0.,0.)));float3 up=cross(rt,dir);float2 q=float2(dot(rp,rt),dot(rp,up));
  float2 e=abs(q)-sz;return 1.-smoothstep(-sf,sf,max(e.x,e.y));}
float3 env(float3 r){
  float NM=uNM;
  float3 c=mix(float3(.002,.0022,.003)+float3(.01,.011,.016)*exp(-abs(r.y)*6.),float3(.0024)+float3(.012)*exp(-abs(r.y)*6.),NM);
  float kb=sbox(r,normalize(float3(.25,1.,.3)),float2(.85,.38),.2);
  c+=mix(float3(1.,.985,.96),float3(1.,.88,.7),uGold)*3.4*kb*(.55+.45*smoothstep(-.6,.9,r.x+r.z));
  c+=float3(1.)*1.6*sbox(r,normalize(float3(-.6,.7,-.5)),float2(.22,.16),.05);
  c+=mix(mix(float3(.62,.82,1.),float3(.8),NM),float3(1.,.84,.6),uGold)*2.4*sbox(r,normalize(float3(-1.,.12,.32)),float2(.07,1.3),.04);
  c+=mix(mix(uK1,float3(dot(uK1,float3(.299,.587,.114))),NM),float3(1.,.5,.2),uGold)*3.6*sbox(r,normalize(float3(1.,.05,-.35)),float2(.05,1.1),.035);
  c+=float3(.95,.97,1.)*.9*exp(-abs(r.y-.03)*70.)*smoothstep(-.2,.6,-r.z);
  c+=float3(1.)*16.*smoothstep(.9965,.9995,dot(r,normalize(float3(-.45,.62,.75))));
  c+=mix(mix(uK2,float3(dot(uK2,float3(.299,.587,.114))),NM)*.22,float3(.42,.24,.08),uGold)*(1.-smoothstep(-.7,-.1,r.y));
  c+=float3(.1,.102,.11)*smoothstep(-.1,.95,r.z)*smoothstep(-.7,.8,r.y);
  return c;}
float3 envT(float3 r){float3 bd=normalize(float3(.05,.1,-1.));float g=max(dot(r,bd),0.);
  return env(r)*.5+mix(float3(.5,.68,1.),float3(.7),uNM)*uCam.w*(.025+.3*pow(g,6.)+pow(g,60.)*2.2);}
float3 chrome(float3 p,float3 rd,float3 n){
  float3 r=reflect(rd,n);float ct=clamp(dot(n,-rd),0.,1.);
  float3 F0=mix(mix(float3(.74,.76,.8),float3(.76),uNM),float3(1.,.77,.33),uGold);float3 F=F0+(1.-F0)*pow(1.-ct,5.);
  float3 po=(PX(OBJ(p))+float3(uCC,0.))/uKK;   // 박막 무늬 위상은 예전(무대 왼쪽 위 기준) 그대로
  float th=.5+.5*sin(po.x*2.3+po.y*3.1-uT*.6)*sin(po.z*2.7+po.y*1.3+uT*.4);
  // 박막 간섭 근사 — 코사인 팔레트(IQ palettes, MIT)
  float3 film=.5+.5*cos(TAU*(float3(0.,.33,.67)+th*.85+(1.-ct)*1.15));
  float fa=(.14+.46*pow(1.-ct,1.6))*uIr*(1.-.65*uGold);
  float3 c=env(r)*F*mix(float3(1.),film*1.3,fa);
  if(uOp.w>0.)c+=F*float3(.3,.31,.34)*(.35+.65*smoothstep(-.3,.9,r.y))*smoothstep(0.,.35,uOp.x)*(1.-.85*uOp.y)*uOp.w;   // 열기: 녹은 은이 먹 무대에 묻히지 않게 넓은 위 빛, 덮을 때는 낮춤
  float ao=clamp(map3(p+n*.16).x/.16,0.,1.);
  c*=(.35+.65*ao);
  if(uLt.x>0.){float3 l=uLC-p;float dl=length(l);l/=dl;
    c+=TN(float3(.7,.84,1.))*uLt.x*(pow(max(dot(r,l),0.),70.)*9.+max(dot(n,l),0.)*.12)/(1.+dl*dl*.8);}
  return c;}
// 빛나는 속 액체: 자체 발광, 좁은 목 가까이 가장 밝음 + 겉 반사 조금
float3 liqE(float3 p,float3 rd,float3 n){
  if(uLt.x<=0.)return chrome(p,rd,n);
  float ct=clamp(dot(n,-rd),0.,1.);
  float dn=length(p-uLC)*uKK/max(uGl.z,1.);
  float3 e=TL(float3(.66,.83,1.))*uLt.x*(.7+4.*exp(-dn*5.))*(.55+.45*ct)*(1.+.45*uFoc.z);
  float3 o=e+env(reflect(rd,n))*.25*(.04+.96*pow(1.-ct,5.));
  if(uLt.x<.25)o=mix(chrome(p,rd,n),o,uLt.x*4.);
  return o;}
// 유리: 겉 반사 + 벽 안 굴절(1.5) → 두께만큼 흡수 → 나가며 세 파장 분산 → 안의 액체 · 뒷벽 · 뒤 빛
float3 glass(float3 p,float3 rd,float3 n){
  float ct=clamp(dot(n,-rd),0.,1.);float Fr=.04+.96*pow(1.-ct,5.);
  float3 col=env(reflect(rd,n))*Fr;
  float3 ri=rfr(rd,n,1./1.5).xyz;
  float3 pi=p-n*(1.2/uKK);float ti=0.;
  float3 pe;float3 ne;
  if(uDbg>0.)DPO=gl3(pi)>0.?1.:0.;
  if(uQ4.y>.5){DWX=1.;for(int i=0;i<40;i++){float g=-gl3(pi+ri*ti);if(g<.0004&&ti>.3/uKK){DWX=0.;break;}ti+=max(g*.9,.3/uKK);}
    pe=pi+ri*ti;ne=nrmG(pe);}
  else{ti=(uGl.z*.048/uKK)/max(dot(ri,-n),.35);pe=pi+ri*ti;ne=-n;}
  float3 ab=exp(-float3(1.6,.95,.5)*ti*uKK*.03);
  float4 o4=rfr(ri,-ne,1.5);float tir=1.-o4.w;float3 o=tir>.5?reflect(ri,-ne):o4.xyz;DTIR=tir;DNE=ne;
  float4 oR4=rfr(ri,-ne,1.47),oB4=rfr(ri,-ne,1.535);
  float3 oR=oR4.w>.5?oR4.xyz:o,oB=oB4.w>.5?oB4.xyz:o;
  float3 tr;float hitL=0.;
  float3 p2=pe+o*(1./uKK);DSC=0.;DXH=0.;float fs=uStp.w;float2 h=march(p2,o,9.,fs*2.,fs>.5?uStp.y:uQ4.x);
  // 빠른 길: 2차 걷기는 유리 + 속 액체만, 실은 따로(판 · 모서리로 밖으로 빠져나간 광선이 실을 볼 수 있음)
  if(fs>.5){float2 rs=slab(p2,o,uZb/uKK,9.);if(rs.x<rs.y)h=strands(p2,o,rs.x,rs.y,h);}
  float3 q=p2+o*max(h.x,0.);float3 n2=h.x>0.?nrm(q,h.y>1.5?0.:fs*2.):ne;
  // 빠져나온 바로 그 면을 2dp 안에서 다시 맞힘(같은 면: 법선이 출구 법선과 거의 같음) = 출발 즉시 맞힘(t = 0)과 같게 「빠져나감」.
  // 예전 식은 t = 0만 빠져나감이고 0 < t인 같은 면 맞힘은 뒷벽(밝은 반사)으로 갈려, 계산 오차에 따라 화소마다 흰 점이 될 수 있었다.
  // 모서리에서 이웃 면을 가까이 맞히는 것(법선이 다름)은 그대로 맞힘.
  bool sf=h.x>0.&&h.y>.5&&h.y<1.5&&h.x*uKK<2.&&dot(n2,ne)>.9;
  bool hv=h.x>0.&&!sf;if(hv&&h.y<.5)hitL=1.;
  DG=1.;DH=h;DH0=h.x==0.?1.:0.;DSF=sf?1.:0.;DS2=DSC;DX2=DXH;DENV=envT(o);if(uDbg>0.)DNAN=max(DNAN,bad3(n)+bad3(ri)+bad3(o)+bad3(ne));
  if(hv){
    if(h.y<.5)tr=liqE(q,o,n2);else if(h.y>1.5)tr=chrome(q,o,n2);
    else{float c2=clamp(dot(n2,-o),0.,1.);float F2=.04+.96*pow(1.-c2,5.);float4 r4=rfr(o,n2,1./1.5);float3 r3=r4.w>.5?r4.xyz:o;
      tr=env(reflect(o,n2))*F2+(1.-F2)*float3(envT(r3+(oR-o)*1.6).r,envT(r3).g,envT(r3+(oB-o)*1.6).b)*mix(float3(.82,.9,1.),float3(.9),uNM);}
  }else tr=float3(envT(oR).r,envT(o).g,envT(oB).b);
  float ci=clamp(dot(ne,ri),0.,1.);float Fi=.04+.96*pow(1.-ci,5.);
  tr=mix(tr,envT(reflect(ri,-ne))*mix(float3(.85,.92,1.),float3(.9),uNM),max(tir,Fi*.7));DFI=Fi;
  col+=mix(float3(.55,.74,1.),float3(.74),uNM)*uCam.w*pow(1.-ct,4.)*.3;DREF=col;DTR=(1.-Fr)*tr*ab;
  if(uNM>.5){float3 gq=GLQ(PX(OBJ(p)));float pl=smoothstep(uGl.z*.86,uGl.z*.9,abs(gq.y));   // 판 = 시계 색, 유리 몸 = 유리 색
    float3 mt=mix(uGt.w>0.?uGt.rgb*(1.+.5*uFoc.y):float3(1.),uMt.rgb*(1.+.7*uFoc.x),pl);
    return col*mt+(1.-Fr)*tr*ab*mix(mt,mix(float3(1.),mt,.6),hitL*(1.-pl));}
  return col+(1.-Fr)*tr*ab;}
// ACES 근사 — Krzysztof Narkowicz
float3 aces(float3 x){return clamp((x*(2.51*x+.03))/(x*(2.43*x+.59)+.14),0.,1.);}
float2 S2(float3 w){float3 d=w-uRO;return 2.05*float2(dot(d,uUU),dot(d,uVV))/max(dot(d,uWW),1e-3);}
// 점광 둘레 매질 산란(블룸 근사): ∫ 1/(d²+e²) dt 를 닫힌 식으로
float glw(float3 c,float3 rd,float t1,float e){float3 oc=c-uRO;float tc=dot(oc,rd);float h=sqrt(max(dot(oc,oc)-tc*tc,0.)+e*e);
  return (atan((t1-tc)/h)-atan(-tc/h))/h;}
float angN(float a,float n,float sp){float x=a/TAU*n;float i=floor(x),f=fract(x);f=f*f*(3.-2.*f);
  float h0=h21(float2(i,3.1)),h1=h21(float2(mod(i+1.,n),3.1));
  return mix(.5+.5*sin(h0*TAU+uT*sp*(.6+h0)),.5+.5*sin(h1*TAU+uT*sp*(.6+h1)),f);}
float rays(float2 d){float r=length(d);if(r<1e-4)return 1.;float a=atan(d.y,d.x);
  float gb=1.+.45*dot(d/r,float2(sin(uLt.w),-cos(uLt.w)));
  float s1=pow(angN(a,72.,.9),10.),s2=pow(angN(a+.37,27.,.5),7.),ln=.16+.6*pow(angN(a+1.3,13.,.35),2.);
  return (s1*.9+s2*.8)*exp(-r/(ln*gb))*smoothstep(0.,.03,r)+.05*exp(-r*3.);}
// 빛 고리: 기운 평면과 광선의 교점 → 반지름까지 거리로 빛. 물체보다 뒤면 가림
float3 orbit(float3 ro,float3 rd,float th){
  if(uOrb.x<=0.)return float3(0.);
  float3 c0=float3(0.,-uGl.w/uKK,0.);float3 N=normalize(float3(.16,1.,uOrb.y));
  float dn=dot(rd,N);if(abs(dn)<1e-4)return float3(0.);
  float t=dot(c0-ro,N)/dn;if(t<0.||(th>0.&&th<t))return float3(0.);
  float3 q=ro+rd*t-c0;float dp=abs(length(q)-uOrb.z/uKK)*uKK;
  float3 ax=normalize(cross(N,float3(0.,0.,1.)));float3 ay=cross(N,ax);
  float an=atan(dot(q,ay),dot(q,ax));
  float hd=pow(.5+.5*cos(an-uOrb.w),16.),hd2=pow(.5+.5*cos(an-uOrb.w+2.6),30.);
  float lit=1.+uLt.x*.5*(.6+.4*sin(an*3.+uT*.8));
  return TN(float3(.55,.74,1.))*(exp(-dp*dp/1.4)*(.45+2.6*hd+1.2*hd2)+exp(-dp/10.)*.2*(.5+hd))*uOrb.x*lit;}
// 금 먼지(현상 액자 면 일곱 점만, 천천히 · 깜빡임 약하게): 작은 금 구슬, 도는 면이 위 소프트박스 · 점광을 받아 빛남
float3 dust(float3 col,float3 ro,float3 rd,float th){
  if(uDust.x<=0.||uQ4.w<=0.)return col;
  float sp=uDust.z/uKK;float3 c0=float3(0.,-uGl.w/uKK,0.);
  float nD=min(uDust.y,28.*uQ4.w),cm=.35;
  for(int i=0;i<28;i++){
    float fi=float(i);if(fi>=nD)break;float3 h=float3(h21(float2(fi,1.3)),h21(float2(fi,7.1)),h21(float2(fi,3.7)));
    float3 P=c0+float3((h.x-.5)*2.4,(fract(h.y+uT*.018*cm*(.6+h.z))-.5)*1.5,(h.z-.5)*1.4)*sp;
    float3 op=P-ro;float tp=dot(op,rd);if(tp<0.||(th>0.&&th<tp))continue;
    float dd=length(op-rd*tp)*uKK;float sz=.8+1.6*h.x;
    float a=1.-smoothstep(sz-.3,sz+.9,dd);if(a<=0.)continue;
    float uw=uT*cm;float3 nn=normalize(float3(sin(uw*1.3+fi*2.3),cos(uw*1.1+fi*1.7),.5+.5*sin(uw*.7+fi)));
    float3 c=env(reflect(rd,nn))*float3(1.,.74,.3)*.9+float3(.06,.035,.01);
    if(uLt.x>0.){float2 dl=S2(P)-uLCs;float rv=rays(dl)*uLt.y;float3 l=normalize(uLC-P);
      c+=TN(float3(1.,.8,.5))*uLt.x*(.25+3.5*rv)*(.3+.7*max(dot(nn,l),0.));
      c*=1.+2.5*rv*cm;}
    col=mix(col,c,a*uDust.x);
  }
  return col;}
// 디버그 색(uDbg). 표는 머리 주석. 바탕(해당 없는 화소)은 원래 그림을 어둡게. 음수를 돌려주면 평소 그림으로 계속.
float3 tm(float3 c){return pow(aces(c*1.05),float3(1./2.2));}
float3 dbg(float3 col,float2 hm){
  float m=floor(uDbg+.5);float3 bk=tm(col)*.2;
  if(m==1.){if(DG<.5)return bk;
    if(DH0>.5)return float3(1.,0.,1.);                         // 출발 즉시 맞힘(t = 0) — 지금 코드는 빗나감으로 처리
    if(DH.x<0.)return DX2>.5?float3(0.,1.,1.):float3(0.,.3,1.); // 걸음 소진 청록 · 진짜 빗나감 파랑
    bool nr=DH.x*uKK<2.;                                       // 2dp 안의 가까운 맞힘
    if(DSF>.5)return float3(1.,0.,0.);                         // 유리: 빠져나온 같은 면을 다시 맞힘(빠져나감으로 고쳐 셈) 빨강
    if(DH.y>.5&&DH.y<1.5)return nr?float3(.75,.45,.45):float3(.45);// 유리: 이웃 면을 가까이 맞힘 붉은 회색 · 멀면 회색(뒷벽)
    if(DH.y<.5)return nr?float3(1.,.5,0.):float3(0.,1.,.2);    // 액체: 가까우면 주황 · 멀면 초록
    return nr?float3(1.,.4,.7):float3(1.,.85,0.);}             // 크롬(실 · 조각): 가까우면 분홍 · 멀면 노랑
  if(m==2.){if(DG<.5)return bk;
    if(DPO>.5)return float3(0.,.3,1.);                         // 벽 안 출발점이 벽 밖
    if(DWX>.5)return float3(1.,.85,0.);                        // 벽 안 걷기 40걸음 소진
    if(DTIR>.5)return float3(1.,0.,0.);                        // 출구 전반사
    return float3(0.,1.,.2)*(1.-DFI);}                         // 정상 굴절(밝기 = 1 − 안쪽 프레넬)
  if(m==3.)return float3(-1.);                                // NaN 보기는 main 끝(톤 매핑 앞)에서
  if(m==4.){if(DX1>.5)return float3(1.,0.,0.);return float3(DS1/max(uQ4.x,1.));}       // 1차 걸음 히트맵 · 소진 빨강
  if(m==5.){if(DG<.5)return bk;if(DX2>.5)return float3(1.,0.,0.);return float3(DS2/max(uQ4.x,1.));}   // 2차 걸음
  if(m==6.){if(DG<.5)return bk;return tm(DTR);}                // 유리 투과분(envT 포함)
  if(m==7.){if(DG<.5)return bk;return tm(DREF);}               // 유리 겉 반사분
  if(m==8.){if(hm.x<0.)return bk;return DN1*.5+.5;}            // 1차 법선
  if(m==9.){if(DG<.5)return bk;return DNE*.5+.5;}              // 출구 법선
  if(m==10.){if(DG<.5)return bk;return tm(DENV);}              // envT(출구 방향) 그대로
  return float3(-1.);}
half4 main(float2 fragCoord){
  float2 fc=float2(fragCoord.x,uRes.y-fragCoord.y);
  float2 uv=(fc-.5*uRes-float2(uOffPx,0.))/uNr;
  float3 ro=uRO;
  float3 rd=normalize(uv.x*uUU+uv.y*uVV+2.05*uWW);
  float3 bg=uBg*(1.1-.5*dot(uv,uv))+float3(.5,.68,1.)*uCam.w*.035*exp(-dot(uv,uv)*6.);
  float3 col=bg;
  DG=0.;DSF=0.;DH0=0.;DX2=0.;DTIR=0.;DPO=0.;DWX=0.;DS2=0.;DNAN=0.;DFI=0.;DH=float2(-1.,0.);DN1=float3(0.);DNE=float3(0.);DTR=float3(0.);DREF=float3(0.);DENV=float3(0.);
  DSC=0.;DXH=0.;
  float2 hm=prim(ro,rd);DS1=DSC;DX1=DXH;
  float tp=-1.;
  if(uCam.z>0.){float fy=(uCC.y-uCam.z)/uKK;tp=rd.y<0.?(fy-ro.y)/rd.y:-1.;}
  float th=-1.;
  if(hm.x>0.&&(tp<0.||hm.x<tp)){float3 p=ro+rd*hm.x;float3 n=nrm(p,uStp.w>.5&&hm.y>.5&&hm.y<1.5?1.:0.);DN1=n;
    col=hm.y<.5?liqE(p,rd,n):hm.y>1.5?chrome(p,rd,n):glass(p,rd,n);th=hm.y<.5||hm.y>1.5?hm.x:-1.;
    float cw=uMl.w>0.&&hm.y>.5&&hm.y<1.5?smoothstep(.06,.6,uMl.x)*(1.-smoothstep(.0,.7,uMl.z)):0.;
    if(uOp.w>0.&&hm.y>.5&&hm.y<1.5){float2 lg=opLG(PX(OBJ(p)));cw=mix(cw,lg.y<lg.x+2.?1.:smoothstep(.1,.7,uOp.x),uOp.w);}   // 열기: 줄기 · 웅덩이 · 막은 늘 액체 은, 몸은 천천히 유리 → 은
    if(cw>0.){float3 lc=chrome(p,rd,n)*mix(1.7,.4,uOp.w>0.?uOp.y:0.)*(uMt.w>0.?mix(float3(1.),uMt.rgb*1.25,.65*(1.-uOp.y)):float3(1.));
      if(uOp.w>0.)lc=mix(lc,.95*lc/(1.+.95*lc),uOp.y);col=mix(col,lc,cw);if(cw>.5)th=hm.x;
      if(uOp.w>0.&&uOq.x<1e4){float xs=fragCoord.x/uScale,ys=fragCoord.y/uScale;   // 밀려 올라가는 막의 끝: 둥글게 말린 가장자리
        float yL=uOq.x+uOq.y*(sin(xs*.022+uOq.z)+.45*sin(xs*.022*2.3-uOq.z*1.7)),e=(yL-ys)/16.;
        if(e>0.&&e<1.){float3 nb=normalize(n-uVV*2.6*pow(1.-e,1.5));col=chrome(p,rd,nb)*1.7*mix(.45,1.,smoothstep(0.,.18,e));}}}
    if(uMl.w>0.&&hm.y>.5&&hm.y<1.5){float fo=smoothstep(.2,.8,uMl.z);col=mix(col,bg,fo);if(fo>.5)th=-1.;}}   // 굳으며 판은 맑아져 카드 그림판으로 넘어감
  else if(tp>0.){                                       // 바닥 되비침 · 커스틱(물결무늬)
    float3 pf=ro+rd*tp;float2 q=pf.xz;float3 fcol=bg;
    float3 r2=reflect(rd,float3(0.,1.,0.));
    float2 h2=uQ4.z>.5?march(pf+r2*.01,r2,5.,0.,uQ4.x):float2(-1.,0.);
    if(h2.x>0.){float3 p2=pf+r2*.01+r2*h2.x;float3 n2=nrm(p2,0.);fcol+=(h2.y<.5?liqE(p2,r2,n2):h2.y>1.5?chrome(p2,r2,n2):glass(p2,r2,n2))*.3*exp(-h2.x*.9);}
    else fcol+=env(r2)*.035;
    float2 qq=q*float2(1.,1.4)-float2(.12,-.05);
    float m=exp(-dot(qq,qq)*1.35);
    float c1=abs(sin(q.x*6.5+sin(q.y*4.8+uT*.9)*1.4+uT*.55));
    float c2=abs(sin(q.y*7.2+sin(q.x*4.1-uT*.7)*1.6-uT*.35));
    float ca=pow(1.-min(c1,c2),9.)+.35*pow(1.-max(c1,c2),14.);
    float3 ctint=mix(.68+.32*cos(TAU*(float3(0.,.33,.67)+q.x*.35+q.y*.2+uT*.05)),float3(1.,.72,.34),uGold);
    fcol+=ctint*ca*m*.42*(1.-uOp.w);
    if(uOp.w>0.){float rq=length(q*float2(1.,1.2));fcol+=float3(.15,.155,.165)*exp(-rq*rq*.13)*uOp.w;}   // 열기: 덩이를 받치는 옅은 바닥 빛(되비침만, 물결무늬 없음)
    fcol*=1.-.75*exp(-dot(qq,qq)*4.5);
    col=mix(bg,fcol,exp(-max(tp-5.6,0.)*.9)*(uOp.w>0.?smoothstep(.05,.4,uOp.x)*uOp.w:1.));   // 열기: 받침 면이 녹기와 함께 옅게 나타남
  }
  if(uDbg>0.){float3 dc=dbg(col,hm);if(dc.x>=0.)return half4(half3(dc),1.);}
  col+=orbit(ro,rd,th);
  col=dust(col,ro,rd,th);
  if(uLt.x>0.){
    // 속 광원: 매질 산란 블룸(목 + 위 · 아래 덩어리) → 방사형 빛줄기 → 가운데 작고 둥근 점(9판: 별 · 렌즈 줄기 없음)
    float t1=th>0.?th:20.,sc=uGl.z/uKK;
    float g=glw(uLC,rd,t1,sc*.05)*(1.-.2*(uMl.w>0.?uMl.z:0.)),gb=glw(uLAw,rd,t1,sc*.12)*uLA.z*.35+glw(uLBw,rd,t1,sc*.12)*uLB.z*.35;
    col+=(TN(float3(.5,.7,1.))*g+TL(float3(.5,.7,1.))*gb*(1.+.45*uFoc.z))*uLt.x*sc*.009;
    if(uMl.w>0.&&uMl.z>0.)col+=TN(float3(.5,.7,1.))*glw(uLC,rd,t1,sc*.45)*uMl.z*1.3*uLt.x*sc*.009;   // 카드 뒤 넓고 옅은 번짐 — 카드가 허공에 뜨지 않게
    float2 d=uv-uLCs;float su=sc*.33;float fl=.85+.15*sin(uT*2.3)*sin(uT*1.37);
    float rv=uLt.y>0.?rays(d/(su*1.7))*uLt.y*fl:0.;   // 빛줄기 세기 0(현상 액자 · 녹는 끝)이면 계산 안 함
    col+=TN(float3(.42,.6,1.))*rv*.3+TN(float3(.85,.92,1.))*rv*rv*.4;
    col+=TN(float3(.6,.78,1.))*uLt.z*exp(-dot(d/(su*1.4),d/(su*1.4))*900.)*fl;
  }
  col*=1.-.42*dot(uv,uv)*(1.-uOp.z);   // 열기: 막이 화면을 덮으면 모서리 비네트 없음
  if(uHue.w>0.){float lm=dot(col,float3(.299,.587,.114));col=mix(col,float3(lm)*float3(.97,.98,1.),(1.-uLt.x)*.85);}   // 빛이 꺼지면 유리까지 은회색으로
  if(uDbg>2.5&&uDbg<3.5){
    if(!(col.x==col.x&&col.y==col.y&&col.z==col.z))return half4(1.,0.,1.,1.);   // 색이 NaN
    if(!(abs(col.x)<1e30&&abs(col.y)<1e30&&abs(col.z)<1e30))return half4(0.,1.,1.,1.);   // 색이 무한대
    if(DNAN>.5)return half4(1.,.5,0.,1.);}                     // 유리 중간값(법선 · 굴절 방향)이 NaN
  col=aces(col*1.05);
  col=pow(col,float3(1./2.2));
  col+=(hd(fc+fract(uT))-.5)/255.;
  return half4(half3(col),1.);
}
"""
