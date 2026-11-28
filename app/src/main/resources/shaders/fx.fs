#version 120

// Effets procéduraux dessinés autour des boules (aucune texture) :
// 0 = ombre portée, 1 = anneau de PV, 2 = bouclier des jaunes, 3 = onde (naissance, mort,
// conversion), 4 = halo maladif des vertes, 5 = éclats d'un mur qui s'effondre,
// 6 = étincelles d'un coup
uniform int mode;
// couleur de l'effet, a = opacité
uniform vec4 color;
// x = valeur (PV restants, avancement de l'onde), y = temps en secondes, z = graine
uniform vec4 params;

varying vec2 tex_coords;

const float PI = 3.14159265;

void main() {
    vec2 p = tex_coords * 2.0 - 1.0;
    float d = length(p);
    float a = 0.0;
    vec3 rgb = color.rgb;

    if (mode == 0) {
        // ombre douce
        a = 1.0 - smoothstep(0.15, 1.0, d);
    } else if (mode == 1) {
        // anneau de PV : piste sombre, puis arc dans le sens horaire depuis midi
        float ring = smoothstep(0.84, 0.87, d) * (1.0 - smoothstep(0.95, 0.98, d));
        float ang = atan(p.x, -p.y) / (2.0 * PI) + 0.5;
        float filled = step(ang, params.x);
        rgb = mix(vec3(0.08, 0.08, 0.12), color.rgb, filled);
        a = ring * mix(0.15, 1.0, filled);
    } else if (mode == 2) {
        // bouclier : anneau doré à tirets qui tourne, plus une lueur
        float ang = atan(p.y, p.x);
        float dash = smoothstep(-0.2, 0.2, sin(ang * 10.0 + params.y * 2.5));
        float ring = smoothstep(0.80, 0.85, d) * (1.0 - smoothstep(0.93, 0.98, d));
        float glow = (1.0 - smoothstep(0.75, 1.0, d)) * smoothstep(0.6, 0.8, d) * 0.35;
        a = max(ring * mix(0.35, 1.0, dash), glow);
    } else if (mode == 3) {
        // onde qui s'élargit et s'efface
        float r = params.x;
        float w = mix(0.25, 0.04, r);
        a = (1.0 - smoothstep(0.0, w, abs(d - r))) * (1.0 - r);
    } else if (mode == 4) {
        // halo maladif qui palpite, avec de petites bulles qui montent
        float pulse = 0.55 + 0.45 * sin(params.y * 4.0);
        a = (1.0 - smoothstep(0.55, 1.0, d)) * smoothstep(0.45, 0.7, d) * pulse;
        for (int i = 0; i < 3; i++) {
            float fi = float(i);
            float t = fract(params.y * 0.6 + fi * 0.33);
            vec2 c = vec2(sin(fi * 2.4 + params.x * 6.28) * 0.55, -0.3 + t * 1.2);
            float b = 1.0 - smoothstep(0.05, 0.09, length(p - c));
            a = max(a, b * (1.0 - t));
        }
    }
    else if (mode == 5) {
        // éclats carrés qui partent du centre en tournant, plus un nuage de poussière
        float r = params.x;
        float fade = 1.0 - r;
        a = (1.0 - smoothstep(0.0, 0.6 + 0.4 * r, d)) * 0.5 * fade * fade;
        rgb = vec3(0.62, 0.63, 0.65);
        for (int i = 0; i < 9; i++) {
            float fi = float(i);
            float h1 = fract(sin((fi + params.z) * 12.9898) * 43758.5453);
            float h2 = fract(sin((fi + params.z) * 78.233) * 43758.5453);
            float ang = 6.2832 * (fi / 9.0 + 0.1 * h1);
            vec2 dir = vec2(cos(ang), sin(ang));
            vec2 c = dir * (0.12 + 0.75 * (1.0 - (1.0 - r) * (1.0 - r)) * (0.6 + 0.4 * h2));
            float rot = (h1 - 0.5) * 10.0 * r;
            vec2 q = p - c;
            q = vec2(cos(rot) * q.x - sin(rot) * q.y, sin(rot) * q.x + cos(rot) * q.y);
            float size = (0.09 + 0.07 * h2) * (1.0 - 0.6 * r);
            if (max(abs(q.x), abs(q.y)) < size) {
                rgb = mix(vec3(0.30, 0.31, 0.33), vec3(0.55, 0.56, 0.58), h2);
                a = fade;
            }
        }
    }
    else if (mode == 6) {
        // étincelles : traits courts qui jaillissent du point d'impact, plus un éclair au centre
        float r = params.x;
        float fade = 1.0 - r;
        a = (1.0 - smoothstep(0.0, 0.35, d)) * (1.0 - smoothstep(0.0, 0.35, r));
        for (int i = 0; i < 10; i++) {
            float fi = float(i);
            float h1 = fract(sin((fi + params.z) * 12.9898) * 43758.5453);
            float h2 = fract(sin((fi + params.z) * 78.233) * 43758.5453);
            float ang = 6.2832 * (fi / 10.0 + 0.08 * h1);
            vec2 dir = vec2(cos(ang), sin(ang));
            float head = (0.25 + 0.7 * h2) * (1.0 - (1.0 - r) * (1.0 - r));
            float tail = max(0.0, head - 0.22);
            float along = dot(p, dir);
            float across = abs(dot(p, vec2(-dir.y, dir.x)));
            if (along > tail && along < head && across < 0.045) {
                a = max(a, fade);
            }
        }
        rgb = mix(color.rgb, vec3(1.0), 0.35 * fade);
    }
    gl_FragColor = vec4(rgb, a * color.a);
}
