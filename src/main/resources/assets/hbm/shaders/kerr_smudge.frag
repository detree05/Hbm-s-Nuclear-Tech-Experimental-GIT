#version 120

// Seeing-limited image of the Kerr system as seen from Kerbol through the Hubble:
// a faint warm glow, a dimmer unsharp core and a soft lensing ring. Everything is
// gaussian, deliberately without a crisply resolved disk or any hard edge.

uniform float intensity;
uniform float iTime;
uniform vec3 tint;

void main() {
	vec2 uv = gl_TexCoord[0].xy * 2.0 - 1.0;
	float r = length(uv);

	if(r > 1.0) discard;

	float halo = exp(-r * r * 3.0);
	float ring = exp(-pow((r - 0.36) / 0.12, 2.0));
	float core = exp(-r * r * 22.0);

	// The core is duller than the ring around it, as a far black hole would be
	float glow = halo * 0.42 + ring * 0.55 + core * 0.10;
	glow *= 1.0 - 0.6 * exp(-r * r * 40.0);

	// A very slight shimmer, like a seeing-limited image
	float shimmer = 0.95 + 0.05 * sin(iTime * 0.8 + r * 7.0);

	vec3 warm = tint;
	vec3 pale = mix(tint, vec3(1.0), 0.55);
	vec3 color = mix(warm, pale, clamp(ring, 0.0, 1.0)) * glow * intensity * shimmer;

	float edgeFade = 1.0 - smoothstep(0.8, 1.0, r);
	float alpha = clamp(glow * intensity * 1.4, 0.0, 1.0) * edgeFade;

	gl_FragColor = vec4(color * edgeFade, alpha);
}
