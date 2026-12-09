package app.civilight.pro.core.effects.seal

/**
 * 밀랍 봉인(붓기 · 누르기 · 떼기 · 굳기 → 금이 가고 조각이 밀려남) — AGSL. 원본: `design/detective-motion/gen/gl.py` SEAL.
 * - 값 잡음 · 해시 = 흔히 쓰는 공개 식, 높이장 → 법선 = 중앙 차분, 반사 = Blinn-Phong + Schlick 프레넬(공개 식)
 * - 출처 정리: artifact 저장소 research/detective-blur-chrome-seal.md (기법 조각 MIT · 공개 식만, 다른 코드는 옮기지 않음)
 * 좌표: p = 가운데 원점 · 위가 +y(원본과 같게 fragCoord의 y를 뒤집음), 짧은 변 반이 1 × uZoom.
 */
internal const val SEAL_AGSL = """
uniform float2 uRes; uniform float uT; uniform float uB; uniform float3 uAlb; uniform float3 uSpec; uniform float uMet; uniform float3 uPaper;
uniform shader uEmb; uniform float uZoom; uniform float uQs;
float h21(float2 p){return fract(sin(dot(p,float2(127.1,311.7)))*43758.5453);}
float vn(float2 p){float2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(h21(i),h21(i+float2(1.,0.)),f.x),mix(h21(i+float2(0.,1.)),h21(i+float2(1.,1.)),f.x),f.y);}
float eo(float x){return 1.-pow(1.-clamp(x,0.,1.),3.);}
float pour(){return eo(uT/.36);}
float press(){return smoothstep(.40,.50,uT);}
float wet(){return 1.-smoothstep(.6,1.,uT);}
float edgeR(float th){
  float w=(1.-pour())*.05*sin(6.*th+uT*40.);
  float r=1.+.05*sin(3.*th+1.3)+.03*sin(5.*th+.4)+.02*sin(8.*th+2.1)+.012*sin(13.*th+.7)+.006*sin(29.*th+1.9)+w;
  float dt=atan(sin(th+.62),cos(th+.62));
  return r+.15*exp(-dt*dt/.028);
}
const float RS=.64;
float emb(float2 p){float2 u=p/(RS*2.)+.5;return uEmb.eval(float2(clamp(u.x,0.,1.),clamp(1.-u.y,0.,1.))*512.).r;}
float Hs(float2 p){
  float r=length(p),th=atan(p.y,p.x);
  float R=edgeR(th)*(.16+.84*pour())*(1.+.05*press());
  float e=R-r;
  if(e<0.)return 0.;
  float pd=.2*(1.-exp(-e/.085))+.05*smoothstep(R*.92,R*.55,r)+.12*(1.-press())*clamp(1.-r*r/(R*R),0.,1.);
  float pr=press();
  if(pr<=0.)return pd;
  float inside=1.-smoothstep(RS-.012,RS+.006,r);
  float hin=.19+.085*emb(p);
  float hout=pd+.115*exp(-pow((r-RS-.065)/.07,2.))*(1.-exp(-e/.05));
  return mix(pd,mix(hout,hin,inside),pr);
}
const float2 CO=float2(.07,-.05);
float ca(int i){if(i==0)return .38;if(i==1)return 1.62;if(i==2)return 2.71;if(i==3)return 3.98;return 5.13;}
float jag(float rr,float fi){return .022*sin(rr*21.+fi*4.1)+.011*sin(rr*47.+fi*7.3)+.006*sin(rr*93.+fi);}
float sd(float2 v,int i){float a=ca(i);float rr=length(v);return v.y*cos(a)-v.x*sin(a)-jag(rr,float(i));}
float crackT(){return smoothstep(0.,.34,uB);}
float sep(){return eo((uB-.34)/.66);}
float groove(float2 p){
  if(uB<=0.)return 0.;
  float2 v=p-CO;float rr=length(v);float g=0.;
  for(int i=0;i<5;i++){float a=ca(i);float al=dot(v,float2(cos(a),sin(a)));
    float L=crackT()*(1.5+.25*h21(float2(float(i),3.)));
    g=max(g,(1.-smoothstep(.0,.011+.004*crackT(),abs(sd(v,i))))*step(0.,al)*(1.-smoothstep(L-.08,L,rr)));}
  return g;
}
float2 pieceQ(float2 p,int i){
  float fi=float(i);float a0=ca(i),a1=(i==4)?ca(0)+6.2832:ca(i+1);float am=.5*(a0+a1);
  float s=sep();float2 off=float2(cos(am),sin(am))*s*(.2+.12*h21(float2(fi,1.)))+float2(.02,-.06)*s;
  float rt=(h21(float2(fi,2.))-.5)*.5*s;
  float2 v=p-off-CO;float c=cos(-rt),sn=sin(-rt);v=float2(c*v.x-sn*v.y,sn*v.x+c*v.y);
  return v+CO;
}
float pieceM(float2 q,int i){float2 v=q-CO;int j=(i==4)?0:i+1;return smoothstep(0.,.006,sd(v,i))*smoothstep(0.,.006,-sd(v,j));}
float Hp(float2 p,int i){float2 q=pieceQ(p,i);float m=pieceM(q,i);if(m<=0.)return 0.;float hs=Hs(q);return (hs+.05*sep()*smoothstep(0.,.03,hs))*m;}
float Hall(float2 p){
  if(sep()<=0.)return max(Hs(p)-.13*groove(p),0.);
  float h=0.;for(int i=0;i<5;i++)h=max(h,Hp(p,i));return h;
}
int pick(float2 p){int k=-1;float h=0.;for(int i=0;i<5;i++){float v=Hp(p,i);if(v>h){h=v;k=i;}}return k;}
float Hid(float2 p,int k){if(k<0)return max(Hs(p)-.13*groove(p),0.);return Hp(p,k);}
half4 main(float2 fragCoord){
  float2 fc=float2(fragCoord.x,uRes.y-fragCoord.y);
  float2 p=(fc-.5*uRes)/(.5*min(uRes.x,uRes.y))*uZoom;
  int k=-1;float h=0.;
  if(length(p)<1.95){if(sep()>0.)k=pick(p);h=Hid(p,k);}
  float e=.0045;
  float rr=length(p);
  float fib=(vn(p*float2(38.,46.))-.5)*.008+(vn(p*150.)-.5)*.01;
  float3 paper=uPaper*(1.+fib*(1.-smoothstep(1.25,1.6,rr)*.7));
  float2 ld=normalize(float2(-.62,.78));
  if(h<=.0005&&rr<1.95){
    float occ=0.;
    for(int s=1;s<=4;s++){if(uQs>.5&&float(s)>uQs)break;float fs=float(s)*.038*(uQs>.5?4./uQs:1.);occ=max(occ,smoothstep(0.,.05,Hall(p+ld*fs)-fs*1.75));}
    float near=Hall(p+float2(.03,-.03));
    paper*=1.-.62*occ-.2*smoothstep(0.,.25,near)*(1.-occ);
  }
  float3 col=paper;
  float st=smoothstep(.30,.41,uT)*(1.-smoothstep(.52,.6,uT));
  float sh=1.-smoothstep(RS*1.05,RS*1.3+.2*(1.-smoothstep(.3,.42,uT)),length(p-float2(.05,-.06)));
  if(h>0.0005){
    float hx=Hid(p+float2(e,0.),k)-Hid(p-float2(e,0.),k),hy=Hid(p+float2(0.,e),k)-Hid(p-float2(0.,e),k);
    float3 n=normalize(float3(-hx/(2.*e),-hy/(2.*e),1.));
    float3 P=float3(p,h);
    float3 Lp=float3(-1.5,1.75,2.6);float3 Lv=normalize(Lp-P);float3 V=normalize(float3(.15,-.2,3.6)-P);float3 H=normalize(Lv+V);
    float ha=.25*(Hid(p+float2(.05,0.),k)+Hid(p-float2(.05,0.),k)+Hid(p+float2(0.,.05),k)+Hid(p-float2(0.,.05),k));
    float ao=1.-clamp((ha-h)*5.5,0.,.55);
    float w=wet();
    float thin=1.-smoothstep(0.,.07,h);
    float3 alb=uAlb*mix(1.,.82,1.-w);
    alb=mix(alb,uMet>.5?uSpec*.6:alb*1.7+.02,thin*(.25+.45*w));
    float wrap=(dot(n,Lv)+.4)/1.4;
    float3 dif=alb*(.18+.82*max(wrap,0.))*ao;
    float3 sc=mix(float3(1.),uSpec,uMet);
    float ex=mix(70.,420.,w);
    float F=.04+.96*pow(1.-max(dot(H,V),0.),5.);
    float sp=pow(max(dot(n,H),0.),ex)*(ex+2.)/48.*(.22+.6*w+F);
    float br=pow(max(dot(n,H),0.),7.)*(.10+.08*uMet);
    float3 L2=normalize(float3(1.3,-1.,1.4));float rim=pow(max(dot(n,normalize(L2+V)),0.),30.)*.12;
    float2 fc2=floor(p*240.);float fl=step(.975,h21(fc2))*pow(max(dot(normalize(n+float3(h21(fc2+3.)-.5,h21(fc2+7.)-.5,0.)*.9),H),0.),28.)*uMet*2.4;
    float edgeM=1.;if(k>=0)edgeM=smoothstep(.0,.03,pieceM(pieceQ(p,k),k));
    col=dif*mix(1.,.55,uMet)+sc*(sp*edgeM+br)+uSpec*fl*1.4+float3(.75,.8,1.)*rim*edgeM;
    col=mix(col,dif*.9,(1.-edgeM)*.6);
    if(k<0)col*=1.-.75*groove(p);
    col*=1.-.55*st*sh;
    float cover=smoothstep(0.,.012,h);
    col=mix(paper,col,cover);
  } else {
    col*=1.-.4*st*sh;
  }
  col=col/(1.+col*.18)*1.18;
  col=pow(max(col,0.),float3(1./2.2));
  col+=(h21(fragCoord)-.5)/255.;
  return half4(half3(col),1.);
}
"""
