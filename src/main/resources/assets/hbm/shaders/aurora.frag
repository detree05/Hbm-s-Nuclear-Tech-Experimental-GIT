#version 120

// Northern lights: slowly swaying green/violet curtains across the whole sky.
// Additive, drawn on a camera-centred sky box; black adds nothing.

uniform float iTime;
uniform float intensity;
uniform float seed;

varying vec3 vPosition;

float hash11(float p) {
	return fract(sin(p * 127.1 + seed * 311.7) * 43758.5453);
}

float noise1(float x) {
	float i = floor(x);
	float f = fract(x);
	f = f * f * (3.0 - 2.0 * f);
	return mix(hash11(i), hash11(i + 1.0), f);
}

// Centre line of a curtain in the xz plane, a slow drift plus a wavy sum of sines
float curtainZ(float x, float t, float phase) {
	float z = 0.6 * sin(t * 0.02 + phase);
	z += 0.8 * sin(x * 0.5 + t * 0.11 + phase);
	z += 0.4 * sin(x * 1.4 - t * 0.07 + phase * 1.7);
	z += 0.18 * sin(x * 2.9 + t * 0.16 + phase * 2.3);
	return z;
}

float band(float dz, float w) {
	return exp(-(dz * dz) / (w * w));
}

void main() {
	vec3 d = normalize(vPosition);
	if(d.y < 0.01) {
		gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);
		return;
	}

	float horizon = smoothstep(0.0, 0.25, d.y);
	vec3 col = vec3(0.0);

	float jitter = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);

	// Widen the curtains to the sample spacing so sparse samples blur together
	float width = max(0.12, (2.0 / 24.0) * length(d.xz) / d.y);
	float widthScale = 0.35 / width;

	// Ray-sample a horizontal layer between heights 1 and 3
	for(int i = 0; i < 24; i++) {
		float f = (float(i) + jitter) / 24.0;
		float h = 1.0 + 2.0 * f;
		float dist = h / d.y;
		vec2 p = d.xz * dist;

		// Curtains repeat every 5 units across the whole sky, each with its own shape and brightness
		float k0 = floor(p.y / 5.0 + 0.5);
		float density = 0.0;
		for(int j = -1; j <= 1; j++) {
			float k = k0 + float(j);
			float amp = 0.5 + 0.5 * hash11(k * 7.13 + 1.0);
			density += amp * band(p.y - 5.0 * k - curtainZ(p.x, iTime, seed + k * 3.7), width) * widthScale;
		}
		density = min(density, 1.0);

		// Vertical rays: value noise along the curtain, moving slowly with time
		float rays = noise1(p.x * 0.8 + iTime * 0.15 + seed * 11.0);
		rays *= 0.6 + 0.4 * noise1(p.x * 2.1 - iTime * 0.22 + seed * 5.0);
		rays = 0.25 + 0.75 * rays;

		// Sharp bright lower edge, fading upward
		float profile = smoothstep(0.0, 0.06, f) * exp(-f * 2.2);
		profile += 0.6 * exp(-f * 12.0);

		vec3 tint = mix(vec3(0.1, 1.0, 0.4), vec3(0.55, 0.2, 0.9), smoothstep(0.0, 1.0, f));
		float fade = exp(-dist * 0.03);

		col += tint * density * rays * profile * fade;
	}

	col /= 12.0;
	col *= horizon;

	gl_FragColor = vec4(col * intensity, 1.0);
}
