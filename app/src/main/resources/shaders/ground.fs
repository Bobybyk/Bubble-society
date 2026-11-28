#version 120

// Sol et murs dessinés sans texture, à partir de la position de la tuile dans le monde, pour que
// les motifs se raccordent d'une tuile à l'autre.
//   cell.xy = coordonnées de la tuile (y vers le bas), cell.z = 0 sol, 1 mur
//   cell.w  = PV du mur entre 0 et 1 (mur), temps en secondes (sol)
//   zone    = couleur du type de zone sous la tuile, a = 0 hors zone
uniform vec4 cell;
uniform vec4 zone;

varying vec2 tex_coords;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), u.x),
               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x), u.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p *= 2.03;
        a *= 0.5;
    }
    return v;
}

vec3 ground(vec2 w) {
    // terre claire avec des plaques plus sombres et des petits cailloux
    float n = fbm(w * 0.18);
    vec3 c = mix(vec3(0.78, 0.75, 0.67), vec3(0.85, 0.82, 0.75), smoothstep(0.25, 0.75, n));
    c *= 0.975 + 0.05 * noise(w * 6.0);
    vec2 g = fract(w * 3.0);
    float pebble = step(0.97, hash(floor(w * 3.0))) * (1.0 - smoothstep(0.12, 0.2, length(g - 0.5)));
    c = mix(c, vec3(0.62, 0.58, 0.52), pebble * 0.45);
    // quadrillage très discret pour garder les repères de construction
    vec2 e = min(fract(w), 1.0 - fract(w));
    float line = 1.0 - smoothstep(0.0, 0.03, min(e.x, e.y));
    return c * (1.0 - 0.06 * line);
}

vec3 floorStones(vec2 w, vec3 tint, float t) {
    // dalles de 2 x 2 par tuile, joints sombres, teinte du type de zone qui respire
    vec2 s = w * 2.0;
    vec2 f = fract(s);
    float joint = 1.0 - smoothstep(0.03, 0.08, min(min(f.x, 1.0 - f.x), min(f.y, 1.0 - f.y)));
    float v = hash(floor(s));
    vec3 stone = vec3(0.86, 0.86, 0.84) * (0.92 + 0.1 * v) * (0.95 + 0.07 * noise(w * 5.0));
    float pulse = 0.5 + 0.5 * sin(t * 1.6 + (w.x + w.y) * 0.25);
    vec3 c = mix(stone, tint, 0.2 + 0.1 * pulse);
    return c * (1.0 - 0.15 * joint);
}

vec3 wall(vec2 w, float hp) {
    // briques décalées une rangée sur deux, 2 par tuile en largeur, 4 rangées par tuile
    vec2 b = vec2(w.x * 2.0, w.y * 4.0);
    float row = floor(b.y);
    b.x += mod(row, 2.0) * 0.5;
    vec2 id = floor(b);
    vec2 f = fract(b);
    float mortar = 1.0 - smoothstep(0.04, 0.1, min(min(f.x, 1.0 - f.x), (min(f.y, 1.0 - f.y)) * 0.5 + 0.02));
    float v = hash(id);
    vec3 brick = mix(vec3(0.47, 0.47, 0.52), vec3(0.60, 0.58, 0.60), v);
    brick *= 0.92 + 0.12 * noise(w * 9.0);
    // lumière en haut de chaque brique, ombre en bas
    brick *= 1.0 + 0.12 * (1.0 - f.y) - 0.1 * f.y;
    vec3 c = mix(brick, vec3(0.25, 0.25, 0.28), mortar);

    // fissures : plus le mur est abîmé, plus les lignes de bruit deviennent larges et nombreuses
    float dmg = 1.0 - hp;
    float crack = abs(fbm(w * 1.7 + 7.3) - 0.5);
    float crack2 = abs(fbm(w * 3.1 - 2.1) - 0.5);
    float k = smoothstep(dmg * 0.05, 0.0, crack) * step(0.15, dmg)
            + smoothstep(dmg * 0.03, 0.0, crack2) * step(0.5, dmg);
    c = mix(c, vec3(0.1, 0.09, 0.1), clamp(k, 0.0, 1.0));
    // un mur très abîmé noircit et rougeoie
    c = mix(c, c * vec3(0.8, 0.6, 0.55), smoothstep(0.6, 1.0, dmg));
    return c;
}

void main() {
    vec2 w = cell.xy + tex_coords;
    vec3 c;
    if (cell.z > 0.5) {
        c = wall(w, cell.w);
    } else if (zone.a > 0.0) {
        c = floorStones(w, zone.rgb, cell.w);
    } else {
        c = ground(w);
    }
    gl_FragColor = vec4(c, 1.0);
}
