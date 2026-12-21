#ifdef GL_FRAGMENT_PRECISION_HIGH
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
// Author: Ben Zhang
// License: MIT
// Description: A crossfade through a washed-out, overexposed white
// Tags: flash, light, fade

// @param Amount of overexposure
const float strength = float(0.6);
const float PI = 3.141592653589793;

vec4 transition (vec2 uv) {
  vec4 from = getFromColor(uv);
  vec4 to = getToColor(uv);

  float from_m = 1.0 - progress + sin(PI * progress) * strength;
  float to_m = progress + sin(PI * progress) * strength;
  
  return vec4(
    from.r * from.a * from_m + to.r * to.a * to_m,
    from.g * from.a * from_m + to.g * to.a * to_m,
    from.b * from.a * from_m + to.b * to.a * to_m,
    mix(from.a, to.a, progress)
  );
}

void main(){
  progress = uProgress; ratio = uRatio;
  if(uProgress<=0.0) gl_FragColor=texture2D(uA,vUv);
  else if(uProgress>=1.0) gl_FragColor=texture2D(uB,vUv);
  else gl_FragColor=vec4(transition(vUv).rgb,1.0);
}
