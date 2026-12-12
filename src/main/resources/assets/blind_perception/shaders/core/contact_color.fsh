#version 150

uniform sampler2D Sampler0;
uniform float Saturation;
in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 source = texture(Sampler0, texCoord);
    float luminance = dot(source.rgb, vec3(0.2126, 0.7152, 0.0722));
    fragColor = vec4(mix(vec3(luminance), source.rgb, Saturation), source.a);
}
