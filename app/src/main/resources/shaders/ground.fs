#version 120

// Sol et murs dessinés sans texture, style industriel sobre : aplats, traits fins.
//   cell.xy = coordonnées de la tuile (y vers le bas), cell.z = 0 sol, 1 mur
//   cell.w  = PV du mur entre 0 et 1 (mur)
//   zone    = couleur du type de zone sous la tuile, a = 0 hors zone
//   hit     = x : éclat du dernier coup reçu par le mur (1 juste après, puis 0)
uniform vec4 cell;
uniform vec4 zone;
uniform vec4 hit;

varying vec2 tex_coords;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

// distance à un segment
float segment(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a;
    vec2 ba = b - a;
    float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
    return length(pa - ba * h);
}

float gridLine(vec2 w, float width) {
    vec2 e = min(fract(w), 1.0 - fract(w));
    return 1.0 - smoothstep(0.0, width, min(e.x, e.y));
}

vec3 ground(vec2 w) {
    // béton gris clair, trait fin à chaque tuile, un peu plus marqué toutes les 5 tuiles
    vec3 c = vec3(0.86, 0.865, 0.87);
    c *= 1.0 - 0.05 * gridLine(w, 0.025);
    c *= 1.0 - 0.07 * gridLine(w / 5.0, 0.006);
    return c;
}

vec3 zoneFloor(vec2 w, vec3 tint) {
    // aplat légèrement teinté par le type de zone, même trame fine
    vec3 c = mix(vec3(0.90, 0.905, 0.91), tint, 0.14);
    return c * (1.0 - 0.05 * gridLine(w, 0.025));
}

vec3 wall(vec2 uv, vec2 id, float hp) {
    // plaque d'acier sombre avec un liseré clair en haut à gauche et sombre en bas à droite
    vec3 c = vec3(0.30, 0.31, 0.33);
    float edge = 0.06;
    if (uv.x < edge || uv.y < edge) {
        c = vec3(0.42, 0.43, 0.45);
    } else if (uv.x > 1.0 - edge || uv.y > 1.0 - edge) {
        c = vec3(0.20, 0.21, 0.22);
    }

    // fissures nettes : de plus en plus de segments à mesure que le mur perd ses PV
    float dmg = 1.0 - hp;
    vec2 origin = vec2(0.3, 0.3) + 0.4 * vec2(hash(id), hash(id + 3.1));
    float crack = 1.0;
    for (int i = 0; i < 5; i++) {
        float fi = float(i);
        if (dmg > 0.12 + fi * 0.16) {
            float a = 6.2832 * hash(id + fi * 7.7);
            float len = 0.3 + 0.4 * hash(id + fi * 1.3);
            vec2 end = origin + len * vec2(cos(a), sin(a));
            crack = min(crack, segment(uv, origin, end));
        }
    }
    c = mix(c, vec3(0.08, 0.08, 0.09), 1.0 - smoothstep(0.012, 0.03, crack));
    // un mur très abîmé s'assombrit
    c *= 1.0 - 0.35 * smoothstep(0.5, 1.0, dmg);
    // éclat orangé au moment d'un coup
    c = mix(c, vec3(1.0, 0.55, 0.2), 0.6 * hit.x);
    return c;
}

void main() {
    vec2 w = cell.xy + tex_coords;
    vec3 c;
    if (cell.z > 0.5) {
        c = wall(tex_coords, cell.xy, cell.w);
    } else if (zone.a > 0.0) {
        c = zoneFloor(w, zone.rgb);
    } else {
        c = ground(w);
    }
    gl_FragColor = vec4(c, 1.0);
}
