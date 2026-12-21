"""Turns a gl-transitions source (https://github.com/gl-transitions/gl-transitions) into a shader of this app."""
import re

HEAD = """#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying vec2 vUv;
uniform sampler2D uA;
uniform sampler2D uB;
uniform float uProgress;
uniform float uRatio;
float progress;
float ratio;
vec4 getFromColor(vec2 uv){ return texture2D(uA, clamp(uv, 0.0, 1.0)); }
vec4 getToColor(vec2 uv){ return texture2D(uB, clamp(uv, 0.0, 1.0)); }
"""
TAIL = """
void main(){
  progress = uProgress; ratio = uRatio;
  if(uProgress<=0.0) gl_FragColor=texture2D(uA,vUv);
  else if(uProgress>=1.0) gl_FragColor=texture2D(uB,vUv);
  else gl_FragColor=vec4(transition(vUv).rgb,1.0);
}
"""
UNIFORM = re.compile(r"^[ \t]*uniform[ \t]+(\w+)[ \t]+(\w+)[ \t]*(?:/\*[ \t]*=?[ \t]*(.*?)\*/)?[ \t]*;(?:[ \t]*//[ \t]*=?[ \t]*(.*?))?[ \t]*$", re.M)

def convert(src, const=True):
    src = src.replace("\r", "")
    def repl(m):
        kind, name, a, b = m.groups()
        if kind == "sampler2D":
            raise ValueError("needs an extra texture")
        value = (a or b or "").strip().rstrip(";").strip()
        if not value:
            value = "false" if kind == "bool" else "0"
        return f"{'const ' if const else ''}{kind} {name} = {kind}({value});"
    body = UNIFORM.sub(repl, src)
    if re.search(r"^[ \t]*uniform\b", body, re.M):
        raise ValueError("unparsed uniform")
    return HEAD + body + TAIL
