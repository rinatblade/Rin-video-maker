#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying vec2 vUv;
uniform sampler2D uA;
uniform float uTime;
uniform float uRatio;
uniform float uStrength;
uniform vec4 uGrade1;   // brightness, contrast, saturation, temperature
uniform vec4 uGrade2;   // tint, vignette, grain, fade
uniform float uMode;    // colour filter
uniform vec4 uPart;     // type, density, size, speed
uniform vec3 uPColor;
uniform float uLight;
uniform vec3 uLColor;
#define PI 3.14159265359
float hash(vec2 p){ return fract(sin(dot(p, vec2(12.9898,78.233)))*43758.5453); }
float noise(vec2 p){ vec2 i=floor(p), f=fract(p); f=f*f*(3.0-2.0*f); return mix(mix(hash(i),hash(i+vec2(1,0)),f.x), mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x), f.y); }
float fbm(vec2 p){ return 0.5*noise(p)+0.25*noise(p*2.03)+0.125*noise(p*4.01)+0.0625*noise(p*8.05); }
vec3 hue(float h){ return clamp(abs(fract(h+vec3(0.0,0.667,0.333))*6.0-3.0)-1.0,0.0,1.0); }
mat2 rot(float a){ return mat2(cos(a),sin(a),-sin(a),cos(a)); }
float heartShape(vec2 q){ q*=1.2; q.y+=0.15; q.x=abs(q.x); float d = q.y+q.x>1.0 ? length(q-vec2(0.25,0.75))-0.3536 : sqrt(min(dot(q-vec2(0,1),q-vec2(0,1)), dot(q-0.5*max(q.x+q.y,0.0),q-0.5*max(q.x+q.y,0.0))))*sign(q.x-q.y); return smoothstep(0.08,-0.02,d); }
float starShape(vec2 q,float n,float inner){ float a=atan(q.x,q.y); float f=abs(fract(a/(2.0*PI)*n)-0.5)*2.0; float rr=mix(inner,1.0,f); return smoothstep(rr,rr-0.12,length(q)); }
vec4 sprite(int t, vec2 q, float rnd, float tm){
  float d=length(q);
  if(t==1){ return vec4(uPColor, smoothstep(1.0,0.2,d)*0.95); }
  if(t==3){ q=rot(rnd*6.28+tm*(rnd-0.5)*3.0)*q; q.x*=1.0+abs(sin(tm*2.0+rnd*9.0))*0.9; float leaf=smoothstep(0.05,-0.03,length(vec2(abs(q.x)+0.55,q.y))-1.05); float vein=smoothstep(0.07,0.0,abs(q.x))*0.35;
    vec3 c=rnd<0.33?vec3(0.85,0.33,0.08):rnd<0.66?vec3(0.95,0.68,0.1):vec3(0.62,0.14,0.06); return vec4(mix(c,uPColor,0.35)*(1.0-vein), leaf); }
  if(t==4){ q=rot(rnd*6.28+tm*(rnd-0.5)*2.0)*q; q.y*=1.6+sin(tm*3.0+rnd*7.0)*0.5; float a=smoothstep(1.0,0.82,length(q-vec2(0.0,0.0))); a*=smoothstep(0.0,0.25,length(q-vec2(1.0,0.0))-0.15); return vec4(mix(uPColor,vec3(1),0.4*q.x+0.3), a*0.92); }
  if(t==5){ float ring=smoothstep(1.0,0.9,d)*smoothstep(0.68,0.92,d); float hl=smoothstep(0.28,0.05,length(q-vec2(-0.35,0.4))); return vec4(mix(uPColor,hue(d+rnd),0.25)+hl, ring*0.75+hl*0.9+smoothstep(1.0,0.9,d)*0.08); }
  if(t==6){ float tw=max(0.0,sin(tm*3.0+rnd*30.0)); float st=max(0.0,1.0-abs(q.x*q.y)*28.0)*smoothstep(1.0,0.0,d); return vec4(uPColor, (st+smoothstep(0.35,0.0,d))*tw); }
  if(t==7){ q=rot((rnd-0.5)*0.7)*q; return vec4(mix(uPColor,vec3(1.0,0.6,0.7),rnd*0.5), heartShape(q+vec2(0,0.45))*0.9); }
  if(t==8){ q=rot(rnd*6.28+tm*(rnd*4.0-2.0))*q; q.y*=1.0+abs(sin(tm*4.0+rnd*8.0))*3.0; float a=step(abs(q.x),0.45)*step(abs(q.y),0.8); return vec4(hue(rnd*7.0), a); }
  if(t==9){ float fl=0.55+0.45*sin(tm*4.0+rnd*40.0); return vec4(uPColor, (smoothstep(1.0,0.0,d)*0.55+smoothstep(0.3,0.1,d))*fl); }
  if(t==10){ q=rot(tm*(rnd-0.5)*2.0)*q; return vec4(uPColor, starShape(q,5.0,0.45)); }
  if(t==11){ return vec4(mix(uPColor,hue(rnd*3.0),0.25), smoothstep(1.0,0.82,d)*(0.18+0.22*rnd)*(0.7+0.3*sin(tm+rnd*9.0))); }
  if(t==13){ return vec4(uPColor, smoothstep(1.0,0.0,d)*(0.3+0.5*abs(sin(tm+rnd*11.0)))); }
  if(t==14){ q=rot((rnd-0.5)*1.2)*q; float flap=0.35+0.65*abs(sin(tm*7.0+rnd*9.0)); vec2 w=vec2(abs(q.x)/flap,q.y); float up=smoothstep(1.0,0.85,length((w-vec2(0.5,0.25))/vec2(0.55,0.5))); float lo=smoothstep(1.0,0.85,length((w-vec2(0.38,-0.35))/vec2(0.4,0.38))); float body=step(abs(q.x),0.07)*step(abs(q.y),0.6); return vec4(mix(hue(rnd*5.0),uPColor,0.5)*(1.0-body), max(max(up,lo),body)); }
  if(t==15){ float b=smoothstep(1.0,0.92,length((q-vec2(0,0.2))/vec2(0.62,0.75))); float str=step(abs(q.x-sin(q.y*9.0+tm)*0.05),0.025)*step(q.y,-0.53)*step(-1.0,q.y); float hl=smoothstep(0.25,0.0,length(q-vec2(-0.22,0.45))); return vec4(hue(rnd*5.0)+hl*0.7, max(b*0.92,str*0.7)); }
  if(t==16){ q=rot(rnd*6.28+tm*(rnd-0.5))*q; float a=atan(q.y,q.x); a=abs(mod(a,PI/3.0)-PI/6.0); vec2 k=vec2(cos(a),sin(a))*d;
    float arm=smoothstep(0.09,0.03,abs(k.x*0.5-k.y*0.866))*step(d,1.0); float br=smoothstep(0.08,0.03,abs((k.y-0.0)-(k.x-0.55)*0.0-0.17))*step(0.4,k.x)*step(k.x,0.75); return vec4(uPColor, max(arm,br)); }
  if(t==17){ q=rot(rnd*6.28+tm*(rnd-0.5)*2.0)*q; q.x*=1.0+abs(sin(tm*2.0+rnd*9.0))*0.6; float a=atan(q.x,q.y); float rr=0.55+0.4*pow(abs(cos(a*2.5)),3.0)+0.06*cos(a*15.0); float leaf=smoothstep(rr,rr-0.08,d); float stem=step(abs(q.x),0.04)*step(q.y,-0.3)*step(-1.0,q.y);
    vec3 c=rnd<0.4?vec3(0.83,0.18,0.06):rnd<0.7?vec3(0.95,0.5,0.05):vec3(0.96,0.75,0.12); return vec4(c*(1.0-0.3*smoothstep(0.06,0.0,abs(q.x))), max(leaf,stem)); }
  if(t==18){ q=rot((rnd-0.5)*2.5+sin(tm+rnd*9.0)*0.5)*q; float w=0.34*(1.0-q.y*q.y); float body=smoothstep(w,w-0.1,abs(q.x-q.y*q.y*0.2))*step(abs(q.y),0.98); float barb=0.75+0.25*sin((q.y-abs(q.x))*34.0); float quill=smoothstep(0.05,0.01,abs(q.x-q.y*q.y*0.2))*step(abs(q.y),1.0); return vec4(mix(uPColor,vec3(1),quill*0.6), max(body*barb*0.85,quill)); }
  if(t==19){ float body=smoothstep(1.0,0.9,length(q/vec2(0.55,0.68))); float cap=step(abs(q.x),0.28)*step(0.62,abs(q.y))*step(abs(q.y),0.78); float glow=exp(-d*d*2.2)*0.55; float rib=0.85+0.15*sin(q.x*17.0); vec3 c=mix(uPColor,vec3(1.0,0.95,0.6),smoothstep(0.7,0.0,length(q-vec2(0,-0.15))))*rib; c=mix(c,vec3(0.35,0.08,0.03),cap); return vec4(c, max(max(body*0.95,cap),glow)); }
  if(t==20){ q=rot(sin(tm*1.5+rnd*9.0)*0.25)*q; float head=smoothstep(1.0,0.85,length(rot(0.4)*(q-vec2(-0.2,-0.55))/vec2(0.36,0.27))); float stem=step(abs(q.x-0.12),0.06)*step(-0.55,q.y)*step(q.y,0.75); float flag=smoothstep(0.09,0.03,abs(q.y-(0.72-(q.x-0.12)*(q.x-0.12)*2.6)))*step(0.12,q.x)*step(q.x,0.55); return vec4(mix(uPColor,hue(rnd*4.0),0.25), max(max(head,stem),flag)); }
  if(t==21){ q=rot((rnd-0.5)*0.8)*q; float m=abs(q.x)*1.15+abs(q.y)*0.85; float a=smoothstep(0.92,0.86,m); float facet=0.65+0.35*step(0.0,sin(atan(q.y,q.x)*4.0+tm*3.0+rnd*9.0)); float glint=max(0.0,1.0-abs(q.x*q.y)*50.0-d)*max(0.0,sin(tm*3.0+rnd*20.0)); return vec4(uPColor*facet+glint, max(a*0.85,glint)); }
  if(t==22){ q=rot(rnd*6.28+tm*(rnd-0.5))*q; float a=atan(q.y,q.x); float rr=0.45+0.5*pow(abs(cos(a*2.5)),0.6); float pet=smoothstep(rr,rr-0.1,d); float core=smoothstep(0.27,0.2,d); vec3 c=mix(mix(uPColor,vec3(1),0.45*(1.0-d)),vec3(1.0,0.78,0.1),core); return vec4(c, max(pet,core)); }
  if(t==23){ float tail=smoothstep(0.22,0.0,abs(q.x-sin(q.y*3.0+rnd*9.0)*0.12))*smoothstep(-1.0,0.2,-q.y)*step(q.y,0.1); float head=smoothstep(0.35,0.05,d); float fl=0.6+0.4*sin(tm*9.0+rnd*50.0); return vec4(mix(uPColor,vec3(1.0,0.95,0.7),head), max(head,tail*0.6)*fl); }
  if(t==24){ vec2 k=abs(q); float h=max(k.x*0.866+k.y*0.5,k.y); return vec4(mix(uPColor,hue(rnd*3.0),0.2), smoothstep(0.95,0.86,h)*(0.16+0.24*rnd)*(0.7+0.3*sin(tm+rnd*9.0))+smoothstep(0.07,0.0,abs(h-0.88))*0.25); }
  if(t==25){ return vec4(mix(uPColor,vec3(1.0,0.75,0.8),rnd*0.5), heartShape(q*1.15+vec2(0,0.55))*(0.22+0.28*rnd)*(0.7+0.3*sin(tm*1.5+rnd*9.0))); }
  if(t==26){ return vec4(mix(uPColor,hue(rnd*5.0),0.2), starShape(q,5.0,0.5)*(0.25+0.3*rnd)*(0.65+0.35*sin(tm*1.5+rnd*9.0))); }
  if(t==29){ float ph=fract(tm*0.35+rnd); return vec4(uPColor, smoothstep(0.09,0.0,abs(d-ph*0.9))*(1.0-ph)); }
  if(t==30){ q=rot(rnd*6.28+tm*(rnd*4.0-2.0))*q; q.y*=1.0+abs(sin(tm*3.0+rnd*8.0))*2.0; float tri=step(-0.5,q.y)*step(abs(q.x)*1.6+q.y,0.8); float sh=0.6+0.9*pow(abs(sin(tm*4.0+rnd*20.0)),6.0); return vec4(uPColor*sh, tri); }
  if(t==31){ q=rot(rnd*6.28+tm*(rnd-0.5))*q; float a=0.0; for(int i=0;i<4;i++){ vec2 k=rot(float(i)*PI*0.5)*q; a=max(a,heartShape(k*1.9+vec2(0,-0.0))); } return vec4(mix(vec3(0.16,0.66,0.2),uPColor,0.3), a); }
  if(t==32){ float flap=sin(tm*6.0+rnd*9.0)*0.35; float w=abs(q.y-(abs(q.x)*flap+0.18*sin(abs(q.x)*PI))); return vec4(uPColor, smoothstep(0.13*(1.1-abs(q.x)),0.0,w)*step(abs(q.x),1.0)); }
  if(t==33){ if(rnd<0.5) q.x=-q.x; float wag=sin(tm*5.0+rnd*9.0)*0.15; float body=smoothstep(1.0,0.88,length((q-vec2(0.15,0))/vec2(0.7,0.38))); float tail=step(-0.95,q.x)*step(q.x,-0.45)*step(abs(q.y-wag*(-q.x)),(-0.4-q.x)*0.75); float eye=smoothstep(0.1,0.07,length(q-vec2(0.55,0.08))); vec3 c=mix(hue(rnd*7.0),uPColor,0.4)*(1.0-eye); return vec4(c, max(body,tail)); }
  if(t==34){ float pulse=1.0+0.12*sin(tm*2.0+rnd*9.0); float bell=smoothstep(1.0,0.8,length((q-vec2(0,0.3))/vec2(0.55*pulse,0.5)))*step(0.2,q.y); float ten=0.0; for(int i=0;i<4;i++){ float x=(float(i)-1.5)*0.24; ten=max(ten,smoothstep(0.05,0.0,abs(q.x-x-sin(q.y*7.0+tm*3.0+float(i))*0.08))*step(q.y,0.25)*smoothstep(-1.0,-0.2,q.y)); } return vec4(uPColor+bell*0.2, max(bell*0.65,ten*0.7)); }
  if(t==35){ float a=atan(q.y,q.x)+tm*(rnd-0.5); float ray=pow(abs(cos(a*3.0)),40.0)*smoothstep(1.0,0.0,d); return vec4(uPColor, (ray+smoothstep(0.3,0.0,d))*(0.35+0.65*max(0.0,sin(tm*2.5+rnd*30.0)))); }
  return vec4(0);
}
vec3 particles(vec3 col, vec2 uv){
  int t=int(uPart.x+0.5);
  if(t==0) return col;
  vec2 q=vec2(uv.x*uRatio,uv.y);
  if(t==2){
    for(int l=0;l<3;l++){ float fl=float(l); vec2 st=vec2((q.x+q.y*0.16)*(40.0+fl*22.0), q.y*(3.0+fl)+uTime*uPart.w*(7.0+fl*2.0));
      vec2 id=floor(st); float rn=hash(id+fl*17.0); st.y+=hash(vec2(id.x,fl))*3.0; vec2 f=fract(st);
      if(hash(floor(st)+fl)<uPart.y) col=mix(col,uPColor, smoothstep(0.12*uPart.z,0.0,abs(f.x-0.5))*smoothstep(0.0,0.5,f.y)*smoothstep(1.0,0.6,f.y)*(0.55-fl*0.1)); }
    return col; }
  if(t==12){
    for(int i=0;i<5;i++){ float fi=float(i); float cyc=uTime*0.55*max(uPart.w,0.3)+fi*0.37; float k=floor(cyc); float f=fract(cyc);
      vec2 cen=vec2((0.12+0.76*hash(vec2(k,fi)))*uRatio, 0.45+0.45*hash(vec2(fi,k+3.0))); vec2 d=q-cen; d.y+=f*f*0.12;
      float a=atan(d.y,d.x); float ray=floor((a+PI)/(2.0*PI)*36.0); float rad=(0.22+0.12*hash(vec2(k,fi+9.0)))*uPart.z*(1.0-pow(1.0-f,3.0))*(0.7+0.3*hash(vec2(ray,k)));
      float ang=(ray+0.5)/36.0*2.0*PI-PI; vec2 pt=vec2(cos(ang),sin(ang))*rad;
      float dot_=smoothstep(0.012,0.0,length(d-pt))+smoothstep(0.006,0.0,length(d-pt*0.82))*0.6;
      col+=hue(hash(vec2(k+fi,2.0)))*dot_*(1.0-f)*1.8*step(f,0.99); }
    return col; }
  if(t==28){
    for(int i=0;i<6;i++){ float fi=float(i); float cyc=uTime*max(uPart.w,0.2)*0.8+fi*0.29; float k=floor(cyc), f=fract(cyc);
      if(hash(vec2(k,fi))>=uPart.y) continue;
      vec2 a=vec2((0.25+0.95*hash(vec2(fi,k)))*uRatio, 1.05-0.4*hash(vec2(k+2.0,fi))); vec2 dir=normalize(vec2(-1.0,-0.55));
      vec2 head=a+dir*f*1.3; vec2 rel=q-head; float along=-dot(rel,dir); float across=abs(dot(rel,vec2(-dir.y,dir.x)));
      float tail=smoothstep(0.006*uPart.z,0.0,across)*step(0.0,along)*smoothstep(0.3*uPart.z,0.0,along);
      col+=uPColor*(tail+smoothstep(0.014*uPart.z,0.0,length(rel)))*sin(PI*f); }
    return col; }
  float base=(t==5||t==15||t==11||t==19||t==24||t==25||t==26||t==34)?5.0:(t==6||t==13||t==23||t==35)?11.0:(t==29||t==33)?6.0:8.0;
  for(int l=0;l<3;l++){
    float fl=float(l);
    float sc=(base+fl*base*0.55)/max(uPart.z,0.2);
    vec2 st=q*sc;
    st.y+=uTime*uPart.w*(1.0+fl*0.25)*1.3;
    st.x+=sin(uTime*0.6+fl*2.0+uv.y*3.0)*0.4+fl*3.7;
    vec2 id=floor(st); vec2 f=fract(st)-0.5;
    float rn=hash(id+fl*31.7);
    if(hash(id*1.7+fl*5.3)>=uPart.y) continue;
    vec2 off=(vec2(hash(id+2.1),hash(id+4.3))-0.5)*0.36;
    off.x+=sin(uTime*(0.8+rn)+rn*20.0)*0.08;
    if(t==9){ off+=vec2(sin(uTime*1.3+rn*40.0),cos(uTime*1.1+rn*23.0))*0.1; }
    float rad=(t==1)?0.07+0.12*hash(id+8.0):(t==9)?0.2:(t==13)?0.08+0.08*rn:0.2+0.12*hash(id+8.0);
    vec4 s=sprite(t,(f-off)/rad,rn,uTime);
    col=mix(col,s.rgb,clamp(s.a,0.0,1.0)*(1.0-fl*0.12));
  }
  return col;
}
vec3 lights(vec3 col, vec2 uv){
  int t=int(uLight+0.5);
  if(t==0) return col;
  vec2 c=uv-0.5; vec2 q=vec2(uv.x*uRatio,uv.y);
  if(t==1){ float a=fbm(q*1.6+vec2(uTime*0.25,0.0)); float k=smoothstep(0.42,0.8,a)*smoothstep(0.1,0.7,length(c)); return 1.0-(1.0-col)*(1.0-uLColor*k*0.9); }
  if(t==2){ vec2 d=vec2(uv.x*uRatio,uv.y)-vec2(uRatio*0.85,1.1); float a=atan(d.y,d.x); float ray=noise(vec2(a*14.0,uTime*0.4))*noise(vec2(a*31.0,uTime*0.7+4.0)); float fall=exp(-length(d)*1.1); return col+uLColor*(ray*1.6*fall+fall*fall*0.55); }
  if(t==3){ float e=max(abs(c.x),abs(c.y))*2.0; float n=fbm(q*14.0)*0.6+fbm(q*47.0)*0.4; float k=smoothstep(0.62,1.12,e+(n-0.45)*0.75); return mix(col,uLColor*(0.82+n*0.35),k*0.9); }
  if(t==4){ float fr=floor(uTime*16.0); float line=0.0; for(int i=0;i<3;i++){ float x=hash(vec2(fr,float(i))); line+=smoothstep(0.0018,0.0,abs(uv.x-x))*step(0.45,hash(vec2(fr,float(i)+7.0))); } float spot=smoothstep(0.016,0.004,length(q-vec2(hash(vec2(fr,3.0))*uRatio,hash(vec2(fr,4.0)))))*step(0.5,hash(vec2(fr,5.0))); return col*(0.93+0.07*hash(vec2(fr,1.0)))+line*0.35-spot*0.7; }
  if(t==5){ col*=0.88+0.12*sin(uv.y*900.0); float band=smoothstep(0.04,0.0,abs(uv.y-fract(-uTime*0.23))); return col+band*0.12+(hash(floor(q*220.0)+floor(uTime*30.0))-0.5)*0.08; }
  if(t==6){ float d=length(q-vec2(uRatio*0.5,-0.25)); float band=(d-0.85)/0.22; float m=smoothstep(0.0,0.2,band)*smoothstep(1.0,0.8,band); return 1.0-(1.0-col)*(1.0-hue(0.8-band*0.8)*m*0.45*smoothstep(0.2,0.7,uv.y)); }
  if(t==7){ float w=fbm(vec2(q.x*2.2+uTime*0.15,uTime*0.1)); float y=0.72+(w-0.45)*0.5; float k=exp(-pow((uv.y-y)*7.0,2.0))*(0.6+0.4*noise(vec2(q.x*26.0,uTime))); return 1.0-(1.0-col)*(1.0-mix(uLColor,vec3(0.5,0.2,0.9),uv.x)*k*0.8); }
  if(t==8){ float m=0.035; if(uv.x*uRatio<m||(1.0-uv.x)*uRatio<m||uv.y<m||1.0-uv.y<m) return uLColor; return col; }
  if(t==9){ float bar=0.11; return (uv.y<bar||uv.y>1.0-bar)?vec3(0):col; }
  if(t==10){ float a=fbm(q*5.0+uTime*0.6), b=fbm(q*9.0-uTime*0.8); float k=abs(a-b); return col+uLColor*smoothstep(0.08,0.0,k)*0.28*smoothstep(0.9,0.0,uv.y); }
  if(t==12){ float n=fbm(q*2.5+vec2(uTime*0.12,0)); return mix(col,uLColor,smoothstep(0.2,0.9,n)*(1.0-uv.y*0.7)*0.7); }
  if(t==13){ vec2 d=vec2(min(uv.x,1.0-uv.x)*uRatio,min(uv.y,1.0-uv.y)); float e=abs(min(d.x,d.y)-0.04); vec3 n=mix(uLColor,hue(uTime*0.1+uv.x*0.5),0.4); return col+n*(smoothstep(0.008,0.0,e)+exp(-e*55.0)*0.55)*(0.85+0.15*sin(uTime*5.0)); }
  if(t==14){ float x=q.x*9.0; float i=floor(x); float y=0.94-0.035*sin(fract(x)*PI); float wire=smoothstep(0.004,0.0,abs(uv.y-y)); vec2 d=vec2((fract(x)-0.5)/9.0, uv.y-(0.94-0.055)); float l=length(d); vec3 bc=hue(hash(vec2(i,1.0))); float tw=0.6+0.4*sin(uTime*3.0+i*2.1); col=mix(col,vec3(0.05,0.1,0.05),wire); col+=bc*exp(-l*38.0)*0.6*tw; return mix(col,bc+0.35,smoothstep(0.017,0.012,l)); }
  if(t==15){ vec2 sun=vec2(0.18+0.05*sin(uTime*0.4),0.82); vec2 d=(uv-sun)*vec2(uRatio,1.0); col+=uLColor*(exp(-length(d)*7.0)*0.9+exp(-abs(d.y)*90.0)*exp(-abs(d.x)*3.0)*0.5);
    for(int i=1;i<5;i++){ vec2 p2=sun+(vec2(0.5)-sun)*float(i)*0.55; float l=length((uv-p2)*vec2(uRatio,1.0)); float r=0.03+0.02*float(i); col+=mix(uLColor,hue(float(i)*0.21),0.5)*smoothstep(r,r*0.8,l)*0.13; } return col; }
  if(t==16){ float k=floor(uTime*2.3); float f=fract(uTime*2.3); float on=step(0.55,hash(vec2(k,1.0))); float flash=on*exp(-f*7.0);
    float x=(0.15+0.7*hash(vec2(k,2.0)))*uRatio+(noise(vec2(uv.y*9.0,k))-0.5)*0.22+(noise(vec2(uv.y*31.0,k+5.0))-0.5)*0.07; float bolt=smoothstep(0.008,0.0,abs(q.x-x))+exp(-abs(q.x-x)*40.0)*0.35;
    return col+uLColor*(flash*0.45+bolt*flash*step(0.3,uv.y)*2.0); }
  if(t==17){ vec2 d=q-vec2(uRatio*0.5,1.15); float a=atan(d.x,-d.y); vec3 add=vec3(0); for(int i=0;i<6;i++){ float fi=float(i); float b=sin(uTime*(0.6+fi*0.17)+fi*2.3)*1.1; add+=hue(fi*0.17+uTime*0.05)*smoothstep(0.09,0.0,abs(a-b)); } return col+add*0.42*smoothstep(1.7,0.2,length(d)); }
  if(t==18){ vec3 add=vec3(0); for(int i=0;i<2;i++){ float s=i==0?-1.0:1.0; vec2 o=vec2(uRatio*(0.5+s*0.42),1.1); vec2 d=q-o; float a=atan(d.x,-d.y); float aim=-s*(0.45+0.25*sin(uTime*0.9+float(i)*2.0)); add+=uLColor*smoothstep(0.24,0.02,abs(a-aim))*smoothstep(1.8,0.1,length(d)); } return col*0.82+add*0.6; }
  if(t==19){ float n=fbm(q*2.4+vec2(uTime*0.05,0)); float m=fbm(q*4.3-vec2(0,uTime*0.04)+7.0); vec3 neb=mix(uLColor,vec3(0.2,0.5,1.0),m)*smoothstep(0.38,0.85,n); float st=step(0.985,hash(floor(q*170.0)))*(0.5+0.5*sin(uTime*3.0+hash(floor(q*170.0)+3.0)*30.0)); return 1.0-(1.0-col)*(1.0-(neb*0.75+st)*smoothstep(0.05,0.55,length(c))); }
  if(t==20){ vec2 w=vec2(sin(uTime*0.7+uv.y*4.0),cos(uTime*0.5+uv.x*5.0))*0.05; float n=fbm((q+w)*6.5); float light=smoothstep(0.42,0.66,n); return col*mix(vec3(0.72,0.76,0.72),vec3(1.0)+uLColor*0.2,light); }
  if(t==21){ float x=uv.x*0.8+uv.y*0.45-0.35-0.2*sin(uTime*0.35); float band=exp(-x*x*38.0)+exp(-pow(x-0.55,2.0)*90.0)*0.6; return 1.0-(1.0-col)*(1.0-hue(x*2.4+0.2)*band*0.55); }
  if(t==22){ float n=fbm(vec2(q.x*2.6,q.y*2.2-uTime*0.35)+fbm(q*3.0+uTime*0.1)); float k=smoothstep(0.36,0.75,n)*smoothstep(0.75,0.0,uv.y); return mix(col,uLColor,k*0.85); }
  if(t==23){ float n=fbm(vec2(q.x*6.0,q.y*3.4-uTime*2.2)); float h=smoothstep(0.42,0.0,uv.y+(0.55-n)*0.55); vec3 fire=mix(uLColor,vec3(1.0,0.92,0.4),smoothstep(0.45,1.0,h)); return 1.0-(1.0-col)*(1.0-fire*h); }
  if(t==24){ for(int i=0;i<3;i++){ float fi=float(i); float y=0.2-fi*0.055+sin(q.x*(5.0+fi*2.0)+uTime*(1.2+fi*0.5)+fi*2.0)*0.022; float k=smoothstep(y+0.004,y-0.004,uv.y); vec3 w=uLColor*(0.65+fi*0.2); col=mix(col,w,k*0.6); col+=smoothstep(0.006,0.0,abs(uv.y-y))*0.45; } return col; }
  if(t==25){ float edge=min(uv.y,1.0-uv.y); if(edge<0.1){ float hole=step(abs(fract(q.x*11.0-uTime*0.8)-0.5),0.22)*step(0.028,edge)*step(edge,0.072); return mix(vec3(0.03),vec3(0.85,0.82,0.75),hole); } return col; }
  if(t==26){ vec2 e=vec2(min(uv.x,1.0-uv.x)*uRatio,min(uv.y,1.0-uv.y)); float corner=step(abs(min(e.x,e.y)-0.05),0.004)*step(max(e.x,e.y),0.17)*step(0.046,min(e.x,e.y)); float rec=smoothstep(0.022,0.018,length(q-vec2(0.11,0.89)))*step(0.5,fract(uTime*0.8)); float cross_=(step(abs(c.y),0.0025)*step(abs(c.x*uRatio),0.045)+step(abs(c.x*uRatio),0.0025)*step(abs(c.y),0.045)); col=mix(col,vec3(1),clamp(corner+cross_*0.7,0.0,1.0)); return mix(col,vec3(1.0,0.12,0.1),rec); }
  if(t==27){ vec2 e=vec2(min(uv.x,1.0-uv.x)*uRatio,min(uv.y,1.0-uv.y)); float m=min(e.x,e.y); float l1=step(abs(m-0.028),0.004), l2=step(abs(m-0.05),0.0018); float orn=smoothstep(0.012,0.008,abs(length(e-vec2(0.075))-0.035))*step(max(e.x,e.y),0.12); return mix(col,uLColor,clamp(l1+l2+orn,0.0,1.0)); }
  if(t==28){ vec2 e=vec2(min(uv.x,1.0-uv.x)*uRatio,min(uv.y,1.0-uv.y)); float m=min(e.x,e.y)+(fbm(q*11.0)-0.5)*0.055; if(m<0.034) return uLColor*(0.92+0.08*noise(q*120.0)); return col*(0.75+0.25*smoothstep(0.034,0.07,m)); }
  if(t==29){ vec2 e=abs(c)*vec2(uRatio,1.0); vec2 b=vec2(uRatio,1.0)*0.5-0.045; float r=0.09; float d=length(max(e-(b-r),0.0))-r; return mix(col,uLColor,smoothstep(0.0,0.006,d)); }
  if(t==30){ float y=0.5+0.22*sin(uTime*0.45); float l=exp(-abs(uv.y-y)*120.0)*(0.5+0.5*noise(vec2(q.x*3.0-uTime,1.0)))+exp(-abs(uv.y-y)*16.0)*0.18; float y2=0.78-0.15*sin(uTime*0.3); l+=exp(-abs(uv.y-y2)*170.0)*0.5*smoothstep(0.7,0.0,abs(c.x+0.2)); return col+uLColor*l; }
  if(t==31){ float d=length(q-vec2(uRatio*0.5,0.5)); float ring=exp(-pow((d-0.47-0.02*sin(uTime*1.7))*16.0,2.0)); float a=atan(c.y,c.x); return col+mix(uLColor,hue(a/6.283+uTime*0.08),0.35)*ring*(0.55+0.25*noise(vec2(a*7.0,uTime))); }
  if(t==32){ float k=clamp(uv.x*0.6+uv.y*0.4+0.18*sin(uTime*0.6),0.0,1.0); vec3 g=mix(uLColor,uPColor,k); return mix(col,1.0-(1.0-col)*(1.0-g),0.45); }
  if(t==33){ float hz=0.34; if(uv.y<hz){ float depth=0.12/(hz-uv.y+0.015); float x=(uv.x-0.5)*uRatio*depth; float gx=smoothstep(0.06,0.0,abs(fract(x*2.0)-0.5)-0.44); float gy=smoothstep(0.1,0.0,abs(fract(depth*2.0+uTime*1.3)-0.5)-0.4); float g=max(gx,gy)*smoothstep(0.0,0.06,hz-uv.y); col=mix(col,vec3(0.06,0.0,0.12),0.6*smoothstep(0.0,0.1,hz-uv.y)); return col+uLColor*g; } return col+uLColor*exp(-abs(uv.y-hz)*60.0)*0.7; }
  if(t==34){ float beat=pow(max(0.0,sin(uTime*PI*2.0)),10.0); return col+uLColor*beat*(0.15+0.55*smoothstep(0.25,0.75,length(c))); }
  return col;
}
// drops of water on the lens: each one shows a small flipped picture of what is behind it
vec3 drops(vec2 uv, vec3 col){
  for(int l=0;l<2;l++){ float sc=l==0?6.0:13.0; vec2 st=vec2(uv.x*uRatio,uv.y)*sc; st.y+=floor(uTime*0.0); vec2 id=floor(st), f=fract(st)-0.5;
    if(hash(id+float(l)*9.0)>0.4) continue;
    vec2 off=(vec2(hash(id+1.0),hash(id+2.0))-0.5)*0.4; off.y-=fract(uTime*0.06+hash(id+3.0))*0.25-0.12; float r=0.1+0.2*hash(id+4.0); vec2 d=(f-off)/vec2(r,r*1.2); float m=length(d);
    if(m<1.0){ vec2 ref=uv-d*r*1.7/sc/vec2(uRatio,1.0); vec3 w=texture2D(uA,ref).rgb; w*=0.8+0.35*smoothstep(1.0,-0.6,d.y*-1.0); w+=smoothstep(0.3,0.0,length(d-vec2(-0.35,0.4)))*0.8; col=mix(col,w,smoothstep(1.0,0.8,m)); } }
  return col;
}
vec2 warp(int m, vec2 uv){
  vec2 c=uv-0.5; vec2 q=c*vec2(uRatio,1.0); float r=length(q);
  if(m==8){ float a=atan(q.y,q.x)+uTime*0.12; float seg=PI/3.0; a=abs(mod(a,seg*2.0)-seg); uv=vec2(cos(a),sin(a))*r/vec2(uRatio,1.0)+0.5; }
  else if(m==9) uv.x=uv.x>0.5?1.0-uv.x:uv.x;
  else if(m==10) uv=0.5-abs(c);
  else if(m==11) uv=(floor(q*90.0)+0.5)/90.0/vec2(uRatio,1.0)+0.5;
  else if(m==19){ float t=floor(uTime*9.0); float row=floor(uv.y*18.0); uv.x+=(hash(vec2(row,t))-0.5)*0.09*step(0.82,hash(vec2(t,row))); }
  else if(m==20){ if(uv.y<0.32){ float d=0.32-uv.y; uv=vec2(uv.x+sin(d*140.0-uTime*4.0)*d*0.045, 0.32+d+sin(uv.x*30.0+uTime*3.0)*d*0.03); } }
  else if(m==23) uv=c/(1.04+0.045*pow(max(0.0,sin(uTime*PI*1.6)),6.0))+0.5;
  else if(m==24) uv=c/1.06+0.5+vec2(noise(vec2(uTime*13.0,1.0))-0.5,noise(vec2(uTime*15.0,7.0))-0.5)*0.022;
  else if(m==31) uv+=vec2(sin(uv.y*9.0+uTime*1.8),cos(uv.x*9.0+uTime*1.5))*0.009;
  else if(m==34){ float k=0.38; uv=c*(1.0+k*dot(c,c)*2.0)/(1.0+k*0.5)+0.5; }
  else if(m==36){ vec2 g=q*16.0, i=floor(g), f=fract(g); float best=8.0; vec2 cell=vec2(0); for(int y=-1;y<=1;y++) for(int x=-1;x<=1;x++){ vec2 o=vec2(float(x),float(y)); vec2 pt=o+vec2(hash(i+o),hash(i+o+17.0)); float d=length(pt-f); if(d<best){best=d;cell=i+pt;} } uv=cell/16.0/vec2(uRatio,1.0)+0.5; }
  else if(m==38){ uv=c*(1.0+dot(c,c)*0.22)+0.5; }
  return uv;
}
float lumaAt(vec2 p){ return dot(texture2D(uA,p).rgb,vec3(0.299,0.587,0.114)); }
float edgeAt(vec2 p){ vec2 e=vec2(0.0022/uRatio,0.0022); float gx=lumaAt(p+vec2(e.x,0))-lumaAt(p-vec2(e.x,0)); float gy=lumaAt(p+vec2(0,e.y))-lumaAt(p-vec2(0,e.y)); return length(vec2(gx,gy)); }
vec3 ring8(vec2 p, float rad){ vec3 s=vec3(0); for(int i=0;i<8;i++){ float a=float(i)*PI*0.25; s+=texture2D(uA,p+vec2(cos(a)/uRatio,sin(a))*rad).rgb; } return s/8.0; }
vec3 style(int m, vec2 uv, vec3 col){
  float lum=dot(col,vec3(0.299,0.587,0.114)); vec2 q=vec2(uv.x*uRatio,uv.y);
  if(m==12){ vec2 g=rot(0.5)*q*95.0; float d=length(fract(g)-0.5); return mix(vec3(0.07), col*1.25+0.05, smoothstep(0.08,-0.08,d-sqrt(lum)*0.7)); }
  if(m==13){ vec3 p=floor(col*5.0+0.5)/5.0; return p*(1.0-smoothstep(0.12,0.3,edgeAt(uv))*0.9); }
  if(m==14){ float e=edgeAt(uv); float hatch=noise(vec2((q.x+q.y)*420.0,(q.x-q.y)*30.0)); return vec3(clamp(1.0-e*3.2-(1.0-lum)*hatch*0.55,0.0,1.0)); }
  if(m==15){ float e=smoothstep(0.05,0.3,edgeAt(uv)); return col*0.22+mix(uPColor,uLColor,uv.x)*e*1.5; }
  if(m==16){ float t=clamp(lum*1.15,0.0,1.0); vec3 a=mix(vec3(0.05,0.0,0.35),vec3(0.8,0.0,0.6),smoothstep(0.0,0.4,t)); a=mix(a,vec3(1.0,0.45,0.0),smoothstep(0.35,0.7,t)); return mix(a,vec3(1.0,1.0,0.6),smoothstep(0.65,1.0,t)); }
  if(m==17){ float g=lum*1.5+0.08+(hash(floor(q*380.0)+fract(uTime)*91.0)-0.5)*0.18; return vec3(0.12,1.0,0.25)*g*(0.85+0.15*sin(uv.y*700.0))*smoothstep(0.9,0.35,length((uv-0.5)*vec2(uRatio,1.0))); }
  if(m==18) return floor(col*4.0+0.5)/4.0;
  if(m==21){ float k=smoothstep(0.1,0.34,abs(uv.y-0.5)); return mix(col,ring8(uv,0.008*k)*0.5+ring8(uv,0.017*k)*0.5,k)*1.04; }
  if(m==22){ vec3 b=ring8(uv,0.012)*0.55+ring8(uv,0.028)*0.45; return 1.0-(1.0-col)*(1.0-b*b*0.75); }
  if(m==25){ vec3 s=col; vec2 c=uv-0.5; for(int i=1;i<9;i++) s+=texture2D(uA,uv-c*float(i)*0.011*smoothstep(0.1,0.55,length(c))).rgb; return s/9.0; }
  if(m==26){ vec3 h=uPColor*(lum*1.25+edgeAt(uv)*1.8); return h*(0.72+0.28*sin(uv.y*420.0-uTime*8.0))*(0.93+0.07*sin(uTime*31.0)); }
  if(m==27){ vec2 e=vec2(0.0025/uRatio,0.0025); return vec3(0.5+(lumaAt(uv+e)-lumaAt(uv-e))*2.2)*mix(vec3(1),col+0.45,0.3); }
  if(m==28){ float a=step(0.5,fract((q.x+q.y)*150.0)), b=step(0.5,fract((q.x-q.y)*150.0)); float ink=(lum<0.65?a*0.45:0.0)+(lum<0.38?b*0.45:0.0); return mix(vec3(0.95,0.92,0.84),col,0.35)*(1.0-ink)*(1.0-edgeAt(uv)*1.3); }
  if(m==29) return mix(uLColor,uPColor,smoothstep(0.15,0.85,lum))*0.55+col*0.55-0.04;
  if(m==30){ vec2 o=vec2(0.028,0.012); vec3 a=texture2D(uA,uv+o).rgb, b=texture2D(uA,uv-o).rgb; return mix(col,max(col,vec3(a.r,col.g*0.6,b.b)),0.65); }
  if(m==32){ vec2 o=vec2(0.022,0.0); return col*0.6+texture2D(uA,uv+o).rgb*0.2+texture2D(uA,uv-o).rgb*0.2; }
  if(m==33){ float n1=noise(q*140.0), n2=noise(q*140.0+9.0); vec3 p=texture2D(uA,uv+(vec2(n1,n2)-0.5)*0.016).rgb; return floor(p*9.0+0.5)/9.0*(0.95+0.1*noise(q*60.0)); }
  if(m==35){ vec3 p=ring8(uv,0.004); p=floor(p*6.0+0.5)/6.0; float l=dot(p,vec3(0.333)); return clamp(mix(vec3(l),p,1.6),0.0,1.0)*(1.0-smoothstep(0.1,0.25,edgeAt(uv))); }
  if(m==36){ return col*1.12; }
  if(m==37){ return mix(vec3(1.0),col,smoothstep(0.02,0.2,edgeAt(uv))*0.85+0.15); }
  if(m==38){ return col*(0.82+0.18*sin(uv.y*560.0))*vec3(1.04,1.0,1.06)*smoothstep(0.75,0.45,max(abs(uv.x-0.5),abs(uv.y-0.5))*1.35); }
  if(m==39) return 1.0-col;
  if(m==40) return mix(col,1.0-col,step(0.62,lum));
  return col;
}
void main(){
  vec2 uv=vUv;
  if(int(uLight+0.5)==10) uv.x+=sin(uv.y*70.0+uTime*5.0)*0.0018*uStrength;
  if(int(uLight+0.5)==5) uv.x+=(noise(vec2(uv.y*40.0,uTime*9.0))-0.5)*0.006*uStrength;
  vec3 src=texture2D(uA,uv).rgb;
  int m=int(uMode+0.5);
  if(m>=8) uv=warp(m,uv);
  vec3 col=texture2D(uA,uv).rgb;
  if(int(uLight+0.5)==5){ col.r=texture2D(uA,uv+vec2(0.004,0)).r; col.b=texture2D(uA,uv-vec2(0.004,0)).b; }
  float lum=dot(col,vec3(0.299,0.587,0.114));
  if(m==1) col=vec3(lum);
  else if(m==2) col=vec3(lum)*vec3(1.15,0.98,0.76)+vec3(0.03,0.01,0.0);
  else if(m==3) col=mix(col, col*mix(vec3(0.7,1.05,1.15),vec3(1.2,1.0,0.78),smoothstep(0.2,0.75,lum)), 0.85);
  else if(m==4) col=mix(uLColor*0.18, mix(uPColor,vec3(1.0),0.35), smoothstep(0.05,0.95,lum));
  else if(m==5){ col=vec3(lum); col=mix(col,src,smoothstep(0.12,0.35,src.r-max(src.g,src.b))); }
  else if(m==6) col=mix(col, smoothstep(vec3(0.0),vec3(1.0),col), 0.7)*vec3(1.03,1.0,0.96)+vec3(0.0,0.01,0.03);
  else if(m==7){ vec2 px=vec2(0.004/uRatio,0.004); vec3 blur=(texture2D(uA,uv+px).rgb+texture2D(uA,uv-px).rgb+texture2D(uA,uv+vec2(px.x,-px.y)).rgb+texture2D(uA,uv+vec2(-px.x,px.y)).rgb)*0.25; col=1.0-(1.0-col)*(1.0-blur*blur*0.55); }
  if(m>=8) col=style(m,uv,col);
  col+=uGrade1.x;
  col=(col-0.5)*uGrade1.y+0.5;
  float l2=dot(col,vec3(0.299,0.587,0.114));
  col=mix(vec3(l2),col,uGrade1.z);
  col+=vec3(0.12,0.02,-0.12)*uGrade1.w;
  col+=vec3(0.06,-0.08,0.06)*uGrade2.x;
  col=mix(col,col*0.85+0.11,uGrade2.w);
  vec2 cc=vUv-0.5;
  col*=1.0-uGrade2.y*smoothstep(0.25,0.75,length(cc));
  if(uGrade2.z>0.0) col+=(hash(floor(vUv*vec2(uRatio,1.0)*720.0)+fract(uTime)*71.0)-0.5)*uGrade2.z;
  col=clamp(col,0.0,1.0);
  if(int(uLight+0.5)==35) col=drops(uv,col);
  col=lights(col,vUv);
  col=particles(col,vUv);
  gl_FragColor=vec4(mix(src,clamp(col,0.0,1.0),uStrength),1.0);
}
