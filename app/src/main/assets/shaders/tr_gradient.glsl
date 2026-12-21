// uParams: x = shape, y = softness
float heart(vec2 q){ q.y-=0.1; q.x=abs(q.x); float a=atan(q.x,q.y)/PI; float h=abs(a); float d=(13.0*h-22.0*h*h+10.0*h*h*h)/(6.0-5.0*h); return length(q)/max(d,0.05); }
float shape(int s, vec2 uv){
  vec2 c=uv-0.5; vec2 q=c*vec2(uRatio,1.0); float R=length(vec2(uRatio,1.0))*0.5; float r=length(q)/R; float a=atan(q.y,q.x)/(2.0*PI)+0.5;
  if(s==0) return uv.x;
  if(s==1) return 1.0-uv.x;
  if(s==2) return 1.0-uv.y;
  if(s==3) return uv.y;
  if(s==4) return (uv.x+1.0-uv.y)*0.5;
  if(s==5) return (1.0-uv.x+1.0-uv.y)*0.5;
  if(s==6) return (uv.x+uv.y)*0.5;
  if(s==7) return (1.0-uv.x+uv.y)*0.5;
  if(s==8) return r;
  if(s==9) return 1.0-r;
  if(s==10) return fract(1.25-a);
  if(s==11) return fract(a+0.25);
  if(s==12) return (abs(q.x)/uRatio+abs(q.y));
  if(s==13) return max(abs(c.x),abs(c.y))*2.0;
  if(s==14) return length(c*vec2(1.0,2.2))/1.21;
  if(s==15) return fract((uv.x*uRatio+uv.y)*4.0)*0.35+(uv.x+uv.y)*0.325;
  if(s==16) return uv.x*0.75+0.125+0.12*sin(uv.y*14.0);
  if(s==17) return fract(a*1.0+r*2.0)*0.5+r*0.5;
  if(s==18) return clamp((fbm(q*4.0)-0.2)*1.6,0.0,1.0);
  if(s==19) return clamp(heart(q*1.7)*0.62,0.0,1.0);
  if(s==20) return clamp(r*(1.0+0.45*cos(atan(q.y,q.x)*5.0-PI*0.5))*0.7,0.0,1.0);
  if(s==21){ vec2 g=q*9.0; g.x+=mod(floor(g.y),2.0)*0.5; vec2 id=floor(g); vec2 f=abs(fract(g)-0.5); return clamp(max(f.x,f.y)*0.6+length(id/9.0)/R*0.55,0.0,1.0); }
  if(s==22) return clamp(r*(1.0+0.25*cos(atan(q.y,q.x)*8.0))*0.8,0.0,1.0);
  if(s==23) return min(abs(q.x/uRatio-q.y),abs(q.x/uRatio+q.y));
  if(s==24) return abs(c.x)*2.0;
  if(s==25) return abs(c.y)*2.0;
  if(s==26) return clamp(uv.x*0.6+fbm(uv*7.0)*0.5-0.05,0.0,1.0);
  if(s==27) return fract(r*4.0)*0.3+r*0.7;
  if(s==28){ vec2 id=floor(uv*vec2(10.0,6.0)); return mod(id.x+id.y,2.0)*0.45+uv.x*0.55; }
  if(s==29) return clamp(hash(vec2(floor(uv.x*24.0),1.0))*0.6+(1.0-uv.y)*0.4,0.0,1.0);
  if(s==30) return abs(atan(q.x,q.y+0.6))/PI*1.6;
  if(s==31) return fract(a*2.0);
  if(s==32) return fract(a*3.0+r);
  if(s==33) return clamp(1.0-uv.y+0.1*sin(uv.x*18.0)*0.8,0.0,1.0);
  if(s==34) return clamp(uv.y*0.8+abs(fract(uv.x*7.0)-0.5)*0.4,0.0,1.0);
  if(s==35){ vec2 g=q*6.0, i=floor(g), f=fract(g); float d=8.0; float h=0.0;
    for(int y=-1;y<=1;y++) for(int x=-1;x<=1;x++){ vec2 o=vec2(float(x),float(y)); vec2 pt=o+hash2(i+o); float dd=length(pt-f); if(dd<d){d=dd;h=hash(i+o+7.0);} }
    return clamp(h*0.65+d*0.35,0.0,1.0); }
  if(s==36) return clamp(r*0.6+abs(sin(a*PI*12.0))*0.4,0.0,1.0);
  if(s==37) return length(vec2(uv.x*uRatio,uv.y))/length(vec2(uRatio,1.0));
  if(s==38) return length(vec2((1.0-uv.x)*uRatio,uv.y))/length(vec2(uRatio,1.0));
  if(s==39) return length(vec2(uv.x*uRatio,1.0-uv.y))/length(vec2(uRatio,1.0));
  if(s==40) return length(vec2((1.0-uv.x)*uRatio,1.0-uv.y))/length(vec2(uRatio,1.0));
  return uv.x;
}
vec4 transition(vec2 uv){
  float soft=uParams.y;
  float m=shape(int(uParams.x+0.5),uv);
  float t=uProgress*(1.0+2.0*soft)-soft;
  float k=smoothstep(m-soft,m+soft,t);
  vec4 col=mix(A(uv),B(uv),k);
  float band=exp(-pow((t-m)/(soft*0.8+0.02),2.0))*sin(PI*uProgress);
  vec3 g=mix(uC1,uC2,clamp((uv.x+uv.y)*0.5,0.0,1.0));
  col.rgb=mix(col.rgb, g, clamp(band*0.9,0.0,1.0));
  return col;
}
