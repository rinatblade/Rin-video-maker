// uParams: x = family, y = variant
const float D = 2.5;
vec3 col; float depth;
mat3 rotAxis(vec3 a, float t){
  a=normalize(a); float s=sin(t), c=cos(t), o=1.0-c;
  return mat3(o*a.x*a.x+c, o*a.x*a.y+a.z*s, o*a.z*a.x-a.y*s,
              o*a.x*a.y-a.z*s, o*a.y*a.y+c, o*a.y*a.z+a.x*s,
              o*a.z*a.x+a.y*s, o*a.y*a.z-a.x*s, o*a.z*a.z+c);
}
// rectangle in space: centre C, orientation M, size, part of texture [org, org+ext]
void quad(sampler2D s, vec2 p, vec3 C, mat3 M, vec2 size, vec2 org, vec2 ext, bool twoSided){
  vec3 O=vec3(0,0,D), dir=vec3(p,-D);
  vec3 N=M[2];
  float den=dot(dir,N);
  if(abs(den)<1e-5) return;
  if(!twoSided && den>0.0) return;
  float t=dot(C-O,N)/den;
  if(t<=0.0 || t>=depth) return;
  vec3 H=O+dir*t-C;
  vec2 l=vec2(dot(H,M[0]),dot(H,M[1]))/size+0.5;
  if(l.x<-0.0008||l.x>1.0008||l.y<-0.0008||l.y>1.0008) return;
  float light=0.55+0.45*abs(N.z);
  col=texture2D(s, org+clamp(l,0.0,1.0)*ext).rgb*light; depth=t;
}
void page(sampler2D s, vec2 p, vec3 pivot, mat3 R, vec3 off){
  quad(s,p, pivot+R*(-pivot)+off, R, vec2(uRatio,1.0), vec2(0), vec2(1), true);
}
vec4 transition(vec2 uv){
  int fam=int(uParams.x+0.5); float v=uParams.y;
  float p=uProgress, e=p*p*(3.0-2.0*p);
  vec2 sc=(uv-0.5)*vec2(uRatio,1.0);
  col=mix(vec3(0.02,0.02,0.03),vec3(0.09,0.09,0.12),uv.y*(1.0-uv.y)*2.0); depth=1e5;
  float W=uRatio;
  vec2 full=vec2(uRatio,1.0);
  if(fam==0 || fam==1){
    bool vert=v>1.5; float s=mod(v,2.0)<0.5?1.0:-1.0;
    float half_=vert?0.5:W*0.5;
    vec3 axis=vert?vec3(1,0,0):vec3(0,1,0);
    float inner=fam==1?-1.0:1.0;
    vec3 piv=vec3(0,0,-half_*inner);
    float th=-s*e*PI*0.5*inner;
    mat3 Ra=rotAxis(axis,th), Rb=rotAxis(axis,th+s*PI*0.5*inner);
    vec3 off=vec3(0,0,-sin(e*PI)*(fam==0?0.8:0.35));
    quad(uA,sc, piv+Ra*vec3(0,0,half_*inner)+off, Ra, full, vec2(0), vec2(1), false);
    quad(uB,sc, piv+Rb*vec3(0,0,half_*inner)+off, Rb, full, vec2(0), vec2(1), false);
  } else if(fam==2){
    vec3 ax = v<0.5?vec3(0,1,0): v<1.5?vec3(0,-1,0): v<2.5?vec3(1,0,0): v<3.5?vec3(-1,0,0): v<4.5?vec3(1,1,0):vec3(-1,1,0);
    vec3 off=vec3(0,0,-sin(e*PI)*1.0);
    float th=e*PI;
    if(e<0.5) page(uA,sc,vec3(0),rotAxis(ax,th),off);
    else page(uB,sc,vec3(0),rotAxis(ax,th-PI),off);
  } else if(fam==3){
    bool vert=mod(v,2.0)>0.5; bool closing=v>1.5;
    float q=closing?1.0-e:e;
    float ang=q*PI*0.55;
    for(int i=0;i<2;i++){
      float s=i==0?-1.0:1.0;
      vec3 hinge=vert?vec3(0,s*0.5,0):vec3(s*W*0.5,0,0);
      mat3 R=rotAxis(vert?vec3(1,0,0):vec3(0,1,0), vert?ang*s:-ang*s);
      vec2 size=vert?vec2(W,0.5):vec2(W*0.5,1.0);
      vec2 org=vert?vec2(0.0,i==0?0.0:0.5):vec2(i==0?0.0:0.5,0.0);
      vec2 ext=vert?vec2(1.0,0.5):vec2(0.5,1.0);
      vec3 c0=vert?vec3(0,s*0.25,0):vec3(s*W*0.25,0,0);
      vec3 C=hinge+R*(c0-hinge);
      if(closing) quad(uB,sc,C,R,size,org,ext,true); else quad(uA,sc,C,R,size,org,ext,true);
    }
    vec3 back=vec3(0,0,-(1.0-q)*1.6);
    if(closing) page(uA,sc,vec3(0),mat3(1.0),back); else page(uB,sc,vec3(0),mat3(1.0),back);
  } else if(fam==4 || fam==5){
    bool incoming=fam==5;
    float q=incoming?1.0-e:e;
    float ang=q*PI*0.52;
    vec3 piv; vec3 ax; float a;
    if(v<0.5){ piv=vec3(-W*0.5,0,0); ax=vec3(0,1,0); a=-ang; }
    else if(v<1.5){ piv=vec3(W*0.5,0,0); ax=vec3(0,1,0); a=ang; }
    else if(v<2.5){ piv=vec3(0,0.5,0); ax=vec3(1,0,0); a=-ang; }
    else { piv=vec3(0,-0.5,0); ax=vec3(1,0,0); a=ang; }
    if(incoming){ page(uB,sc,piv,rotAxis(ax,a),vec3(0,0,0.001)); page(uA,sc,vec3(0),mat3(1.0),vec3(0,0,-e*0.6)); }
    else { page(uA,sc,piv,rotAxis(ax,a),vec3(0,0,0.001)); page(uB,sc,vec3(0),mat3(1.0),vec3(0,0,-(1.0-e)*0.6)); }
  } else if(fam==6){
    mat3 R; vec3 off;
    if(v<0.5){ R=rotAxis(vec3(0,0,1), e*PI*2.0); off=vec3(0,0,-e*14.0); }
    else if(v<1.5){ R=rotAxis(vec3(0,0,1),-e*PI*2.0); off=vec3(0,0,-e*14.0); }
    else if(v<2.5){ R=rotAxis(vec3(1,0.2,0), e*PI*0.9); off=vec3(0,-e*e*2.2,-e*2.0); }
    else { R=rotAxis(vec3(0.2,1,0.1), e*PI*0.9); off=vec3(e*e*3.0,0,-e*2.0); }
    if(e<0.995) page(uA,sc,vec3(0),R,off+vec3(0,0,0.001));
    page(uB,sc,vec3(0),mat3(1.0),vec3(0,0,-(1.0-e)*0.5));
  } else if(fam==7){
    bool vert=v>1.5; float s=mod(v,2.0)<0.5?1.0:-1.0;
    float step_=PI/3.2, R0=(vert?1.0:W)*1.2;
    vec3 ax=vert?vec3(1,0,0):vec3(0,1,0);
    vec3 piv=vec3(0,0,-R0);
    float th=-s*e*step_;
    mat3 Ra=rotAxis(ax,th), Rb=rotAxis(ax,th+s*step_);
    vec3 off=vec3(0,0,-sin(e*PI)*0.9);
    quad(uA,sc,piv+Ra*vec3(0,0,R0)+off,Ra,full,vec2(0),vec2(1),false);
    quad(uB,sc,piv+Rb*vec3(0,0,R0)+off,Rb,full,vec2(0),vec2(1),false);
  } else if(fam==8){
    bool vert=mod(v,2.0)<0.5; float n=v<1.5?5.0:11.0;
    float x=vert?uv.x:uv.y;
    float i=floor(x*n);
    float q=clamp(p*1.6-i/(n-1.0)*0.6,0.0,1.0); q=q*q*(3.0-2.0*q);
    vec2 size=vert?vec2(W/n,1.0):vec2(W,1.0/n);
    vec3 C=vert?vec3(((i+0.5)/n-0.5)*W,0,0):vec3(0,(i+0.5)/n-0.5,0);
    vec2 org=vert?vec2(i/n,0):vec2(0,i/n), ext=vert?vec2(1.0/n,1):vec2(1,1.0/n);
    vec3 ax=vert?vec3(0,1,0):vec3(1,0,0);
    vec3 off=vec3(0,0,-sin(q*PI)*0.25);
    if(q<0.5) quad(uA,sc,C+off,rotAxis(ax,q*PI),size,org,ext,true);
    else quad(uB,sc,C+off,rotAxis(ax,q*PI-PI),size,org,ext,true);
  } else {
    vec2 n = v<0.5?vec2(4,3): v<1.5?vec2(8,5): v<2.5?vec2(6,4):vec2(10,6);
    vec2 id=floor(uv*n);
    float delay = v<0.5?(id.x+id.y)/(n.x+n.y-2.0): v<1.5?hash(id): v<2.5?mod(id.x+id.y,2.0)*0.8+id.x/n.x*0.2 : distance((id+0.5)/n,vec2(0.5))*1.4;
    float q=clamp(p*1.7-delay*0.7,0.0,1.0); q=q*q*(3.0-2.0*q);
    vec2 size=full/n;
    vec3 C=vec3(((id+0.5)/n-0.5)*full,0);
    vec3 ax=v<0.5?vec3(1,1,0): v<1.5?vec3(0,1,0): v<2.5?vec3(1,0,0):vec3(-1,1,0);
    vec3 off=vec3(0,0,-sin(q*PI)*0.2);
    if(q<0.5) quad(uA,sc,C+off,rotAxis(ax,q*PI),size,id/n,1.0/n,true);
    else quad(uB,sc,C+off,rotAxis(ax,q*PI-PI),size,id/n,1.0/n,true);
  }
  return vec4(col,1.0);
}
