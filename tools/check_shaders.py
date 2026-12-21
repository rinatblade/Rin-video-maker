#!/usr/bin/env python3
"""Compiles every shader in WebGL (same GLSL ES 1.00 as Android) and renders contact sheets."""
import json, os, sys, base64
from playwright.sync_api import sync_playwright
A = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets")
rd = lambda p: open(os.path.join(A, p)).read()
tr = [l.split("|") for l in rd("transitions.txt").splitlines() if l]
fx = [l.split("|") for l in rd("effects.txt").splitlines() if l]
sh = {n: rd(f"shaders/{n}.glsl") for n in ("tr_common","tr_3d","tr_simple","tr_gradient","tr_beauty","tr_main","fx")}
JS = r"""
([tr, fx, sh, progress, mode]) => {
const W=192,H=108, cv=document.createElement('canvas'); cv.width=W; cv.height=H;
const gl=cv.getContext('webgl',{preserveDrawingBuffer:true});
const vs='attribute vec2 p; varying vec2 vUv; void main(){vUv=p*0.5+0.5; gl_Position=vec4(p,0.,1.);}';
function sh_(t,s){const o=gl.createShader(t);gl.shaderSource(o,s);gl.compileShader(o);if(!gl.getShaderParameter(o,gl.COMPILE_STATUS))throw gl.getShaderInfoLog(o);return o;}
function prog(f){const p=gl.createProgram();gl.attachShader(p,sh_(gl.VERTEX_SHADER,vs));gl.attachShader(p,sh_(gl.FRAGMENT_SHADER,f));gl.linkProgram(p);if(!gl.getProgramParameter(p,gl.LINK_STATUS))throw gl.getProgramInfoLog(p);return p;}
function scene(c1,c2,label){const c=document.createElement('canvas');c.width=W;c.height=H;const g=c.getContext('2d');const gr=g.createLinearGradient(0,0,W,H);gr.addColorStop(0,c1);gr.addColorStop(1,c2);g.fillStyle=gr;g.fillRect(0,0,W,H);g.fillStyle='#fff';g.font='bold 60px sans-serif';g.textAlign='center';g.fillText(label,W/2,H/2+22);g.strokeStyle='#000';g.lineWidth=2;for(let x=0;x<W;x+=24){g.strokeRect(x,H-18,12,12)}return c;}
function tex(c){const t=gl.createTexture();gl.bindTexture(gl.TEXTURE_2D,t);gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL,true);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,c);for(const [k,v] of [[gl.TEXTURE_MIN_FILTER,gl.LINEAR],[gl.TEXTURE_WRAP_S,gl.CLAMP_TO_EDGE],[gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE]])gl.texParameteri(gl.TEXTURE_2D,k,v);return t;}
const a=tex(scene('#c0392b','#f39c12','A')), b=tex(scene('#1456a0','#27ae60','B'));
const buf=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,buf);gl.bufferData(gl.ARRAY_BUFFER,new Float32Array([-1,-1,1,-1,-1,1,1,1]),gl.STATIC_DRAW);
const hex=h=>[0,2,4].map(i=>parseInt(h.substr(i,2),16)/255);
const cache={}; const out=[]; const errors=[];
const items= mode==='tr'?tr:fx; const cols=8;
const sheet=document.createElement('canvas'); sheet.width=cols*W; sheet.height=Math.ceil(items.length/cols)*(H+14); const sg=sheet.getContext('2d'); sg.fillStyle='#000'; sg.fillRect(0,0,sheet.width,sheet.height);
items.forEach((it,i)=>{
 try{
  const def= mode==='tr'?'':`#define PART ${Number(it[3].split(' ')[0])}\n#define LIGHT ${Number(it[4].split(' ')[0])}\n#define MODE ${Number(it[2].split(' ')[8])}\n`;
  const key= mode==='tr'?it[2]:def;
  if(!cache[key]) cache[key]=prog(mode==='tr'? sh.tr_common+sh['tr_'+it[2]]+sh.tr_main : def+sh.fx);
  const p=cache[key]; gl.useProgram(p); const u=n=>gl.getUniformLocation(p,n);
  const loc=gl.getAttribLocation(p,'p'); gl.enableVertexAttribArray(loc); gl.vertexAttribPointer(loc,2,gl.FLOAT,false,0,0);
  gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D,a); gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D,b);
  gl.uniform1i(u('uA'),0); gl.uniform1i(u('uB'),1); gl.uniform1f(u('uRatio'),W/H);
  if(mode==='tr'){ const c=it[4].split(' ').map(hex); gl.uniform1f(u('uProgress'),progress); gl.uniform4fv(u('uParams'),it[3].split(' ').map(Number)); gl.uniform3fv(u('uC1'),c[0]); gl.uniform3fv(u('uC2'),c[1]); }
  else { const g=it[2].split(' ').map(Number), pt=it[3].split(' '), l=it[4].split(' ');
    gl.uniform1f(u('uTime'),3.3); gl.uniform1f(u('uStrength'),1); gl.uniform4fv(u('uGrade1'),g.slice(0,4)); gl.uniform4fv(u('uGrade2'),g.slice(4,8)); gl.uniform1f(u('uMode'),g[8]);
    gl.uniform4fv(u('uPart'),pt.slice(0,4).map(Number)); gl.uniform3fv(u('uPColor'),hex(pt[4])); gl.uniform1f(u('uLight'),Number(l[0])); gl.uniform3fv(u('uLColor'),hex(l[1])); }
  gl.drawArrays(gl.TRIANGLE_STRIP,0,4);
  const x=(i%cols)*W,y=Math.floor(i/cols)*(H+14); sg.drawImage(cv,x,y); sg.fillStyle='#fff'; sg.font='11px sans-serif'; sg.fillText(i+' '+it[1],x+2,y+H+11);
 }catch(err){ errors.push(it[1]+': '+String(err).slice(0,400)); }
});
return {errors, png: sheet.toDataURL('image/png').split(',')[1]};
}
"""
out = sys.argv[1] if len(sys.argv) > 1 else "/tmp"
with sync_playwright() as p:
    br = p.chromium.launch(args=["--use-gl=angle","--use-angle=swiftshader","--enable-unsafe-swiftshader"])
    pg = br.new_page(); bad = False
    for mode, prog, name in (("tr",0.35,"tr35"),("tr",0.6,"tr60"),("fx",0,"fx")):
        r = pg.evaluate(JS, [tr, fx, sh, prog, mode])
        open(f"{out}/{name}.png","wb").write(base64.b64decode(r["png"]))
        print(name, "errors:", len(r["errors"]), r["errors"][:4]); bad |= bool(r["errors"])
    br.close()
sys.exit(1 if bad else 0)
