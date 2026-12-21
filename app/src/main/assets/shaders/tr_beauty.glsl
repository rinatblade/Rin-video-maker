// uParams: x = mode
vec4 mixAB(vec2 a, vec2 b, float k){ return mix(A(a),B(b),k); }
vec4 transition(vec2 uv){
  int m=int(uParams.x+0.5);
  float p=uProgress, e=p*p*(3.0-2.0*p), peak=sin(PI*p);
  vec2 c=uv-0.5; vec2 q=c*vec2(uRatio,1.0); float r=length(q);
  if(m==0 || m==1){ vec4 s=vec4(0); float amt=peak*(m==0?0.35:0.7);
    for(int i=0;i<16;i++){ float f=(float(i)+hash(uv)) /16.0; vec2 cc=m==1?vec2(mix(0.25,0.75,e)-0.5,0.0):vec2(0); vec2 u=uv-(c-cc)*amt*f; s+=mixAB(u,u,e); }
    return s/16.0; }
  if(m==2){ vec2 o=(r>0.0?q/r:vec2(0))*sin(r*38.0-p*24.0)*0.035*peak/vec2(uRatio,1.0); return mixAB(uv+o,uv+o,e); }
  if(m==3){ float a=peak*7.0*max(0.0,0.8-r); float s=sin(a), co=cos(a); vec2 u=mat2(co,s,-s,co)*q/vec2(uRatio,1.0)+0.5; return mixAB(u,u,e); }
  if(m==4){ float sz=peak*0.07+0.0005; vec2 g=vec2(sz/uRatio,sz); vec2 u=(floor(uv/g)+0.5)*g; return mixAB(u,u,e); }
  if(m==5){ float row=floor(uv.y*24.0); float t=floor(p*18.0); float sh=(hash(vec2(row,t))-0.5)*0.35*peak*step(0.55,hash(vec2(row*3.0,t)));
    vec2 u=uv+vec2(sh,0); float k=step(hash(vec2(floor(uv.y*9.0),t)),e);
    vec4 col=mixAB(u,u,k); col.r=mixAB(u+vec2(0.02*peak,0),u+vec2(0.02*peak,0),k).r; col.b=mixAB(u-vec2(0.02*peak,0),u-vec2(0.02*peak,0),k).b; return col; }
  if(m==6){ vec2 o=vec2(0.07*peak,0); return vec4(mixAB(uv+o,uv+o,e).r, mixAB(uv,uv,e).g, mixAB(uv-o,uv-o,e).b, 1.0); }
  if(m==7){ float a=atan(q.y,q.x); float seg=PI/4.0; a=abs(mod(a+p*PI,seg*2.0)-seg); vec2 u=vec2(cos(a),sin(a))*r/vec2(uRatio,1.0)+0.5; u=mix(uv,u,peak); return mixAB(u,u,e); }
  if(m==8){ float n=fbm(q*5.0); float t=p*1.3-0.15; if(n<t-0.08) return B(uv); if(n<t){ float k=(t-n)/0.08; return vec4(mix(vec3(1.0,0.9,0.4),vec3(0.8,0.15,0.0),k),1); } vec4 col=A(uv); col.rgb*=smoothstep(t,t+0.12,n)*0.7+0.3; return col; }
  if(m==9){ vec4 col=mixAB(uv,uv,e); float n=fbm(q*3.0+vec2(p*2.0,0)); vec3 burn=vec3(1.3,0.55,0.15)*smoothstep(0.35,0.75,n); return vec4(col.rgb+burn*peak*1.6,1); }
  if(m==10){ vec4 col=mixAB(uv,uv,e); float x=uv.x-mix(-0.3,1.3,p); float leak=exp(-x*x*10.0); return vec4(col.rgb+mix(uC1,uC2,uv.y)*leak*peak*1.3,1); }
  if(m==11){ vec4 col=p<0.5?A(uv):B(uv); float f=pow(peak,4.0); return vec4(mix(col.rgb*(1.0+f),vec3(1),f),1); }
  if(m==12){ vec4 a=A(uv), b=B(uv); float l=dot(a.rgb,vec3(0.3,0.59,0.11)); float k=smoothstep(l-0.15,l+0.15,p*1.3-0.15); return mix(a,b,k); }
  if(m==13 || m==14){ vec2 d=m==13?vec2(1,0):vec2(0,1); float off=e; vec4 s=vec4(0);
    for(int i=0;i<14;i++){ vec2 u=uv+d*(off+(float(i)/14.0-0.5)*0.3*peak); vec2 w=fract(u*0.5)*2.0; w=1.0-abs(w-1.0); float k=step(1.0, m==13?u.x:u.y); s+= k>0.5?B(fract(u)):A(u); }
    return s/14.0; }
  if(m==15){ float k=1.0-peak*0.75*smoothstep(0.8,0.0,r); vec2 u=c*k+0.5; return mixAB(u,u,smoothstep(0.3,0.7,p)); }
  if(m==16){ vec2 o=vec2(sin(uv.y*18.0+p*9.0), cos(uv.x*18.0+p*9.0))*0.025*peak; vec4 col=(mixAB(uv+o,uv-o,e)+mixAB(uv-o,uv+o,e))*0.5; return vec4(col.rgb*(1.0+0.3*peak),1); }
  if(m==17){ float sz=0.09*peak+0.001; vec2 g=q/sz; vec2 s=vec2(1.0,1.732); vec2 a=mod(g,s)-s*0.5, b=mod(g-s*0.5,s)-s*0.5; vec2 h=dot(a,a)<dot(b,b)?a:b; vec2 u=(g-h)*sz/vec2(uRatio,1.0)+0.5; return mixAB(u,u,e); }
  if(m==18){ float w=r-p*1.4; float ring=exp(-w*w*90.0); vec2 o=(r>0.0?q/r:vec2(0))*ring*0.08/vec2(uRatio,1.0); return w<0.0?B(uv+o*(1.0-p)):A(uv+o); }
  if(m==19){ vec4 col=mixAB(uv,uv,e); vec3 add=vec3(0);
    for(int i=0;i<18;i++){ float f=float(i); vec2 pos=vec2(hash(vec2(f,1.0))-0.5,hash(vec2(f,2.0))-0.5)*vec2(uRatio,1.0); pos.y+=(p-0.5)*0.3; float rr=0.06+0.12*hash(vec2(f,3.0)); add+=mix(uC1,uC2,hash(vec2(f,4.0)))*smoothstep(rr,rr*0.7,length(q-pos)); }
    return vec4(col.rgb+add*peak*0.5,1); }
  if(m==20){ vec2 g=q*38.0; float n=hash(floor(g))*0.45+(1.0-uv.y)*0.55; float k=step(n,p*1.15-0.05); float flake=smoothstep(0.12,0.0,abs(p*1.15-0.05-n))*smoothstep(0.55,0.1,length(fract(g)-0.5)); vec4 col=mixAB(uv,uv,k); col.rgb=mix(col.rgb,vec3(1),flake*peak); return col; }
  if(m==21){ vec2 n=vec2(9,6); vec2 id=floor(uv*n); vec2 dir=(id+0.5)/n-0.5; float t=clamp(p*1.5-hash(id)*0.5,0.0,1.0); vec2 u=uv-dir*t*t*1.6; u.y+=t*t*0.5*hash(id+3.0); bool own=floor(u*n)==id; return (own&&t<0.999)?A(u):B(uv); }
  if(m==22){ vec2 g=uv*vec2(uRatio,1.0)*14.0; float d=length(fract(g)-0.5); return d<p*2.0-uv.x*0.9 -0.02?B(uv):A(uv); }
  if(m==23){ float a=p<0.5?e*PI*2.0:(e-1.0)*PI*2.0; float z=1.0+peak*2.5; float s=sin(a), co=cos(a); vec2 u=mat2(co,s,-s,co)*q/z/vec2(uRatio,1.0)+0.5; return p<0.5?A(u):B(u); }
  if(m==24){ float col_=floor(uv.x*50.0); float sp=0.4+hash(vec2(col_,5.0))*0.8+noise(vec2(uv.x*9.0,0))*0.4; float y=uv.y+p*p*(sp+1.0); return (y<=1.0&&p<0.999)?A(vec2(uv.x,y)):B(uv); }
  if(m==25){ vec4 s=vec4(0); for(int i=0;i<16;i++){ float a=(float(i)/16.0-0.5)*peak*0.7; float sn=sin(a), co=cos(a); vec2 u=mat2(co,sn,-sn,co)*q/vec2(uRatio,1.0)+0.5; s+=mixAB(u,u,e); } return s/16.0; }
  if(m==26){ float n=fbm(q*3.5)*0.7; float d=r*0.55+n; float t=p*1.3; float k=smoothstep(d+0.02,d-0.02,t-0.05); vec4 col=mixAB(uv,uv,k); float edge=smoothstep(0.07,0.0,abs(t-0.05-d))*peak; col.rgb*=1.0-edge*0.85; return col; }
  if(m==27){ vec4 col=mixAB(uv,uv,e); vec2 g=q*14.0, id=floor(g), f=fract(g)-0.5; float ph=hash(id); float tw=max(0.0,sin((p*3.0+ph)*PI*2.0)); float st=max(0.0,1.0-abs(f.x*f.y)*90.0-length(f)*2.2); return vec4(col.rgb+vec3(1.0,0.95,0.8)*st*tw*peak*step(0.6,hash(id+2.0))*2.0,1); }
  if(m==28){ if(p<0.5){ float k=p*2.0; vec2 u=vec2(c.x/(1.0+k*k*8.0)+0.5,uv.y); return mixAB(u,u,k*0.5); } float k=2.0-p*2.0; vec2 u=vec2(c.x/(1.0+k*k*8.0)+0.5,uv.y); return mixAB(u,u,1.0-k*0.5); }
  if(m==29){ float t=p; float b=t<0.364?7.5625*t*t: t<0.727?7.5625*(t-0.545)*(t-0.545)+0.75: t<0.909?7.5625*(t-0.818)*(t-0.818)+0.9375:7.5625*(t-0.955)*(t-0.955)+0.984; float y=uv.y-(1.0-b); return y>=0.0?B(vec2(uv.x,y)):A(uv)*(1.0-0.4*b*step(y,0.0)); }
  if(m==30){ float el=p<=0.0?0.0:p>=1.0?1.0:pow(2.0,-9.0*p)*sin((p-0.09)*2.0*PI/0.36)+1.0; float x=uv.x-(1.0-el); return (x>=0.0&&x<=1.0)?B(vec2(x,uv.y)):(x>1.0?B(vec2(1.0,uv.y)):A(uv)); }
  if(m==31){ float a=atan(q.y,q.x)/(2.0*PI)+0.5; return fract(a*7.0+r*0.6)<e*1.001?B(uv):A(uv); }
  if(m==32){ vec2 o=vec2(fbm(uv*9.0+vec2(0,p*8.0))-0.47,0)*0.12*peak; return mixAB(uv+o,uv+o,e); }
  if(m==33){ float row=floor(uv.y*60.0); float s=mod(row,2.0)*2.0-1.0; float t=p<0.5?e*2.0:(1.0-e)*2.0; vec2 u=vec2(uv.x+s*t*t*(0.3+hash(vec2(row,1.0))*0.7),uv.y); return inside(u)<0.5?vec4(0,0,0,1):(p<0.5?A(u):B(u)); }
  if(m==34){ float d=distance(uv,vec2(0.5)); float x=p*1.6; float k=smoothstep(0.0,0.3,x-d-hash(vec2(floor(uv.y*120.0),0))*0.35-0.05); return mixAB(uv,uv,p>0.98?1.0:k); }
  if(m==35){ float z=1.0+0.25*peak; vec2 u=c/z+0.5; vec4 s=vec4(0); for(int i=0;i<12;i++){ float a=float(i)/12.0*2.0*PI; vec2 o=vec2(cos(a),sin(a))*0.018*peak; s+=mixAB(u+o,u+o,e);} s/=12.0; return vec4(s.rgb*(1.0+0.35*peak),1); }
  if(m==36){ vec4 a=A(uv), b=B(uv); vec4 col=mix(a,b,e); vec3 gl=max(a.rgb,b.rgb); return vec4(mix(col.rgb, gl+pow(gl,vec3(3.0))*0.8, peak*0.8),1); }
  if(m==37){ float id=floor(uv.x*28.0); float delay=hash(vec2(id,9.0))*0.45; float t=clamp((p-delay)/(1.0-0.45),0.0,1.0); float y=uv.y+t*t*1.05; return (y<=1.0)?A(vec2(uv.x,y)):B(uv); }
  if(m==38){ vec2 id=floor(q*90.0); float n=fbm(q*3.0)*0.6+hash(id)*0.4; float t=p*1.25-0.12; vec2 u=uv+vec2(-1.0,-0.6)*max(0.0,t-n+0.12)*0.8*step(t,n); return n<t?B(uv):A(u); }
  if(m==39){ if(p<0.5){ float k=p*2.0; float sy=max(1.0-k*1.25,0.006); float sx=k>0.8?max(1.0-(k-0.8)*5.0,0.001):1.0; vec2 u=c/vec2(sx,sy)+0.5; return inside(u)>0.5?vec4(A(u).rgb+k*k,1):vec4(0,0,0,1); }
    float k=2.0-p*2.0; float sy=max(1.0-k*1.25,0.006); float sx=k>0.8?max(1.0-(k-0.8)*5.0,0.001):1.0; vec2 u=c/vec2(sx,sy)+0.5; return inside(u)>0.5?vec4(B(u).rgb+k*k,1):vec4(0,0,0,1); }
  if(m==40){ float w=uv.y - (p*1.5-0.25) - sin(uv.x*11.0+p*10.0)*0.06; vec2 o=vec2(sin(uv.y*40.0+p*20.0)*0.012,0)*peak; if(w<0.0){ vec4 col=B(uv+o); col.rgb=mix(col.rgb,uC1,0.35*peak); return col; } return mix(A(uv),vec4(uC2,1), exp(-w*w*600.0)*peak); }
  if(m==41){ float n=fbm(vec2(q.x*5.0, q.y*3.0-p*7.0)); float h=p*1.8-0.4; float d=uv.y+ (n-0.47)*0.7 - h; vec4 col=d<0.0?B(uv):A(uv); float f=exp(-d*d*30.0)*peak; col.rgb=mix(col.rgb, mix(vec3(1.0,0.2,0.0),vec3(1.0,0.95,0.4),n), clamp(f*1.3,0.0,1.0)); return col; }
  return mixAB(uv,uv,p);
}
