// Disalin dari LiquidGlass.zip (pill aktif / lensa kaca). Perubahan dari aslinya ditandai "[Mivio]".
package com.alterlist.app.pill

/** Shader kaca, dipindahkan dari versi WebGL. Koordinat dalam dp, titik (0,0) di kiri atas. */
internal object PillShader {

    const val VERTEX = """
attribute vec2 a;
void main(){gl_Position=vec4(a,0,1);}
"""

    const val FRAGMENT = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D t;uniform vec2 size,c,hs;uniform float dpr,p;

// jarak ke tepi pill
float sd(vec2 q){
  float r=hs.y;vec2 d=abs(q-c)-vec2(max(hs.x-r,0.),0.);d.x=max(d.x,0.);
  return length(d)-r;
}
// latar + tepi bar, ikut dibiaskan
vec3 env(vec2 q){
  vec2 a=abs(q-size*.5)-vec2(size.x*.5-32.,0.);a.x=max(a.x,0.);
  float b=length(a)-32.;
  float v=mix(.095,.02,smoothstep(-1.,1.,b))+.6*exp(-b*b/1.5);
  vec3 col=vec3(v);
  float y=abs(q.y-size.y*.5)-23.;
  col+=exp(-y*y/7.)*(.07+.05*sin(q.x*.11))*vec3(1.,.95,.9);
  return col;
}
vec3 spectrum(float x){return clamp(1.5-abs(4.*x-vec3(1.,2.,3.)),0.,1.);}
float hash(vec2 v){return fract(sin(dot(v,vec2(12.9898,78.233)))*43758.5453);}
vec4 tx(vec2 q){return texture2D(t,q/size);}
void main(){
  vec2 q=vec2(gl_FragCoord.x/dpr,size.y-gl_FragCoord.y/dpr);
  float d=sd(q),in_=clamp(.5-d*dpr,0.,1.);
  vec4 out_=tx(q);
  if(in_>0.){
    vec2 nm=normalize(vec2(sd(q+vec2(.5,0))-sd(q-vec2(.5,0)),sd(q+vec2(0,.5))-sd(q-vec2(0,.5)))+1e-5);
    float P=clamp(p,0.,1.);
    // normal 3D kubah kaca
    float t=1.-clamp(-d/(hs.y*.8),0.,1.);
    vec3 n=normalize(vec3(nm*t,sqrt(max(1.-t*t,.02))));
    float NdotR=n.z;
    vec2 disp=-n.xy*t*(1.+25.*P);
    // riak cair
    disp+=vec2(sin(q.y*.16+c.x*.11),sin(q.x*.13+c.x*.09))*1.6*P*t;
    float scatter=pow(1.-NdotR,2.)*1.6;
    vec3 acc=vec3(0.),wsum=vec3(0.);
    for(int i=0;i<20;i++){
      float wl=float(i)/19.;
      vec2 j=(vec2(hash(q+float(i)),hash(q.yx+float(i)*7.))-.5)*scatter;
      vec2 s=c+(q-c)/(1.04+.08*P)+disp*wl*1.7+j;
      vec4 m=tx(s);
      vec3 w=spectrum(wl);
      acc+=(env(s)*(1.-m.a)+m.rgb)*w;wsum+=w;
    }
    vec3 col=acc/wsum;
    float fres=pow(1.-NdotR,5.);
    col*=1.+fres;
    col=min(col,1.);
    col=1.-abs(col+fres*.5-1.);                       // tepi kaca
    col+=.045*(1.-smoothstep(-hs.y,hs.y,q.y-c.y));    // gradasi halus
    float lt=max(dot(nm,normalize(vec2(.75,.65))),0.), lt2=max(dot(nm,normalize(vec2(-.75,-.65))),0.);
    col+=(1.-smoothstep(.4,1.5,-d))*(.16+.72*pow(lt,2.)+.45*pow(lt2,3.));
    out_=mix(out_,vec4(clamp(col,0.,1.),1.),in_);
  }
  gl_FragColor=out_;
}
"""
}
