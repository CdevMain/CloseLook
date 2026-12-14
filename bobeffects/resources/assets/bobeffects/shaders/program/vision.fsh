#version 150

// Duas passadas: a primeira (Stage 0) torce a imagem e embaca na horizontal; a segunda embaca na vertical e poe as cores.
uniform sampler2D DiffuseSampler;

uniform vec2 InSize;
uniform float Stage;
uniform float Clock;
uniform float Motion;

uniform float myopia;
uniform float fever;
uniform float dizziness;
uniform float pain;
uniform float faintness;
uniform float chills;
uniform float drunk;
uniform float panic;
uniform float calm;
uniform float euphoria;
uniform float hallucination;

in vec2 texCoord;
out vec4 fragColor;

vec3 blur(vec2 uv, vec2 dir, float radius) {
    if (radius < 0.3) return texture(DiffuseSampler, uv).rgb;
    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (int i = -8; i <= 8; i++) {
        float x = float(i) / 8.0;
        float k = exp(-x * x * 3.2);
        // nas beiradas repete o ultimo ponto, em vez de puxar o outro lado da tela
        sum += texture(DiffuseSampler, clamp(uv + dir * x * radius / InSize, 0.001, 0.999)).rgb * k;
        total += k;
    }
    return sum / total;
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

void main() {
    vec2 uv = texCoord;
    float px = InSize.y / 1080.0;
    // febre e tontura tambem tiram um pouco do foco, em ondas
    float wave = 0.5 + 0.5 * sin(Clock * 0.9);
    float radius = px * (myopia * 42.0 + dizziness * 5.0 * wave + fever * 2.5 * wave + faintness * 6.0 * wave + drunk * (1.0 + 7.0 * wave * wave));

    if (Stage < 0.5) {
        float sway = max(max(dizziness, drunk * 0.9), hallucination * 1.1) * Motion;
        if (sway > 0.0) {
            uv = 0.5 + (uv - 0.5) * (1.0 - 0.035 * sway);
            uv += sway * 0.012 * vec2(sin(uv.y * 5.0 + Clock * 1.7), cos(uv.x * 4.0 + Clock * 1.3));
        }
        // alucinacao: o chao e as paredes ondulam
        uv += hallucination * Motion * 0.010 * vec2(sin(uv.y * 14.0 + Clock * 1.2), sin(uv.x * 11.0 - Clock * 0.9));
        // panico: a vista aperta a cada batida e a mao nao para
        float thump = exp(-fract(Clock * 1.9) * 7.0);
        uv = 0.5 + (uv - 0.5) * (1.0 - panic * Motion * 0.03 * thump);
        uv += panic * Motion * 0.0022 * vec2(sin(Clock * 41.0), cos(Clock * 37.0));
        // ar quente tremendo e o corpo tremendo de frio
        uv.x += fever * Motion * 0.0011 * sin(uv.y * 70.0 - Clock * 5.0);
        uv += chills * Motion * 0.0016 * vec2(sin(Clock * 47.0), cos(Clock * 53.0)) * step(0.55, fract(Clock * 0.35));
        uv = clamp(uv, 0.001, 0.999);
        vec3 c = blur(uv, vec2(1.0, 0.0), radius);
        if (dizziness > 0.0) {
            vec2 twin = vec2(0.011 + 0.006 * sin(Clock * 1.1), 0.004 * cos(Clock * 0.8)) * dizziness;
            c = mix(c, blur(clamp(uv + twin, 0.001, 0.999), vec2(1.0, 0.0), radius), 0.42);
        }
        // bebado: a imagem se separa em duas e torna a juntar, devagar
        if (drunk > 0.0) {
            vec2 apart = vec2(0.022 * sin(Clock * 0.6), 0.007 * sin(Clock * 0.43)) * drunk;
            c = mix(c, blur(clamp(uv + apart, 0.001, 0.999), vec2(1.0, 0.0), radius), 0.45);
        }
        fragColor = vec4(c, 1.0);
        return;
    }

    vec3 c = blur(uv, vec2(0.0, 1.0), radius);
    vec2 d = uv - 0.5;
    // alucinacao: as cores se separam, mais longe do centro
    if (hallucination > 0.0) {
        vec2 off = d * 0.022 * hallucination;
        c.r = mix(c.r, texture(DiffuseSampler, clamp(uv + off, 0.001, 0.999)).r, 0.8);
        c.b = mix(c.b, texture(DiffuseSampler, clamp(uv - off, 0.001, 0.999)).b, 0.8);
    }
    float edge = smoothstep(0.28, 0.78, length(d * vec2(1.0, 0.85)));

    // fraqueza: sem cor, e a vista fecha e abre
    float lum = dot(c, vec3(0.299, 0.587, 0.114));
    c = mix(c, vec3(lum), faintness * 0.75);
    float shut = faintness * (0.35 + 0.45 * pow(0.5 + 0.5 * sin(Clock * 0.7), 3.0));
    c *= 1.0 - smoothstep(0.62 - shut * 0.6, 0.95 - shut * 0.35, length(d)) * min(1.0, faintness * 1.6);

    // febre: tudo mais quente, com um calor que vai e volta na borda
    c = mix(c, c * vec3(1.14, 0.98, 0.82) + vec3(0.03, 0.008, 0.0), fever);
    c = mix(c, vec3(0.86, 0.34, 0.12), edge * fever * (0.34 + 0.12 * wave));

    // bebado: luzes mais quentes e cores mais vivas
    c = mix(c, max(vec3(0.0), mix(vec3(lum), c, 1.25)) * vec3(1.07, 1.0, 0.88), drunk * 0.8);

    // alucinacao: as cores giram em aneis que saem do centro
    if (hallucination > 0.0) {
        float a = hallucination * (1.5 * sin(Clock * 0.5 + length(d) * 7.0) + 0.6 * sin(Clock * 0.23));
        vec3 axis = vec3(0.57735);
        vec3 turned = c * cos(a) + cross(axis, c) * sin(a) + axis * dot(axis, c) * (1.0 - cos(a));
        c = mix(c, clamp(mix(vec3(lum), turned, 1.35), 0.0, 1.0), min(1.0, hallucination * 1.4));
    }

    // euforia: tudo aceso, com um brilho rosado que vai e volta na borda
    c = mix(c, clamp(mix(vec3(lum), c, 1.65) * 1.08, 0.0, 1.0), euphoria);
    c += edge * euphoria * vec3(0.30, 0.10, 0.26) * (0.65 + 0.35 * sin(Clock * 1.6));

    // calmaria: um pouco mais macio e esverdeado
    c = mix(c, mix(c, vec3(lum), 0.18) * vec3(0.97, 1.05, 0.98) + 0.015, calm);

    // panico: escurece em volta aos trancos
    float gasp = exp(-fract(Clock * 1.9) * 5.0);
    c = mix(c, vec3(lum) * 0.8, panic * 0.45);
    c *= 1.0 - panic * smoothstep(0.50 - 0.16 * gasp, 0.82, length(d)) * 0.96;

    // calafrio: azulado, com geada na borda em pontos grossos
    c = mix(c, vec3(lum) * vec3(0.82, 0.98, 1.18), chills * 0.5);
    float frost = hash(floor(uv * InSize / (6.0 * px)));
    c = mix(c, vec3(0.80, 0.93, 1.0), edge * chills * (0.25 + 0.45 * frost));

    // dor: duas batidas do coracao e uma pausa
    float beat = fract(Clock * 1.05);
    float pulse = exp(-beat * 9.0) + 0.65 * exp(-max(0.0, beat - 0.24) * 10.0) * step(0.24, beat);
    c = mix(c, vec3(0.52, 0.02, 0.03), edge * pain * (0.28 + 0.6 * pulse));
    c *= 1.0 - 0.10 * pain * pulse;

    fragColor = vec4(c, 1.0);
}
