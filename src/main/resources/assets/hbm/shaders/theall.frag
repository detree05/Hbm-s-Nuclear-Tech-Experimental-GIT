#version 120

// The All: a whole universe pressed into one body. Procedural, no texture: deep navy body,
// a glowing galactic core with turning spiral arms, nebula clouds and twinkling stars, all
// swirling around the core. Fills the whole square like every other body in the sky, on a
// 128x128 pixel grid, darker towards the edges and framed by a thin blue border.

uniform float iTime;

float hash(vec2 p) {
	p = fract(p * vec2(123.34, 456.21));
	p += dot(p, p + 45.32);
	return fract(p.x * p.y);
}

float noise(vec2 p) {
	vec2 i = floor(p);
	vec2 f = fract(p);
	f = f * f * (3.0 - 2.0 * f);
	float a = hash(i);
	float b = hash(i + vec2(1.0, 0.0));
	float c = hash(i + vec2(0.0, 1.0));
	float d = hash(i + vec2(1.0, 1.0));
	return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p) {
	float v = 0.0;
	float a = 0.5;
	for(int i = 0; i < 5; i++) {
		v += a * noise(p);
		p = p * 2.03 + vec2(1.7, 9.2);
		a *= 0.5;
	}
	return v;
}

vec2 rotate(vec2 p, float a) {
	float c = cos(a);
	float s = sin(a);
	return vec2(c * p.x - s * p.y, s * p.x + c * p.y);
}

float stars(vec2 p, float density, float seed, float t) {
	vec2 cell = floor(p * density);
	vec2 f = fract(p * density) - 0.5;
	float h = hash(cell + seed);
	if(h < 0.82) return 0.0;
	vec2 offset = vec2(hash(cell + seed + 3.1), hash(cell + seed + 7.7)) - 0.5;
	float d = length(f - offset * 0.6);
	float twinkle = 0.6 + 0.4 * sin(t * (1.0 + 3.0 * h) + h * 40.0);
	return (1.0 - smoothstep(0.0, 0.12, d)) * twinkle * (h - 0.82) / 0.18;
}

void main() {
	vec2 uv = (floor(fract(gl_TexCoord[0].xy) * 128.0) + 0.5) / 128.0;

	vec2 q = uv * 2.0 - 1.0;
	// Square distance from the centre: 1 on the border
	float edge = max(abs(q.x), abs(q.y));
	// Brightness falloff towards the border
	float z = 1.0 - 0.6 * smoothstep(0.55, 1.0, edge);
	float t = iTime;

	// Galactic core, slightly off centre and wandering a little; everything swirls around it, inner parts faster
	vec2 core = vec2(0.04, -0.06) + 0.02 * vec2(sin(t * 0.13), cos(t * 0.11));
	vec2 c = q - core;
	float cr = length(c);
	float swirl = 0.6 / (cr + 0.35) + t * 0.06;
	vec2 s = rotate(c, swirl);

	// Body: deep navy, darker to the border
	vec3 col = mix(vec3(0.008, 0.016, 0.045), vec3(0.030, 0.070, 0.150), z);

	// Teal haze of distant galaxies, flowing
	vec2 hp = s * 2.5 + 11.0;
	float haze = fbm(hp + vec2(fbm(hp + t * 0.05), fbm(hp - t * 0.04)));
	col += vec3(0.05, 0.12, 0.15) * smoothstep(0.35, 0.85, haze) * z;

	// Two spiral arms winding out of the core and slowly turning, broken up by dust
	float arms = 0.5 + 0.5 * cos(2.0 * atan(c.y, c.x) - 4.0 * log(cr + 0.05) + t * 0.25);
	arms = arms * arms * arms * (1.0 - smoothstep(0.1, 0.9, cr)) * smoothstep(0.02, 0.15, cr);
	float dust = fbm(s * 6.0 + t * 0.03);
	col += vec3(0.20, 0.35, 0.42) * arms * (0.4 + dust) * z;

	// Nebula: pale clumpy clouds all over the body, carried round by the swirl and flowing;
	// denser near the core and along the arms, thinner towards the border
	vec2 np = rotate(c, swirl * 0.7) * 2.2 + vec2(t * 0.02, -t * 0.015);
	float neb = fbm(np + vec2(1.2, 0.4) * fbm(np * 0.8 + 5.0 + t * 0.05));
	float density = 0.45 + 0.35 * exp(-cr * cr * 2.0) + 0.3 * arms;
	float cloud = smoothstep(0.42, 0.85, neb) * density;
	vec3 cloudCol = mix(vec3(0.55, 0.60, 0.66), vec3(0.85, 0.88, 0.86), exp(-cr * cr * 3.0));
	col = mix(col, cloudCol, cloud * 0.75 * (0.35 + 0.65 * z));

	// Glowing core: pale green-yellow centre inside a teal halo, breathing and flickering
	float pulse = 1.0 + 0.08 * sin(t * 0.4) + 0.04 * sin(t * 1.7 + 1.3);
	col += vec3(0.12, 0.24, 0.24) * exp(-cr * cr * 4.0) * pulse;
	col += vec3(0.34, 0.36, 0.22) * exp(-cr * cr * 14.0) * pulse;
	col += vec3(0.30, 0.30, 0.20) * exp(-cr * cr * 60.0) * pulse;

	// Stars at three depths, the farther layers swirl slower
	float st = stars(s, 18.0, 0.0, t) + 0.6 * stars(rotate(c, swirl * 0.5), 30.0, 19.0, t) + 0.4 * stars(rotate(c, swirl * 0.25), 48.0, 37.0, t);
	col += vec3(0.70, 0.80, 0.90) * st * 0.8 * (1.0 - cloud * 0.6);

	// Thin blue border
	col += vec3(0.05, 0.12, 0.26) * smoothstep(0.88, 1.0, edge);

	gl_FragColor = vec4(col, 1.0) * gl_Color;
}
