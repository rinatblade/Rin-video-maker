// uParams: x = mode, yz = direction
vec4 transition(vec2 uv){
  int m=int(uParams.x+0.5); vec2 d=uParams.yz;
  float p=uProgress, e=p*p*(3.0-2.0*p);
  vec2 c=uv-0.5;
  if(m==0) return mix(A(uv),B(uv), uParams.y>0.5?e:p);
  if(m==1){ vec4 k=vec4(uC1,1); return p<0.5?mix(A(uv),k,p*2.0):mix(k,B(uv),p*2.0-1.0); }
  if(m==2){ vec2 q=uv-d*(1.0-e); return inside(q)>0.5?B(q):A(uv)*(1.0-0.35*e); }
  if(m==3){ vec2 q=uv-d*e; return inside(q)>0.5?A(q):B(uv)*(0.65+0.35*e); }
  if(m==4){ vec2 q=uv-d*e; if(inside(q)>0.5) return A(q); vec2 r=uv+d*(1.0-e); return inside(r)>0.5?B(r):vec4(0,0,0,1); }
  if(m==5){ vec2 n=normalize(d); float len=abs(n.x)+abs(n.y); float x=dot(c,n)/len+0.5; return x<p?B(uv):A(uv); }
  if(m==6){ if(uParams.y<0.5) return mix(A(c/(1.0+e)+0.5), B(uv), e);
            if(uParams.y<1.5) return mix(A(uv), B(c/(2.0-e)+0.5), e);
            float s=p<0.5?1.0+e*2.0:1.0+(1.0-e)*2.0; return p<0.5?A(c/s+0.5):B(c/s+0.5); }
  if(m==7){ float x=abs(d.x)>0.5?c.x:c.y; float s=x<0.0?-1.0:1.0;
            vec2 q=uv-d*s*e*0.5; float nx=abs(d.x)>0.5?q.x-0.5:q.y-0.5; return (nx*s>=0.0 && inside(q)>0.5)?A(q):B(uv); }
  if(m==8){ float x=abs(d.x)>0.5?c.x:c.y; float s=x<0.0?-1.0:1.0;
            vec2 q=uv-d*s*(1.0-e)*0.5; float nx=abs(d.x)>0.5?q.x-0.5:q.y-0.5; return (nx*s>=0.0 && inside(q)>0.5)?B(q):A(uv); }
  if(m==9){ float r=length(c*vec2(uRatio,1.0))/length(vec2(uRatio,1.0)*0.5);
            if(uParams.y<0.5) return r<p*1.02?B(uv):A(uv); return r>(1.0-p)*1.02?B(uv):A(uv); }
  if(m==10){ float r=max(abs(c.x),abs(c.y))*2.0;
            if(uParams.y<0.5) return r<p?B(uv):A(uv); return r>1.0-p?B(uv):A(uv); }
  if(m==11){ float x=abs(d.x)>0.5?uv.x:uv.y; return fract(x*uParams.w)<p?B(uv):A(uv); }
  if(m==12){ if(uParams.y<0.5){ vec2 q=c/max(1.0-e,0.001)+0.5; return inside(q)>0.5&&p<0.999?A(q):B(uv); }
             vec2 q=c/max(e,0.001)+0.5; return inside(q)>0.5&&p>0.001?B(q):A(uv); }
  return mix(A(uv),B(uv),p);
}
