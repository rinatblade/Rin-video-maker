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
// Description: A crossfade that brightens toward a color in the middle
// Tags: fade, color, flash
// @color Color the images brighten toward
const vec3 color = vec3(vec3(0.9, 0.4, 0.2));
vec4 transition (vec2 uv) {
  return mix(
    getFromColor(uv) + vec4(progress*color, 0.0),
    getToColor(uv) + vec4((1.0-progress)*color, 0.0),
    progress
  );
}

void main(){
  progress = uProgress; ratio = uRatio;
  if(uProgress<=0.0) gl_FragColor=texture2D(uA,vUv);
  else if(uProgress>=1.0) gl_FragColor=texture2D(uB,vUv);
  else gl_FragColor=vec4(transition(vUv).rgb,1.0);
}
