#version 330
// Separable Gaussian at quarter resolution; the original framebuffer is never a draw attachment.
uniform sampler2D Scene;
layout(std140) uniform Glass {
    vec4 Frame;    // framebuffer size, physical design pixel, physical sigma
    vec4 Box;
    vec4 Optics;
    vec4 Cursor;
    vec4 PreviewBox;       // top-left and size in physical px
    vec4 PreviewControl;   // physical radius, enabled, reserved, reserved
};
in vec2 texCoord;
out vec4 fragColor;
void main() {
#ifdef HORIZONTAL
    vec2 axis = vec2(1.0 / Frame.x, 0.0);
#else
    vec2 axis = vec2(0.0, 1.0 / Frame.y);
#endif
    // Seventeen samples cover +/-2.8 sigma. Filtering fills fractional sample positions.
    vec2 stepUV = axis * max(Frame.w, 0.1) * 0.35;
    vec3 sum = texture(Scene, texCoord).rgb;
    float weight = 1.0;
    for (int i = 1; i <= 8; ++i) {
        float t = float(i) * 0.35;
        float g = exp(-0.5 * t*t);
        vec2 delta = float(i)*stepUV;
        sum += g * (texture(Scene, texCoord-delta).rgb + texture(Scene, texCoord+delta).rgb);
        weight += 2.0*g;
    }
    fragColor = vec4(sum/weight, 1.0);
}
