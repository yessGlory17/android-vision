package dev.kurucan.vision

object Shaders {
    /** Full-screen triangle strip; vP = -1..1 */
    const val SCREEN_V = """#version 300 es
in vec2 aPos; out vec2 vP;
void main(){ vP = aPos*2.0; gl_Position = vec4(aPos*2.0, 0.0, 1.0); }"""

    private const val EQUIRECT = """
const float PI = 3.14159265;
vec2 equirect(vec3 d){ return vec2(atan(d.x, -d.z)/(2.0*PI)+0.5, asin(clamp(d.y,-1.0,1.0))/PI+0.5); }
"""

    /** Samples the generated environment (equirectangular texture) by view direction. */
    const val SKY_F = """#version 300 es
precision highp float;
in vec2 vP; out vec4 o;
uniform sampler2D uEnv; uniform mat4 uHead; uniform vec4 uTan; uniform float uFade; uniform int uCamera; uniform vec2 uCamTan;
uniform vec2 uHarmony;
uniform vec4 uAtmosphere;
uniform vec2 uSkyMood;
uniform vec2 uRain;
$EQUIRECT
void main(){
  vec2 t = mix(uTan.xy, uTan.zw, vP*0.5+0.5);
  if(uCamera==1){
    vec2 uv = t/uCamTan*0.5+0.5;
    vec2 e = smoothstep(vec2(0.0), vec2(0.04), uv)*smoothstep(vec2(0.0), vec2(0.04), 1.0-uv);
    o = vec4(textureLod(uEnv, vec2(uv.x,1.0-uv.y), 0.0).rgb*e.x*e.y*uFade, 1.0);
  } else {
    vec3 d = normalize(mat3(uHead)*vec3(t,-1.0));
    vec4 c = textureLod(uEnv, equirect(d), 0.0);
    if(uCamera==2 && c.a<0.99){
      // Not looked at yet: soft fill from surrounding colors (alpha = how much is known).
      vec2 uv = equirect(d);
      for(float l=4.0;l<11.5;l+=1.5){ vec4 s = textureLod(uEnv, uv, l); c += (1.0-c.a)*s*min(1.0,0.35+s.a); }
      c.rgb = mix(vec3(0.16,0.165,0.18), c.rgb/max(c.a,0.004), smoothstep(0.0,0.05,c.a));
    }
    if(uCamera==0){
      float l=dot(c.rgb,vec3(0.2126,0.7152,0.0722));
      c.rgb=mix(vec3(l),c.rgb,uHarmony.x);
      c.rgb*=1.0-uHarmony.y*smoothstep(0.48,1.0,l);
      c.rgb=clamp(c.rgb*uAtmosphere.rgb*uAtmosphere.a,0.0,1.0);
      if(uSkyMood.x>0.001){
        float elevation=max(d.y,0.0);
        float horizon=exp(-elevation*5.0);
        vec3 night=mix(vec3(0.012,0.026,0.075),vec3(0.075,0.13,0.23),horizon);
        vec3 sunset=mix(vec3(0.19,0.27,0.48),vec3(0.92,0.40,0.18),horizon);
        vec3 skyColor=mix(night,sunset,uSkyMood.y);
        // Preserve silhouettes and some cloud detail from the original panorama.
        float skyMask=smoothstep(0.045,0.24,d.y)*smoothstep(0.08,0.32,l);
        c.rgb=mix(c.rgb,skyColor*(0.74+0.26*l),skyMask*uSkyMood.x);
      }
      if(uRain.x>0.005){
        // World-direction rain on an implicit spherical layer, not a head-locked overlay.
        vec2 uv=equirect(d);
        vec2 q=vec2(uv.x*180.0+uv.y*19.0,uv.y*42.0+uRain.y*18.0);
        vec2 cell=floor(q);
        float seed=fract(sin(dot(cell,vec2(12.9898,78.233)))*43758.5453);
        vec2 f=fract(q);
        float streak=(1.0-smoothstep(0.025,0.11,abs(f.x-(0.2+seed*0.6))))*
          smoothstep(0.05,0.22,f.y)*(1.0-smoothstep(0.62,0.95,f.y));
        streak*=step(0.72-uRain.x*0.24,seed);
        float mist=exp(-abs(d.y)*7.0)*uRain.x*0.18;
        c.rgb=mix(c.rgb,vec3(0.30,0.39,0.46),mist);
        c.rgb=mix(c.rgb,c.rgb*0.76+vec3(0.06,0.07,0.08),uRain.x*0.50);
        c.rgb=mix(c.rgb,vec3(0.65,0.77,0.86),streak*uRain.x*0.24);
      }
    }
    o = vec4(c.rgb*uFade, 1.0);
  }
}"""

    /** Virtual environment over the real world: a soft-edged window starting from the gaze direction, everywhere at [uAmount]=1. */
    const val BLEND_F = """#version 300 es
precision highp float;
in vec2 vP; out vec4 o;
uniform sampler2D uEnv; uniform mat4 uHead; uniform vec4 uTan; uniform float uFade, uAmount; uniform vec3 uCenter;
$EQUIRECT
void main(){
  vec2 t = mix(uTan.xy, uTan.zw, vP*0.5+0.5);
  vec3 d = normalize(mat3(uHead)*vec3(t,-1.0));
  float ang = acos(clamp(dot(d,uCenter),-1.0,1.0));
  float edge = uAmount*3.75;
  float a = 1.0-smoothstep(edge-0.6, edge, ang);
  if(a<=0.002) discard;
  o = vec4(textureLod(uEnv, equirect(d), 0.0).rgb*uFade, a);
}"""

    /** Paints the live camera frame into the surround texture using the direction it was captured from. */
    const val ROOM_F = """#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision highp float;
in vec2 vP; out vec4 o; uniform samplerExternalOES uTex; uniform mat4 uLive; uniform vec4 uLens;
void main(){
  float az=vP.x*3.14159265, el=vP.y*1.57079633; vec3 d=vec3(sin(az)*cos(el),sin(el),-cos(az)*cos(el));
  vec3 v = transpose(mat3(uLive))*d; if(v.z>-0.05) discard;
  vec2 p = vec2(uLens.z+uLens.x*v.x/-v.z, uLens.w-uLens.y*v.y/-v.z);
  vec2 e = smoothstep(vec2(0.0),vec2(0.06),p)*smoothstep(vec2(0.0),vec2(0.06),1.0-p);
  float a = e.x*e.y; if(a<=0.0) discard;
  o = vec4(texture(uTex,p).rgb*a, a); // premultiplied alpha
}"""

    /** What the camera sees right now, at full sharpness without the intermediate texture. Only the camera's quad is drawn. */
    const val LIVE_V = """#version 300 es
in vec2 aPos; out vec2 vT; uniform mat4 uViewProj, uLive; uniform vec4 uLens; uniform vec3 uEye;
void main(){
  vec2 p = aPos+0.5; vT = p;
  // Camera direction of the texel; a flat sheet far away (almost at infinity).
  vec3 d = mat3(uLive)*vec3((p.x-uLens.z)/uLens.x, (uLens.w-p.y)/uLens.y, -1.0);
  gl_Position = uViewProj*vec4(uEye+d*20.0, 1.0);
}"""
    const val LIVE_F = """#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision highp float;
in vec2 vT; out vec4 o; uniform samplerExternalOES uTex; uniform float uFade;
void main(){
  vec2 e = smoothstep(vec2(0.0),vec2(0.03),vT)*smoothstep(vec2(0.0),vec2(0.03),1.0-vT);
  o = vec4(texture(uTex,vT).rgb*uFade, e.x*e.y);
}"""

    /** Small copy of the camera texture for hand tracking; rotated 180 degrees if needed. */
    const val HAND_F = """#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision mediump float;
in vec2 vP; out vec4 o; uniform samplerExternalOES uTex; uniform int uFlip;
void main(){ vec2 t = vP*0.5+0.5; if(uFlip==1) t = 1.0-t; o = vec4(texture(uTex,t).rgb,1.0); }"""

    /** Scanned surfaces: dot pattern. */
    const val WALL_V = """#version 300 es
in vec2 aPos; out vec2 vP; uniform mat4 uModel, uViewProj;
void main(){ vP=aPos; gl_Position=uViewProj*uModel*vec4(aPos.x,0.0,aPos.y,1.0); }"""
    const val WALL_F = """#version 300 es
precision highp float;
in vec2 vP; out vec4 o; uniform float uAlpha;
void main(){
  float r = length(fract(vP/0.12)-0.5)*0.12; float w = fwidth(r)+0.0005;
  o = vec4(0.75,0.88,1.0,(0.07+0.75*(1.0-smoothstep(0.007,0.007+w,r)))*uAlpha);
}"""

    const val QUAD_V = """#version 300 es
in vec2 aPos; out vec2 vP; out vec2 vUv; out vec3 vW;
uniform mat4 uModel, uViewProj; uniform vec2 uSize; uniform float uPad; uniform vec3 uEye;
void main(){
  vP = aPos*(uSize+2.0*uPad); vUv = vP/uSize+0.5;
  vec4 w = uModel*vec4(vP,0.0,1.0); vW = w.xyz-uEye; gl_Position = uViewProj*w;
}"""

    const val SOLID = 0
    const val IMAGE = 1
    const val GLASS = 2
    const val SHADOW = 3
    const val RING = 4

    fun quadF(external: Boolean) = """#version 300 es
${if (external) "#extension GL_OES_EGL_image_external_essl3 : require" else ""}
precision highp float;
in vec2 vP; in vec2 vUv; in vec3 vW; out vec4 o;
uniform int uMode; uniform vec2 uSize; uniform float uRadius, uAlpha, uHover, uParam, uPad, uFade;
uniform vec4 uColor; uniform vec2 uHit; uniform mat4 uTexM;
uniform ${if (external) "samplerExternalOES" else "sampler2D"} uTex;
uniform sampler2D uEnv; uniform int uCamera; uniform vec2 uCamTan; uniform mat4 uHeadInv;
$EQUIRECT
float box(vec2 p, vec2 b, float r){ vec2 q=abs(p)-b+r; return length(max(q,0.0))+min(max(q.x,q.y),0.0)-r; }
vec3 blurred(vec3 w){
  if(uCamera==1){
    vec3 v = mat3(uHeadInv)*w; vec2 uv = clamp(v.xy/max(-v.z,0.01)/uCamTan*0.5+0.5, 0.0, 1.0);
    return textureLod(uEnv, vec2(uv.x,1.0-uv.y), 5.5).rgb;
  }
  vec4 e = textureLod(uEnv, equirect(normalize(w)), 6.0); return e.rgb/max(e.a,0.05);
}
vec4 image(vec2 uv){
  ${
        if (external) """
  // External textures have no mipmaps: 4 samples per pixel so distant text doesn't shimmer.
  vec2 dx=dFdx(uv), dy=dFdy(uv); vec4 s=vec4(0.0);
  s+=texture(uTex,(uTexM*vec4(clamp(uv+dx*0.125+dy*0.375,0.0,1.0),0.0,1.0)).xy);
  s+=texture(uTex,(uTexM*vec4(clamp(uv-dx*0.125-dy*0.375,0.0,1.0),0.0,1.0)).xy);
  s+=texture(uTex,(uTexM*vec4(clamp(uv+dx*0.375-dy*0.125,0.0,1.0),0.0,1.0)).xy);
  s+=texture(uTex,(uTexM*vec4(clamp(uv-dx*0.375+dy*0.125,0.0,1.0),0.0,1.0)).xy);
  return vec4(s.rgb*0.25,1.0);"""
        else "return texture(uTex, vec2(uv.x,1.0-uv.y), -0.6);"
    }
}
void main(){
  vec2 b = uSize*0.5; float d = box(vP,b,min(uRadius,min(b.x,b.y)));
  float aa = max(fwidth(d),1e-5); float m = 1.0-smoothstep(-aa,aa*0.2,d);
  vec4 c = uColor;
  if(uMode==$SHADOW){ float s = 1.0-smoothstep(-uPad*0.5,uPad,d); o = vec4(0.0,0.0,0.0,s*s*uColor.a*uAlpha); return; }
  if(uMode==$RING){
    float r = length(vP); float w = fwidth(r); float R=b.x;
    float ring = smoothstep(R*0.72-w,R*0.72,r)*(1.0-smoothstep(R-w,R,r));
    float a = atan(vP.x,vP.y)/(2.0*PI); a = a<0.0?a+1.0:a;
    o = vec4(uColor.rgb, ring*(a<uParam?1.0:0.22)*uColor.a*uAlpha); return;
  }
  if(uMode==$IMAGE){ vec4 t=image(vUv); ${if (external) "" else "if(t.a>0.001) t.rgb/=t.a;"} c = t*uColor; }
  if(uMode==$GLASS){
    vec3 g = blurred(vW)*uFade; float l = dot(g,vec3(0.3,0.59,0.11));
    g = mix(vec3(l),g,0.88)*0.62 + 0.065;
    // Glass darkens in bright surroundings so white text stays readable.
    g /= 1.0+1.5*max(dot(g,vec3(0.3,0.59,0.11))-0.30,0.0);
    g = mix(g, uColor.rgb, uColor.a);
    // Edge light: bright at top and bottom, faint on the sides.
    float wdt = max(0.0035, aa*1.2); float rim = smoothstep(-wdt,-wdt*0.2,d);
    float ny = abs(vP.y)/b.y; g += rim*(0.055+0.12*ny*ny);
    g += 0.015*(vP.y/b.y);
    c = vec4(g, 0.94);
  }
  if(uHover>0.001){ float h = length(vP-uHit)/max(0.09, min(b.x,b.y)*1.3); c.rgb += uHover*(0.07+0.20*exp(-h*h))*max(c.a,0.0); if(uMode==$SOLID) c.a=max(c.a,uHover*0.16); }
  o = vec4(c.rgb, c.a*m*uAlpha);
}"""

    const val LENS_V = """#version 300 es
in vec2 aPos; in vec3 aUv; out vec3 vUv;
void main(){ vUv=aUv; gl_Position=vec4(aPos,0.0,1.0); }"""

    const val LENS_F = """#version 300 es
precision highp float;
in vec3 vUv; out vec4 o; uniform sampler2D uTex;
uniform float uCenterWeight; uniform float uVisualBrightness; uniform float uVisualWarmth;
vec3 sampleEye(vec2 t, vec2 lo, vec2 hi){
  return texture(uTex,clamp(t,lo,hi)).rgb;
}
void main(){
  vec2 px = 1.0 / vec2(textureSize(uTex,0));
  float eye = step(0.5,vUv.z);
  vec2 lo=vec2(eye*0.5+px.x*0.5,px.y*0.5);
  vec2 hi=vec2(eye*0.5+0.5-px.x*0.5,1.0-px.y*0.5);
  vec2 uv = clamp(vUv.xy,0.0,1.0);
  vec2 t = vec2((uv.x+eye)*0.5,uv.y);
  // Uniform branch: direct sampling when render resolution is already reduced.
  vec3 c;
  if(uCenterWeight>=0.999){
    c=sampleEye(t,lo,hi);
  }else{
    // Keep derivative offsets bounded even near the stereo seam.
    vec2 dx=clamp(dFdx(t)*0.25,-px*1.25,px*1.25);
    vec2 dy=clamp(dFdy(t)*0.25,-px*1.25,px*1.25);
    vec3 smoothColor=(sampleEye(t+dx+dy,lo,hi)+sampleEye(t-dx-dy,lo,hi)+
      sampleEye(t+dx-dy,lo,hi)+sampleEye(t-dx+dy,lo,hi))*0.25;
    c=uCenterWeight>0.0 ? mix(smoothColor,sampleEye(t,lo,hi),uCenterWeight) : smoothColor;
  }
  c*=uVisualBrightness*vec3(1.0,1.0-uVisualWarmth*0.35,1.0-uVisualWarmth);
  o=vec4(c,1.0);
}"""

    /** Environments are fully procedural; rendered into a texture once, then free per frame. */
    const val ENV_F = """#version 300 es
precision highp float; precision highp int;
in vec2 vP; out vec4 o; uniform int uKind; uniform int uThumb;
const float PI=3.14159265;
float hash(vec3 p){ uvec3 q=uvec3(ivec3(floor(p)))*uvec3(1597334673u,3812015801u,2798796415u); uint n=(q.x^q.y^q.z)*1597334673u; n^=n>>15; n*=2246822519u; n^=n>>13; return float(n)/4294967295.0; }
float noise(vec3 p){ vec3 i=floor(p),f=fract(p); f=f*f*f*(f*(f*6.0-15.0)+10.0);
  return mix(mix(mix(hash(i),hash(i+vec3(1,0,0)),f.x),mix(hash(i+vec3(0,1,0)),hash(i+vec3(1,1,0)),f.x),f.y),
             mix(mix(hash(i+vec3(0,0,1)),hash(i+vec3(1,0,1)),f.x),mix(hash(i+vec3(0,1,1)),hash(i+vec3(1,1,1)),f.x),f.y),f.z); }
float fbm(vec3 p,int n){ float a=0.5,s=0.0; for(int i=0;i<n;i++){ s+=a*noise(p); p=p*2.03+17.1; a*=0.5; } return s; }
float ridged(vec3 p,int n){ float a=0.5,s=0.0; for(int i=0;i<n;i++){ float v=1.0-abs(2.0*noise(p)-1.0); s+=a*v*v; p=p*2.07+9.7; a*=0.5; } return s; }
float stars(vec3 d,float dens){ vec3 p=d*170.0; vec3 i=floor(p); float h=hash(i); if(h<dens) return 0.0;
  vec3 c=i+0.3+0.4*vec3(hash(i+7.0),hash(i+13.0),hash(i+29.0)); float r=length(p-c); return (1.0-smoothstep(0.0,0.38,r))*(0.25+0.75*hash(i+41.0)); }

vec3 lakeSky(vec3 d){
  vec3 sun=normalize(vec3(0.28,0.07,-1.0)); float y=max(d.y,0.0); float sd=max(dot(d,sun),0.0);
  vec3 c=mix(vec3(0.94,0.63,0.46),vec3(0.50,0.50,0.66),smoothstep(0.0,0.22,y));
  c=mix(c,vec3(0.15,0.22,0.42),smoothstep(0.12,0.75,y));
  c+=vec3(1.0,0.55,0.25)*(pow(sd,7.0)*0.28+pow(sd,60.0)*0.35);
  vec3 q=vec3(d.xz/(y+0.16),0.0)*1.1; float cl=smoothstep(0.50,0.80,fbm(vec3(q.x*0.7,q.y*1.5,3.0),6));
  vec3 cc=mix(vec3(0.60,0.50,0.60),vec3(1.0,0.76,0.60),pow(sd,2.0));
  c=mix(c,cc,cl*0.62*smoothstep(0.02,0.18,y));
  return c+stars(d,0.9975)*smoothstep(0.45,0.9,y)*0.6;
}
vec3 lakeLand(vec3 d){
  vec3 c=lakeSky(d); vec2 a=normalize(d.xz); float e=d.y/length(d.xz); float az=atan(d.x,-d.z);
  for(int i=0;i<4;i++){
    float f=float(i); vec3 p=vec3(a*(2.2+f*1.5),f*11.3);
    float h=(0.30-f*0.065)*ridged(p,7)*(0.6+0.7*noise(vec3(a*1.3,f*5.0)));
    if(i==0) h+=0.21*exp(-pow((az+0.42)*2.9,2.0))*(0.86+0.22*ridged(p*2.5,5));
    if(i==3) h=0.018+0.028*noise(vec3(a*9.0,2.0))+0.016*abs(fract(az*90.0+noise(vec3(a*60.0,1.0)))-0.5)*noise(vec3(a*170.0,4.0))*2.0;
    float w=0.0012; float m=1.0-smoothstep(h-w,h+w,e);
    float tex=ridged(vec3(a*(9.0+f*3.0),e*9.0+f*4.0),6);
    vec3 rock=mix(vec3(0.46,0.40,0.53),vec3(0.07,0.10,0.14),f/3.0)*(0.62+0.65*tex);
    if(i<2){ float sn=smoothstep(0.11+0.04*f,0.20,e+0.09*(tex-0.5)); rock=mix(rock,vec3(0.97,0.79,0.76)*(0.55+0.65*tex),sn*0.85); }
    float haze=(1.0-f/3.4)*0.42+0.30*exp(-e*28.0)*(1.0-f/3.2);
    c=mix(c,mix(rock,vec3(0.87,0.64,0.58),haze),m);
  }
  return c;
}
vec3 lake(vec3 d){
  if(d.y>=0.0) return lakeLand(d);
  float t=1.0/max(-d.y,0.004); vec2 p=d.xz*t; float k=min(1.0,9.0/t);
  vec2 n=vec2(noise(vec3(p*vec2(2.2,6.0),1.0))-0.5,noise(vec3(p*vec2(2.2,6.0),8.0))-0.5)*0.10*k+(vec2(fbm(vec3(p*0.6,2.0),4))-0.47)*0.05;
  vec3 r=normalize(vec3(d.x+n.x,-d.y+0.004+abs(n.y)*0.5,d.z+n.y)); float fr=0.30+0.62*pow(1.0-(-d.y),3.0);
  return mix(vec3(0.03,0.07,0.11),lakeLand(r)*0.92,fr);
}
vec3 moon(vec3 d){
  vec3 c=vec3(0.004,0.005,0.009)+stars(d,0.9945)*vec3(0.95,0.97,1.0);
  float mw=exp(-pow(dot(d,normalize(vec3(0.5,0.55,0.4)))*3.6,2.0)); c+=mw*fbm(d*5.0,6)*vec3(0.10,0.10,0.14);
  vec3 ed=normalize(vec3(-0.34,0.44,-1.0)); float R=0.125; vec3 er=normalize(cross(vec3(0,1,0),ed)), eu=cross(ed,er);
  vec2 q=vec2(dot(d,er),dot(d,eu))/R; float q2=dot(q,q);
  if(dot(d,ed)>0.0){
    if(q2<1.0){ vec3 n=vec3(q,sqrt(1.0-q2)); float l=max(dot(n,normalize(vec3(-0.75,0.35,0.55))),0.0);
      float land=smoothstep(0.50,0.56,fbm(n*2.1+3.0,6)); float cl=smoothstep(0.48,0.72,fbm(n*vec3(2.5,4.5,2.5)+9.0,6));
      vec3 e=mix(vec3(0.04,0.16,0.42),vec3(0.20,0.30,0.14),land); e=mix(e,vec3(0.95),cl); e+=vec3(0.15,0.35,0.8)*pow(1.0-n.z,3.0);
      c=mix(c,e*l*1.25,1.0-smoothstep(0.985,1.0,sqrt(q2))); }
    else c+=vec3(0.2,0.45,1.0)*exp(-(sqrt(q2)-1.0)*22.0)*0.35*max(0.0,dot(normalize(q),vec2(-0.85,0.45))+0.35);
  }
  vec2 a=normalize(d.xz); float el=d.y/length(d.xz); float h1=0.085*fbm(vec3(a*2.6,4.0),6)-0.005; float h2=0.05*fbm(vec3(a*5.0,9.0),6)-0.03;
  if(el<h1){ float s=fbm(vec3(a*18.0,el*40.0),5); c=vec3(0.36,0.355,0.35)*(0.35+0.8*s)*(0.6+3.5*max(el,0.0)); }
  if(el<h2){ float t=1.6/max(0.035-el,0.02); vec2 p=a*t; float g=fbm(vec3(p*1.4,1.0),7); float gx=fbm(vec3(p*1.4+vec2(0.05,0.02),1.0),7);
    float cr=0.0; for(int i=0;i<3;i++){ float sc=0.45*pow(2.3,float(i)); vec2 u=p*sc; vec2 id=floor(u); vec2 c0=id+0.35+0.3*vec2(hash(vec3(id,float(i))),hash(vec3(id,float(i)+5.0)));
      float rr=0.12+0.18*hash(vec3(id,float(i)+9.0)); vec2 v=(u-c0)/rr; float r=length(v); if(r<1.4) cr+=(r<1.0? dot(v,vec2(0.8,-0.5))*0.5*r : (1.4-r)*0.35)*(1.0/(1.0+0.4*float(i))); }
    float det=exp(-t*0.035); c=vec3(0.42,0.415,0.405)*(0.50+0.55*g+((g-gx)*5.0+cr*0.40)*det); }
  return c;
}
vec3 dunes(vec3 d){
  float y=max(d.y,0.0); vec3 sun=normalize(vec3(-0.45,0.16,-1.0)); float sd=max(dot(d,sun),0.0);
  vec3 c=mix(vec3(0.99,0.83,0.71),vec3(0.63,0.74,0.86),smoothstep(0.0,0.35,y)); c=mix(c,vec3(0.30,0.47,0.72),smoothstep(0.2,0.95,y));
  c+=vec3(1.0,0.75,0.5)*(pow(sd,10.0)*0.22+pow(sd,900.0)*0.9);
  c=mix(c,vec3(1.0,0.93,0.88),0.5*smoothstep(0.52,0.85,fbm(vec3(d.xz/(y+0.2)*vec2(0.5,1.6),5.0),6))*smoothstep(0.03,0.25,y));
  vec2 a=normalize(d.xz); float el=d.y/length(d.xz);
  for(int i=0;i<5;i++){ float f=float(i); float base=0.045-f*f*0.028; float amp=0.055+f*0.028; vec3 q=vec3(a*(3.4-f*0.45),f*7.7);
    float n=noise(q); float h=base+amp*(1.0-abs(2.0*n-1.0))*0.8+0.01*noise(q*3.0);
    float m=1.0-smoothstep(h-0.0012,h+0.0012,el); float dep=h-el; float n2=noise(q+vec3(a.y,-a.x,0.0)*0.06);
    float lit=0.5+0.5*clamp((n-n2)*26.0,-1.0,1.0); float crest=exp(-dep*(26.0-3.0*f));
    float rip=sin((dep*(260.0-40.0*f)+6.0*noise(vec3(a*22.0,dep*20.0)))*1.0)*0.018*smoothstep(1.0,3.0,f);
    vec3 s=mix(vec3(0.60,0.45,0.43),vec3(0.97,0.80,0.67),clamp(lit*0.62+crest*0.38+rip*4.0,0.0,1.0));
    s+=(hash(vec3(gl_FragCoord.xy,f))-0.5)*0.018; c=mix(c,mix(s,vec3(0.97,0.82,0.72),(1.0-f/4.0)*0.55),m); }
  return c;
}
// Stationary beach panorama: a ground plane, shoreline and ocean horizon.
vec3 beach(vec3 d){
  float y=max(d.y,0.0);
  vec3 sun=normalize(vec3(-0.62,0.30,-1.0));
  float sd=max(dot(sun,d),0.0);
  vec3 sky=mix(vec3(0.85,0.86,0.78),vec3(0.23,0.54,0.73),smoothstep(0.0,0.7,y));
  sky+=vec3(0.7,0.42,0.15)*(0.21*pow(sd,14.0)+0.9*pow(sd,1100.0));
  if(d.y>=0.0){
    float cl=smoothstep(0.53,0.76,fbm(vec3(d.xz/(y+0.18)*1.7,8.0),5));
    return mix(sky,vec3(0.94,0.91,0.84),cl*0.66*smoothstep(0.01,0.15,y));
  }
  float t=1.55/max(-d.y,0.0008);
  vec2 p=d.xz*t;
  float shore=-5.2+0.7*sin(p.x*0.22)+0.3*sin(p.x*0.71);
  float wet=shore-p.y;
  float fadeDetail=exp(-t*0.025);
  float grain=noise(vec3(p*20.0,4.0));
  vec3 sand=vec3(0.78,0.65,0.46)*(0.90+0.20*grain*fadeDetail);
  sand=mix(sand,vec3(0.54,0.43,0.28),smoothstep(-2.0,0.1,wet)*0.65);
  float wave=sin(p.y*2.8+0.6*sin(p.x*0.55))+0.3*sin(p.y*7.1+p.x*0.6);
  vec3 water=mix(vec3(0.20,0.58,0.57),vec3(0.025,0.23,0.33),smoothstep(0.0,22.0,wet));
  water+=vec3(0.10,0.15,0.12)*wave*0.22*fadeDetail;
  water=mix(water,sky,0.40*pow(1.0+d.y,5.0));
  float foam=exp(-abs(wet-0.20-0.22*wave)*3.1)*0.8;
  foam+=0.20*pow(max(0.0,wave),5.0)*exp(-max(wet,0.0)*0.6);
  vec3 c=mix(sand,water,smoothstep(-0.12,0.44,wet));
  c=mix(c,vec3(0.92,0.93,0.84),clamp(foam,0.0,0.9));
  return mix(c,sky, smoothstep(100.0,650.0,t));
}
// Architectural scenes use analytic room intersections, not frame-by-frame ray marching.
float rectMask(vec2 p, vec2 lo, vec2 hi) {
  vec2 a=smoothstep(lo-vec2(0.008),lo+vec2(0.008),p);
  vec2 b=1.0-smoothstep(hi-vec2(0.008),hi+vec2(0.008),p);
  return a.x*a.y*b.x*b.y;
}
// Analytic solid boxes baked into the loft panorama, with shaded faces.
void loftBox(vec3 ro,vec3 rd,vec3 lo,vec3 hi,vec3 material,inout float depth,inout vec3 color){
  vec3 a=(lo-ro)/rd,b=(hi-ro)/rd;
  vec3 nearT=min(a,b),farT=max(a,b);
  float t=max(nearT.x,max(nearT.y,nearT.z));
  float end=min(farT.x,min(farT.y,farT.z));
  if(t>0.0 && t<end && t<depth){
    depth=t;
    vec3 p=ro+rd*t;
    float light=nearT.y>=max(nearT.x,nearT.z)?1.0:(nearT.x>nearT.z?0.72:0.86);
    color=material*light*(0.95+0.10*noise(p*19.0));
  }
}
vec3 interior(vec3 d, bool theater){
  vec3 ro=vec3(0.0,1.55,0.0);
  vec3 boxLo=vec3(-5.5,0.0,-7.5), boxHi=vec3(5.5,3.6,5.0);
  vec3 safeD=vec3(abs(d.x)<0.0001?0.0001:d.x,abs(d.y)<0.0001?0.0001:d.y,abs(d.z)<0.0001?0.0001:d.z);
  vec3 t=max((boxLo-ro)/safeD,(boxHi-ro)/safeD);
  float hit=min(t.x,min(t.y,t.z));
  vec3 p=ro+d*hit;
  bool floorHit=t.y<=t.x && t.y<=t.z && d.y<0.0;
  bool ceilHit=t.y<=t.x && t.y<=t.z && d.y>=0.0;
  bool front=t.z<=t.x && t.z<=t.y && d.z<0.0;
  bool side=t.x<t.y && t.x<t.z;
  vec3 c;
  if(floorHit){
    float fine=noise(vec3(p.x*1.5,p.z*22.0,7.0));
    float seam=smoothstep(0.015,0.032,min(fract(p.x*2.4),1.0-fract(p.x*2.4)));
    float daylight=exp(-0.10*dot(p.xz-vec2(-2.4,-3.0),p.xz-vec2(-2.4,-3.0)));
    if(theater) {
      c=vec3(0.045,0.048,0.058)*(0.7+0.25*fine);
      float aisle=1.0-smoothstep(0.025,0.055,abs(abs(p.x)-2.85));
      c+=vec3(0.16,0.095,0.035)*aisle*0.7;
    } else {
      c=vec3(0.38,0.29,0.21)*(0.78+0.34*fine)*(0.8+0.2*seam);
      c*=0.75+0.45*daylight;
    }
  } else if(ceilHit){
    c=theater?vec3(0.055,0.061,0.075):vec3(0.68,0.70,0.68);
    float line=1.0-smoothstep(0.028,0.07,abs(abs(p.x)-3.9));
    float ends=rectMask(p.xz,vec2(-5.0,-6.5),vec2(5.0,3.9));
    c+=line*ends*(theater?vec3(0.24,0.16,0.07):vec3(0.26,0.24,0.19));
    c*=0.85+0.15*noise(p*0.9);
    if(!theater){
      float skylight=rectMask(p.xz,vec2(-1.9,-5.7),vec2(1.9,-1.8));
      float beam=1.0-smoothstep(0.035,0.08,abs(p.x));
      c=mix(c,mix(vec3(0.46,0.65,0.77),vec3(0.14,0.12,0.10),beam),skylight);
    }
  } else {
    float u=side?p.z:p.x;
    vec2 uv=vec2(u,p.y);
    float lower=smoothstep(0.05,0.18,p.y);
    float upper=1.0-smoothstep(3.38,3.60,p.y);
    if(theater){
      float slat=smoothstep(0.07,0.16,fract(u*4.0));
      c=vec3(0.075,0.087,0.11)*(0.66+0.34*slat)*(0.7+0.3*lower*upper);
      c+=vec3(0.22,0.12,0.045)*exp(-abs(p.y-0.18)*18.0)*0.7;
      if(front){
        float frame=rectMask(uv,vec2(-4.5,0.48),vec2(4.5,3.18));
        float inset=rectMask(uv,vec2(-4.28,0.67),vec2(4.28,2.99));
        c=mix(c,vec3(0.032,0.038,0.05),frame);
        c=mix(c,vec3(0.075,0.084,0.10),inset);
      }
    } else {
      c=vec3(0.64,0.57,0.49)*(0.78+0.22*lower*upper);
      c*=0.96+0.04*noise(p*13.0);
      if(front || side){
        float window=rectMask(uv,vec2(-4.7,0.42),vec2(4.4,3.25));
        vec3 landscape=beach(normalize(vec3(d.x,(p.y-1.55)*0.13,d.z)));
        landscape=mix(landscape,vec3(0.78,0.82,0.82),0.20);
        float mullion=1.0-smoothstep(0.016,0.055,abs(fract((u+4.5)/2.1)-0.5)*2.1);
        float crossbar=1.0-smoothstep(0.02,0.06,abs(p.y-1.82));
        landscape=mix(landscape,vec3(0.12,0.15,0.17),max(mullion,crossbar));
        c=mix(c,landscape,window);
      } else {
        float slat=smoothstep(0.035,0.10,fract(u*3.8));
        float panel=rectMask(uv,vec2(-5.0,0.3),vec2(4.6,3.22));
        c=mix(c,vec3(0.30,0.22,0.16)*(0.76+0.24*slat),panel);
      }
    }
  }
  if(!theater){
    float depth=hit;
    // Sofa base, backrest, arms and cushions on the left.
    loftBox(ro,safeD,vec3(-4.5,0.12,-4.9),vec3(-1.4,0.52,-3.8),vec3(0.53,0.45,0.35),depth,c);
    loftBox(ro,safeD,vec3(-4.5,0.52,-4.95),vec3(-1.4,1.12,-4.62),vec3(0.69,0.60,0.49),depth,c);
    loftBox(ro,safeD,vec3(-4.5,0.52,-4.62),vec3(-4.17,0.82,-3.8),vec3(0.62,0.53,0.43),depth,c);
    loftBox(ro,safeD,vec3(-1.73,0.52,-4.62),vec3(-1.4,0.82,-3.8),vec3(0.62,0.53,0.43),depth,c);
    for(int i=0;i<3;i++){
      float x=-4.12+float(i)*0.79;
      loftBox(ro,safeD,vec3(x,0.52,-4.57),vec3(x+0.75,0.65,-3.83),vec3(0.74,0.66,0.55),depth,c);
    }
    // Low wood table on the right, with four legs.
    loftBox(ro,safeD,vec3(1.55,0.52,-4.85),vec3(3.65,0.65,-3.9),vec3(0.49,0.30,0.16),depth,c);
    for(int i=0;i<4;i++){
      float x=1.67+float(i%2)*1.73;
      float z=-4.73+float(i/2)*0.58;
      loftBox(ro,safeD,vec3(x,0.0,z),vec3(x+0.12,0.52,z+0.12),vec3(0.22,0.15,0.10),depth,c);
    }
  }
  return c;
}
void main(){
  vec3 d;
  if(uThumb==1) d=normalize(vec3(vP.x*0.9,0.14-vP.y*0.62,-1.0));
  else { float az=vP.x*PI, el=vP.y*PI*0.5; d=vec3(sin(az)*cos(el),sin(el),-cos(az)*cos(el)); }
  vec3 c = uKind==5?interior(d,true):uKind==4?interior(d,false):beach(d);
  c = c/(1.0+max(c-0.85,0.0)); // soften highlights
  c += (hash(vec3(gl_FragCoord.xy,3.0))-0.5)/170.0; // break up color banding
  o = vec4(clamp(c*(uKind==1?1.0:0.86),0.0,1.0),1.0);
}"""
}
