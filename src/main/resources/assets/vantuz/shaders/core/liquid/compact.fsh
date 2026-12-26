#version 330
uniform sampler2D Scene;
layout(std140) uniform Glass {
    vec4 Frame;
    vec4 Box;
    vec4 Optics;
    vec4 Cursor;
    vec4 PreviewBox;
    vec4 PreviewControl;
};
in vec2 texCoord;
out vec4 fragColor;
void main(){
    vec3 rgb=texture(Scene,texCoord).rgb;
    float frost=float(abs(Cursor.z-1.0)<0.25);
    float y=dot(rgb,vec3(.2126,.7152,.0722));
    rgb=mix(vec3(y),rgb,1.38);
    vec3 tint=mix(vec3(9.,17.,34.)/255.,vec3(20.,33.,51.)/255.,frost);
    if(Cursor.w>.5 && Cursor.w<1.5)tint+=vec3(.04,.04,.035);
    else if(Cursor.w>1.5)tint*=vec3(.72,.74,.85);
    rgb=mix(rgb,tint,Optics.y);
    fragColor=vec4(clamp(rgb,0.,1.),1.);
}
