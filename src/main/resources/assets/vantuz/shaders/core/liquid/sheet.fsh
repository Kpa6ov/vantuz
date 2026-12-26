#version 330
uniform sampler2D Scene;       // sharp world, pre-GUI
uniform sampler2D SoftScene;   // filtered scene, or original when blur == 0
layout(std140) uniform Glass {
    vec4 Frame;                // framebuffer width, height; physical design px; blur sigma
    vec4 Box;                  // upper-left xy and size in physical px
    vec4 Optics;               // physical radius, density, highlight amount, lens amount
    vec4 Cursor;               // upper-left cursor xy, material, preview light
    vec4 PreviewBox;       // top-left and size in physical px
    vec4 PreviewControl;   // physical radius, enabled, reserved, reserved
};
in vec2 texCoord;
out vec4 fragColor;
float roundedBox(vec2 p, vec2 halfExtent, float radius) {
    vec2 q=abs(p)-(halfExtent-radius);
    return length(max(q,0.0))+min(max(q.x,q.y),0.0)-radius;
}
void main() {
    // GPU texture origin is bottom-left; reference and logical GUI coordinates are top-left.
    vec2 frag=vec2(gl_FragCoord.x,Frame.y-gl_FragCoord.y);
    vec2 local=frag-Box.xy, halfSize=Box.zw*0.5, p=local-halfSize;
    float unit=max(Frame.z,0.01);
    float d=roundedBox(p,halfSize,Optics.x);
    float coverage=1.0-smoothstep(-0.55,0.55,d);
    float sd=roundedBox(p-vec2(0.0,12.0*unit),halfSize,Optics.x);
    float shade=0.31*exp(-max(sd,0.0)/(12.0*unit));
    if (coverage<=0.0) { fragColor=vec4(0.016,0.035,0.122,shade); return; }

    vec3 rgb=texture(SoftScene,texCoord).rgb;
    float y=dot(rgb,vec3(0.2126,0.7152,0.0722));
    rgb=mix(vec3(y),rgb,1.38);
    // FROST is a broader, denser, slightly milky sheet; GRAPHITE has no diffusion by default.
    float frost=float(abs(Cursor.z-1.0)<0.25);
    vec3 tint=mix(vec3(9.0,17.0,34.0)/255.0,vec3(20.0,33.0,51.0)/255.0,frost);
    if(Cursor.w>0.5 && Cursor.w<1.5) tint+=vec3(.04,.04,.035);
    else if(Cursor.w>1.5) tint*=vec3(.72,.74,.85);
    rgb=mix(rgb,tint,Optics.y);
    vec2 rel=local/max(Box.zw,vec2(1.0));
    float flow=clamp(.65*rel.x+.35*rel.y,0.0,1.0);
    rgb=mix(rgb,vec3(.78,.88,1.0),.078*(1.0-smoothstep(.0,.37,flow)));
    rgb=mix(rgb,vec3(.94,.89,.99),.047*smoothstep(.65,1.0,flow));

    // HTML lens(): an inward shift of 15 design px at the lip, falling quadratically to
    // zero at eight design px. Sampling the sharp world here gives real edge refraction.
    float band=1.0-clamp(-d/(8.0*unit),0.0,1.0);
    if (Optics.w>0.0 && band>0.0) {
        vec2 shift=(1.0-2.0*rel)*15.0*unit*band*band;
        vec2 refracted=texCoord+vec2(shift.x,-shift.y)/Frame.xy;
        rgb=mix(rgb,texture(Scene,refracted).rgb,0.83*band*Optics.w);
    }
    float mouseDistance=length(frag-Cursor.xy)/unit;
    float sheen=max(0.0,1.0-mouseDistance/300.0);
    rgb=mix(rgb,vec3(.89,.96,1.0),.11*sheen*min(1.0,1.5*Optics.z));
    float lip=(1.0-smoothstep(.9*unit,2.1*unit,-d));
    // Rim polarity follows the diagonal highlight of the approved glass, independently of text.
    float spec=clamp(.51+.29*cos(flow*12.566-.28)+.17*cos(flow*6.283),.29,1.0);
    spec=mix(spec,1.0,max(0.0,1.0-mouseDistance/210.0)*Optics.z);
    rgb=mix(rgb,vec3(.87,.93,1.0),lip*spec*min(1.0,.26+Optics.z));
    // Optional live Crosshair preview samples the same completed pre-GUI scene.
    // Aspect-fill its rectangle around the optical center; GUI text/crosshair stays on top.
    // This branch cannot introduce an additional capture, render target or pass.
    if (PreviewControl.y>0.5) {
        vec2 halfPreview=PreviewBox.zw*0.5;
        float pd=roundedBox(frag-PreviewBox.xy-halfPreview,halfPreview,PreviewControl.x);
        if (pd<0.55) {
            float pc=1.0-smoothstep(-0.55,0.55,pd);
            float aspect=(PreviewBox.z/PreviewBox.w)/(Frame.x/Frame.y);
            vec2 crop=vec2(min(1.0,aspect),min(1.0,1.0/aspect));
            vec2 sampleUV=(frag-PreviewBox.xy)/PreviewBox.zw;
            sampleUV=(vec2(sampleUV.x,1.0-sampleUV.y)-0.5)*crop+0.5;
            rgb=mix(rgb,texture(Scene,sampleUV).rgb,pc);
        }
    }
    float alpha=coverage+shade*(1.0-coverage);
    fragColor=vec4((rgb*coverage+vec3(.016,.035,.122)*shade*(1.0-coverage))/max(alpha,.00001),alpha);
}
