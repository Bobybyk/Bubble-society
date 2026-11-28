#version 120

// Sol et murs dessinés sans texture, style industriel sobre : aplats, traits fins.
//
// Tout le sol visible tient en un seul carré : chaque tuile lit son état dans la texture `cells`
// (une texel par tuile), au lieu d'un dessin par tuile.
//   area.xy = coordonnées (y vers le bas) de la tuile en haut à gauche, area.zw = tuiles en largeur
//             et en hauteur
//   cells   = r : 0 rien, 1 sol, 2 mur ; g : type de zone (0 hors zone, 1 à 4) ; b : PV du mur ;
//             a : éclat du dernier coup reçu par le mur (1 juste après, puis 0)
//   maxHp   = PV d'un mur neuf
// Un mur qui tremble est redessiné seul par-dessus : solo.z = 1, solo.xy = coordonnées de la
// tuile, solo.w = PV entre 0 et 1, soloHit = éclat du coup.
uniform vec4 area;
uniform sampler2D cells;
uniform float maxHp;
uniform vec4 solo;
uniform float soloHit;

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

vec3 wall(vec2 uv, vec2 id, float hp, float hit) {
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
    c = mix(c, vec3(1.0, 0.55, 0.2), 0.6 * hit);
    return c;
}

// mêmes teintes que la surimpression de l'interface
vec3 zoneTint(float t) {
    if (t < 1.5) return vec3(0.35, 0.6, 1.0);   // génération
    if (t < 2.5) return vec3(0.4, 0.85, 0.45);  // régénération
    if (t < 3.5) return vec3(1.0, 0.85, 0.3);   // jaunes
    return vec3(0.95, 0.35, 0.3);               // génération rouge
}

void main() {
    if (solo.z > 0.5) {
        gl_FragColor = vec4(wall(tex_coords, solo.xy, solo.w, soloHit), 1.0);
        return;
    }
    vec2 local = tex_coords * area.zw;
    vec2 idx = clamp(floor(local), vec2(0.0), area.zw - 1.0);
    vec2 uv = local - idx;
    vec4 data = texture2D(cells, (idx + 0.5) / area.zw);
    float kind = floor(data.r * 255.0 + 0.5);
    if (kind < 0.5) {
        discard; // hors de la carte
    }
    vec2 id = area.xy + idx;
    vec3 c;
    if (kind > 1.5) {
        c = wall(uv, id, floor(data.b * 255.0 + 0.5) / maxHp, data.a);
    } else {
        float zone = floor(data.g * 255.0 + 0.5);
        if (zone > 0.5) {
            c = zoneFloor(area.xy + local, zoneTint(zone));
        } else {
            c = ground(area.xy + local);
        }
    }
    gl_FragColor = vec4(c, 1.0);
}
