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
// Author: gre
// License: MIT
// Description: A cross-dissolve blended in linear light, as light adds up on film: the frame keeps its brightness all the way through and the highlights of each image shine through the other
// Tags: dissolve, fade, blend, light

// @range(0, 1) Extra light where the two images overlap at mid-dissolve, softly rolled off so it never clips
const float overlap = float(0.25);
// @range(0, 1) Easing of the dissolve: 0 is linear, 1 eases in and out
const float smoothness = float(0.5);

// sRGB to linear light (the exact piecewise curve)
vec3 toLinear(vec3 c) {
  vec3 lo = c / 12.92;
  vec3 hi = pow((c + 0.055) / 1.055, vec3(2.4));
  return mix(lo, hi, vec3(greaterThan(c, vec3(0.04045))));
}

vec3 toSrgb(vec3 c) {
  vec3 lo = c * 12.92;
  vec3 hi = 1.055 * pow(c, vec3(1.0 / 2.4)) - 0.055;
  return mix(lo, hi, vec3(greaterThan(c, vec3(0.0031308))));
}

vec4 transition(vec2 uv) {
  vec4 a = getFromColor(uv);
  vec4 b = getToColor(uv);

  float t = mix(progress, smoothstep(0.0, 1.0, progress), smoothness);

  vec3 la = toLinear(clamp(a.rgb, 0.0, 1.0)) * a.a;
  vec3 lb = toLinear(clamp(b.rgb, 0.0, 1.0)) * b.a;
  vec3 base = mix(la, lb, t);
  float alpha = mix(a.a, b.a, t);

  // the overlap: each image stays brighter for longer, as in an additive dissolve,
  // rolled off toward full exposure so that bright areas glow instead of clipping
  float extra = overlap * min(t, 1.0 - t);
  vec3 excess = extra * (la + lb);
  vec3 room = max(vec3(alpha) - base, vec3(1e-5));
  vec3 color = base + room * (1.0 - exp(-excess / room));

  if (alpha <= 0.0) return vec4(0.0);
  return vec4(toSrgb(clamp(color / alpha, 0.0, 1.0)), alpha);
}

void main(){
  progress = uProgress; ratio = uRatio;
  if(uProgress<=0.0) gl_FragColor=texture2D(uA,vUv);
  else if(uProgress>=1.0) gl_FragColor=texture2D(uB,vUv);
  else gl_FragColor=vec4(transition(vUv).rgb,1.0);
}
