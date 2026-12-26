#version 330
// Raw, immutable pre-UI scene. All coordinates in actual framebuffer pixels, top-left origin.
uniform sampler2D Scene;
layout(std140) uniform Glass {
    vec4 Frame;
    vec4 Box;       // editor viewport
    vec4 Optics;    // projected world rectangle
    vec4 Cursor;    // matte background RGB
    vec4 PreviewBox;
    vec4 PreviewControl;
};
in vec2 texCoord;
out vec4 fragColor;
void main(){
    vec2 p=vec2(texCoord.x,1.0-texCoord.y)*Frame.xy;
    vec2 uv=(p-Optics.xy)/Optics.zw;
    bool inside=all(greaterThanEqual(p,Box.xy))&&all(lessThan(p,Box.xy+Box.zw));
    bool world=all(greaterThanEqual(uv,vec2(0.0)))&&all(lessThan(uv,vec2(1.0)));
    vec3 matte=Cursor.rgb+vec3(0.026,0.030,0.044)*(1.0-texCoord.y);
    vec3 rgb=inside && world ? texture(Scene,vec2(uv.x,1.0-uv.y)).rgb : matte;
    fragColor=vec4(rgb,1.0);
}
