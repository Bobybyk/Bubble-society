#version 120

uniform sampler2D sampler;
// teinte des boules vertes et jaunes : rgb = couleur, a = force (0 = texture d'origine)
uniform vec4 tint;
// éclair de couleur (coup reçu, naissance, soin) : rgb = couleur, a = force (0 = aucun)
uniform vec4 flash;
// x = opacité (1 = normale), y = luminosité (1 = normale)
uniform vec4 look;

varying vec2 tex_coords;

void main() {
    vec4 c = texture2D(sampler, tex_coords);
    float luma = dot(c.rgb, vec3(0.299, 0.587, 0.114));
    // le corps des boules a une luminance d'environ 0,23 : on la ramène vers 1 pour garder une couleur vive
    vec3 tinted = clamp(luma * 4.0 * tint.rgb, 0.0, 1.0);
    vec3 rgb = mix(c.rgb, tinted, tint.a);
    rgb = mix(rgb, flash.rgb, flash.a);
    // look vaut (0,0,0,0) quand il n'est pas réglé (tuiles) : on retombe sur les valeurs normales
    float opacity = look.x > 0.0 ? look.x : 1.0;
    float bright = look.y > 0.0 ? look.y : 1.0;
    gl_FragColor = vec4(clamp(rgb * bright, 0.0, 1.0), c.a * opacity);
}
