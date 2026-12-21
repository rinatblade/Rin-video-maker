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
// Author: Fernando Kuteken
// License: MIT
// Description: The outgoing image closes into a circle over a background color, then the incoming one opens from it
// Tags: circle, iris, shape
// Preview: 0.4

// @param Center of the circle
const vec2 center = vec2(vec2(0.5, 0.5));
// @color Background color
const vec4 backColor = vec4(vec4(0.1, 0.1, 0.1, 1.0));

vec4 transition (vec2 uv) {
  
  float distance = length(uv - center);
  float radius = sqrt(8.0) * abs(progress - 0.5);
  
  if (distance > radius) {
    return backColor;
  }
  else {
    if (progress < 0.5) return getFromColor(uv);
    else return getToColor(uv);
  }
}

void main(){
  progress = uProgress; ratio = uRatio;
  if(uProgress<=0.0) gl_FragColor=texture2D(uA,vUv);
  else if(uProgress>=1.0) gl_FragColor=texture2D(uB,vUv);
  else gl_FragColor=vec4(transition(vUv).rgb,1.0);
}
