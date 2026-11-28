#version 120

uniform sampler2D sampler;
// teinte des boules vertes et jaunes : rgb = couleur, a = force (0 = texture d'origine)
uniform vec4 tint;

varying vec2 tex_coords;

void main() {
    vec4 c = texture2D(sampler, tex_coords);
    float luma = dot(c.rgb, vec3(0.299, 0.587, 0.114));
    vec3 tinted = clamp(luma * 1.8 * tint.rgb, 0.0, 1.0);
    gl_FragColor = vec4(mix(c.rgb, tinted, tint.a), c.a);
}