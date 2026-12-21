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
  float base=(t==5||t==15||t==11)?5.0:(t==6||t==13)?11.0:8.0;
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
  return col;
}
void main(){
  vec2 uv=vUv;
  if(int(uLight+0.5)==10) uv.x+=sin(uv.y*70.0+uTime*5.0)*0.0018*uStrength;
  if(int(uLight+0.5)==5) uv.x+=(noise(vec2(uv.y*40.0,uTime*9.0))-0.5)*0.006*uStrength;
  vec3 src=texture2D(uA,uv).rgb;
  vec3 col=src;
  if(int(uLight+0.5)==5){ col.r=texture2D(uA,uv+vec2(0.004,0)).r; col.b=texture2D(uA,uv-vec2(0.004,0)).b; }
  int m=int(uMode+0.5);
  float lum=dot(col,vec3(0.299,0.587,0.114));
  if(m==1) col=vec3(lum);
  else if(m==2) col=vec3(lum)*vec3(1.15,0.98,0.76)+vec3(0.03,0.01,0.0);
  else if(m==3) col=mix(col, col*mix(vec3(0.7,1.05,1.15),vec3(1.2,1.0,0.78),smoothstep(0.2,0.75,lum)), 0.85);
  else if(m==4) col=mix(uLColor*0.18, mix(uPColor,vec3(1.0),0.35), smoothstep(0.05,0.95,lum));
  else if(m==5){ col=vec3(lum); col=mix(col,src,smoothstep(0.12,0.35,src.r-max(src.g,src.b))); }
  else if(m==6) col=mix(col, smoothstep(vec3(0.0),vec3(1.0),col), 0.7)*vec3(1.03,1.0,0.96)+vec3(0.0,0.01,0.03);
  else if(m==7){ vec2 px=vec2(0.004/uRatio,0.004); vec3 blur=(texture2D(uA,uv+px).rgb+texture2D(uA,uv-px).rgb+texture2D(uA,uv+vec2(px.x,-px.y)).rgb+texture2D(uA,uv+vec2(-px.x,px.y)).rgb)*0.25; col=1.0-(1.0-col)*(1.0-blur*blur*0.55); }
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
  col=lights(col,vUv);
  col=particles(col,vUv);
  gl_FragColor=vec4(mix(src,clamp(col,0.0,1.0),uStrength),1.0);
}
