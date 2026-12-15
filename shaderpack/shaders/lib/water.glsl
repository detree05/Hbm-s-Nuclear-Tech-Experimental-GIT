// Water optics shared by the lit programs. Needs /lib/settings.glsl, /lib/hbm_params.glsl, /lib/fog.glsl and /lib/light.glsl first.

const float WATER_ABSORPTION = 0.1; // extinction per block of the colours the water lacks
const float WATER_CLEAR = 0.02; // extinction per block of the water's own colour
const float WATER_WAVE_SHELTERED = 0.35; // wave strength under a roof or in a cave
const float WATER_BOB = 0.02; // total rise and fall of the surface under open sky, in blocks
const float WATER_BOB_SWELL_A = 5.5; // blocks between crests of the first slow swell
const float WATER_BOB_SWELL_B = 4.2; // blocks between crests of the second slow swell
const float WATER_BOB_PERIOD_A = 3.1; // seconds for one rise and fall of the first swell
const float WATER_BOB_PERIOD_B = 2.3; // seconds for one rise and fall of the second swell
const float CAUSTICS_FADE = 6.0; // blocks of water after which caustics fade to nothing
const float SHEEN_SHININESS = 200.0; // tightness of the star's glint on liquids and glass
const float SHEEN_SPECULAR = 0.5; // strength of that glint
const float SHEEN_F0 = 0.04; // head-on reflectance of liquids and glass

// Per-block extinction of light with the path length in water, from the water's colour in display values.
// Blue water loses red and green first; Grav's teal brine keeps green and blue.
vec3 waterExtinction(vec3 waterColor) {
	vec3 hue = lightHue(toLinear(waterColor));
	return WATER_ABSORPTION * (1.0 - hue) + WATER_CLEAR;
}

// Wave strength, 0 in vacuum, on orbit, in the nether and the end; more in rain, less under a roof.
float waterWaveStrength(float skyLight) {
	return clamp(hbmPressure(), 0.0, 1.0) * (1.0 + rainStrength) * mix(WATER_WAVE_SHELTERED, 1.0, smoothstep(0.5, 0.9, skyLight)) * float(WATER_WAVES) / 100.0;
}

#ifdef WATER_CAUSTICS
// One layer of the caustic network: thin bright ridges where the warped sine crosses zero.
float causticLayer(vec2 p, float scale, vec2 drift, float seed) {
	vec2 q = p * scale + drift * frameTimeCounter * WATER_WAVE_SPEED;
	// A small domain warp bends the lines so they do not read as a grid.
	q += 0.4 * vec2(sin(q.y * 1.7 + seed), sin(q.x * 1.3 - seed));
	float a = 1.0 - abs(sin(q.x + 0.5 * sin(q.y)));
	float b = 1.0 - abs(sin(q.y + 0.5 * sin(q.x)));
	// Squared crossings: a darker field with brighter lines, not a flat wash.
	return max(a * a, b * b);
}
#endif

// Light pattern on a point depth blocks of water below the surface along lightDir. Two layers at different
// scales and drift directions, cells about 1.5 to 2 blocks, drifting about 0.3 blocks per second. The average
// is about 1: it moves light around, it does not add any. Fades with depth and with still water.
float caustics(vec3 worldPos, vec3 lightDir, float depth) {
#ifdef WATER_CAUSTICS
	if(hbmProfileOff(HBM_PROFILE_WATER_CAUSTICS)) return 1.0;
	// Project the point up to the water surface along the light.
	vec2 p = worldPos.xz + lightDir.xz / max(lightDir.y, 0.2) * depth;
	float pattern = 0.4 + 1.8 * (
		0.55 * causticLayer(p, 1.6, vec2(0.42, 0.22), 0.0) +
		0.45 * causticLayer(p, 2.2, vec2(-0.31, 0.47), 1.7));
	float fade = exp(-depth / CAUSTICS_FADE) * min(waterWaveStrength(1.0), 1.0);
	return mix(1.0, pattern, fade);
#else
	return 1.0;
#endif
}

// Slope of one directional wave, wavelength in blocks and amplitude in blocks, added to the surface gradient.
vec2 waterWaveSlope(vec2 xz, vec2 dir, float wavelength, float amplitude) {
	dir = normalize(dir);
	float k = 6.2831853 / wavelength;
	float phase = k * dot(dir, xz) + sqrt(9.8 * k) * frameTimeCounter * WATER_WAVE_SPEED * 0.3;
	return dir * (amplitude * k * cos(phase));
}

// World-space normal of a wavy horizontal surface, flat (0, 1, 0) at strength 0. Wavelengths 1.5 to 8 blocks,
// time comes from frameTimeCounter.
vec3 waterWaveNormal(vec2 xz, float strength) {
	if(strength <= 0.0) return vec3(0.0, 1.0, 0.0);
	vec2 slope = waterWaveSlope(xz, vec2(1.0, 0.3), 8.0, 0.09);
	slope += waterWaveSlope(xz, vec2(-0.4, 1.0), 5.0, 0.07);
	slope += waterWaveSlope(xz, vec2(0.8, -0.7), 3.2, 0.055);
	slope += waterWaveSlope(xz, vec2(-1.0, -0.2), 2.2, 0.04);
	slope += waterWaveSlope(xz, vec2(0.3, 1.0), 1.5, 0.025);
	return normalize(vec3(-strength * slope.x, 1.0, -strength * slope.y));
}

// Slow, tiny vertical bob of an open-sky water surface vertex: two swells crossing at different angles. Still in
// vacuum, caves and under roofs. The total amplitude is WATER_BOB, split evenly between the two swells.
float waterBob(vec3 worldPos, float skyLight) {
	float exposure = clamp(hbmPressure(), 0.0, 1.0) * smoothstep(0.87, 0.97, skyLight);
	if(exposure <= 0.0) return 0.0;
	float t = frameTimeCounter * WATER_WAVE_SPEED;
	vec2 dirA = normalize(vec2(1.0, 0.5));
	vec2 dirB = normalize(vec2(-0.4, 1.0));
	float a = sin(dot(worldPos.xz, dirA) * (6.2831853 / WATER_BOB_SWELL_A) + t * (6.2831853 / WATER_BOB_PERIOD_A));
	float b = sin(dot(worldPos.xz, dirB) * (6.2831853 / WATER_BOB_SWELL_B) + t * (6.2831853 / WATER_BOB_PERIOD_B));
	return WATER_BOB * 0.5 * (a + b) * exposure * float(WATER_WAVES) / 100.0;
}

// Display colour of the sky in a world direction: the pack's sky and fog colours, darker below the horizon,
// plus the sunset glow toward the star.
vec3 skyReflection(vec3 dir) {
	float up = dir.y;
	vec3 atmFog = atmFogColor();
	vec3 sky = up >= 0.0
		? mix(atmFog, atmSkyColor(), smoothstep(0.0, 0.4, up))
		: atmFog * mix(1.0, 0.4, smoothstep(0.0, 0.4, -up));
	vec4 sunset = hbmSunset();
	if(sunset.a > 0.0) {
		vec3 sun = hbmSunDirection();
		vec2 flatDir = normalize(dir.xz + vec2(1e-4, 0.0));
		vec2 flatSun = normalize(sun.xz + vec2(1e-4, 0.0));
		float toward = pow(max(dot(flatDir, flatSun), 0.0), 8.0);
		sky += sunset.rgb * (sunset.a * toward * smoothstep(-0.1, 0.2, up));
	}
	return sky;
}

// Linear colour a glossy surface adds: the Fresnel sky reflection and the star's glint, both faded by shadow.
vec3 sheen(vec3 normal, vec3 viewDir, vec3 lightDir, vec3 lightColor, float skyFactor, float shadow, float f0) {
	vec3 sky = toLinear(skyReflection(reflect(-viewDir, normal))) * (skyFactor * fresnel(max(dot(normal, viewDir), 0.0), f0));
	vec3 spec = lightColor * (pow(max(dot(reflect(-lightDir, normal), viewDir), 0.0), SHEEN_SHININESS) * (SHEEN_SPECULAR * shadow));
	return sky + spec;
}
