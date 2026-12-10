/*
 * Atmosphere effects of the lit programs: haze and wet surfaces, and the sky haze the deferred pass adds. Needs /lib/settings.glsl, /lib/hbm_params.glsl, /lib/fog.glsl and /lib/light.glsl first.
 */

uniform ivec2 eyeBrightnessSmooth;
uniform float wetness;
uniform int biome_precipitation;

const float HAZE_DENSITY = 0.0004; // haze extinction per block at sea level in 1 atm
const float HAZE_SCALE_HEIGHT = 120.0; // blocks over which haze thins by e
const float HAZE_BASE = 63.0; // sea level, haze does not thicken below it
const float HAZE_MAX_PRESSURE = 8.0; // thicker air adds no haze, the mod's GL fog takes over
const float HAZE_SUN_GLOW = 0.6; // extra haze brightness looking at the sun
const float HAZE_SUN_POWER = 6.0; // how tight that glow is
const float SKY_HAZE_MIN_SIN = 0.025; // sine of the elevation below which the sky's air path stops growing, about 40 times the zenith path like Earth's horizon
const float WET_DARKEN = 0.3; // how much wet surfaces darken their albedo
const float WET_SHEEN = 0.35; // sky reflection on wet tops
const float WET_SPECULAR = 0.6; // strength of the sun's glint on wet tops
const float WET_SHININESS = 48.0; // tightness of the glint

float hazeDensity() {
	if(isEyeInWater != 0) return 0.0;
	int flags = hbmFlags();
	if((flags & HBM_FLAG_ORBIT) != 0 || (flags & HBM_FLAG_NO_SKY) != 0) return 0.0;
	return HAZE_DENSITY * clamp(hbmPressure(), 0.0, HAZE_MAX_PRESSURE) * smoothstep(0.0, 1.0, float(eyeBrightnessSmooth.y) / 240.0);
}

vec3 hazeGlow(vec3 lightColor) {
	if(hbmSunDirection().y <= 0.0) return vec3(0.0);
	return lightHue(lightColor) * (HAZE_SUN_GLOW * sunShare(lightColor));
}

// The haze colour along dir, brighter when looking at the sun.
vec3 hazeColor(vec3 dir, vec3 glow, vec3 lightDir) {
	float g = pow(max(dot(dir, lightDir), 0.0), HAZE_SUN_POWER);
	return min(toDisplay(toLinear(fogColor) * (1.0 + glow * g)), vec3(1.0));
}

vec3 applyHaze(vec3 color, vec3 playerPos, float density, vec3 glow, vec3 lightDir) {
	if(density <= 0.0) return color;
	float y0 = max(cameraPosition.y - HAZE_BASE, 0.0);
	float y1 = max(cameraPosition.y + playerPos.y - HAZE_BASE, 0.0);
	float dist = length(playerPos);
	float dy = y1 - y0;
	float e0 = exp(-y0 / HAZE_SCALE_HEIGHT);
	float column = abs(dy) > 0.01 ? HAZE_SCALE_HEIGHT * (e0 - exp(-y1 / HAZE_SCALE_HEIGHT)) / dy : e0;
	float amount = 1.0 - exp(-density * dist * column);
	return mix(color, hazeColor(normalize(playerPos), glow, lightDir), amount);
}

// The mod draws the sky itself, its GLSL never runs the pack, so the deferred pass hazes it with the
// same colour and the air path of a ray that only crosses air above the camera. The zenith path is left
// out because the mod's sky colour already is the air overhead, and the horizon path stops growing at
// SKY_HAZE_MIN_SIN. Mixed in linear HDR so the sun stays bright through the haze.
vec3 applySkyHaze(vec3 color, vec3 dir, float density, vec3 glow, vec3 lightDir) {
	if(density <= 0.0) return color;
	float e0 = exp(-max(cameraPosition.y - HAZE_BASE, 0.0) / HAZE_SCALE_HEIGHT);
	float airmass = 1.0 / max(dir.y, SKY_HAZE_MIN_SIN) - 1.0;
	float transmit = exp(-density * HAZE_SCALE_HEIGHT * e0 * airmass);
	return encodeHdr(decodeHdr(color) * transmit + decodeHdr(hazeColor(dir, glow, lightDir)) * (1.0 - transmit));
}

float wetAmount(vec2 light, vec3 normal) {
	if(biome_precipitation != 1) return 0.0;
	return wetness * smoothstep(0.86, 0.97, light.y) * (normal.y < -0.5 ? 0.0 : mix(0.6, 1.0, max(normal.y, 0.0)));
}

vec3 wetAlbedo(vec3 albedo, float wet) {
	return mix(albedo, pow(max(albedo, 0.0), vec3(1.4)) * (1.0 - WET_DARKEN), wet);
}

vec3 wetSheen(vec3 normal, vec3 viewDir, vec3 lightDir, vec3 lightColor, float skyFactor, float shadow, float wet) {
	float up = smoothstep(0.5, 0.9, normal.y);
	if(wet * up <= 0.0) return vec3(0.0);
	float F = fresnel(max(dot(normal, viewDir), 0.0), 0.04);
	vec3 sky = toLinear(skyColor) * (skyFactor * F * WET_SHEEN);
	vec3 spec = lightColor * (pow(max(dot(reflect(-viewDir, normal), lightDir), 0.0), WET_SHININESS) * WET_SPECULAR * shadow);
	return (sky + spec) * (wet * up) * toLinear(hbmWeatherColor());
}
