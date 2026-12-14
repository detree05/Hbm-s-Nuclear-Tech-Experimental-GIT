/*
 * Lighting model of the lit programs.
 * Needs /lib/settings.glsl, /lib/hbm_params.glsl and /lib/fog.glsl (fogColor) first.
 *
 * Colours are linear inside, the mod's colours and textures are display values; the result is
 * tone-mapped back to display values per fragment so the buffer stays in the same space as the
 * sky the mod draws.
 *
 * colortex0 holds encodeHdr values (the tone map curve, plus toneMap's saturation). composite
 * decodes them, and the mod's sky in display values is read the same way, so at exposure 1
 * without bloom the frame passes through unchanged.
 *
 * The light colours and their mix follow BountifulStars 0.0.3 (Complementary Reimagined),
 * reimplemented on the mod's parameters. There is no light at night but starlight.
 */

uniform vec3 skyColor;
uniform float screenBrightness;
uniform float nightVision;

const float SUN_INTENSITY = 1.37; // linear luminance of the clear noon light in 1 atm, sunShare's full sunlight
const float STAR_LIGHT_POWER = 0.35; // share of the irradiance change that reaches the light: 1 physical, 0 the same on every body; 0.35 gives Moho about 1.95 and Eeloo about 0.27 of Kerbin's
const float STAR_TINT = 0.25; // share of the star's own tint kept in its light, the rest is white
const float BLACK_HOLE_LIGHT = 0.35; // an accretion disk lights less than a star
const vec3 EARTH_NOON_COLOR = vec3(0.65, 0.55, 0.375); // sunlight colour of an Earth-like air
const vec3 AIRLESS_NOON_COLOR = vec3(0.8); // sunlight colour without an atmosphere
const vec3 EARTH_SUNSET_COLOR = vec3(0.64, 0.45, 0.3); // sunset colour of an Earth-like air
const vec3 AIRLESS_SUNSET_COLOR = vec3(0.6); // sunset colour without an atmosphere
const float NOON_LIGHT = 2.05; // strength of the noon light
const float SUNSET_LIGHT = 5.0; // strength of the sunset light
const float ORBIT_LIGHT = 2.0; // direct light in orbit
const vec3 ORBIT_AMBIENT = vec3(0.1, 0.1, 0.2); // faint fill on faces turned away from the sun and in the planet's shadow
const vec3 NIGHT_AMBIENT = vec3(0.081, 0.108, 0.153); // starlight, the only night light
const vec3 NIGHT_CLOUD_LIGHT = vec3(0.099, 0.126, 0.18); // night light on clouds, BountifulStars' moon glow on them; the ground gets none
const vec3 SUNSET_AMBIENT_TINT = vec3(1.1495, 0.874, 0.722); // colour the ambient takes at sunset
const vec3 DAY_RAIN_LIGHT = vec3(0.1785, 0.136, 0.1105); // direct light under a rainy day
const vec3 NIGHT_RAIN_LIGHT = vec3(0.03, 0.035, 0.05); // direct light in a rainy night
const float RAIN_LIGHT = 2.5; // strength of the rainy light
const vec3 DAY_RAIN_AMBIENT = vec3(0.2, 0.2, 0.25); // ambient light under a rainy day
const vec3 NIGHT_RAIN_AMBIENT = vec3(0.16, 0.2, 0.3); // ambient light in a rainy night
const vec3 BLOCK_LIGHT_COLOR = vec3(0.1775, 0.104, 0.077); // warm torch light
const vec3 LAMP_WHITE_COLOR = vec3(0.118); // fluorescent and halogen lamps, floodlights, reinforced lamp, lantern: neutral white as bright as the torch light
const vec3 LAMP_GREEN_COLOR = vec3(0.06, 0.14, 0.05); // green tritium lamp
const vec3 LAMP_BLUE_COLOR = vec3(0.07, 0.12, 0.2); // blue tritium lamp, demon core lamp, space terminal
const vec3 CAVE_LIGHT_COLOR = vec3(0.45, 0.475, 0.6); // cold floor of the shade in caves
const vec3 NIGHT_VISION_LIGHT = vec3(0.5, 0.5, 0.75); // light night vision adds
const float NO_SKY_AMBIENT = 0.6; // the Nether and other skyless worlds, lit by their fog colour (the End has its own light)
const vec3 END_LIGHT_COLOR = vec3(0.68, 0.51, 1.07); // the End's purple light, BountifulStars'
const float SHADOW_RADIUS = 0.15; // blur in blocks at SHADOW_SOFTNESS 1 in 1 atm or more
const float SATURATION = 1.1; // saturation of the tone-mapped image, 1 is neutral
const float HDR_STORED_MAX = 0.9995; // a stored channel of 1 decodes to about 6.8 instead of infinity
const float GLOW_INTENSITY = 2.0; // emission of a fully glowing texel, times its linear colour
const float GLOW_TEXEL_MIN = 0.45; // brightest channel of a texel where glowing starts
const float GLOW_TEXEL_MAX = 0.85; // brightest channel of a texel where glowing is full
const float GLOW_GREY = 0.5; // share of the glow grey texels keep; coloured ones glow fully, so stone around a furnace's fire stays dark

vec3 toLinear(vec3 c) {
	return pow(max(c, 0.0), vec3(2.2));
}

vec3 toDisplay(vec3 c) {
	return pow(max(c, 0.0), vec3(1.0 / 2.2));
}

// Linear colour to the display values the frame is stored in.
vec3 encodeHdr(vec3 x) {
	return toDisplay(1.0 - exp(-max(x, 0.0)));
}

// The inverse of encodeHdr, with a ceiling so a stored 1 does not turn into infinity.
vec3 decodeHdr(vec3 d) {
	return -log(1.0 - toLinear(min(d, vec3(HDR_STORED_MAX))));
}

float luminance(vec3 c) {
	return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

// View distance along the view axis from a depth value, read from either depth buffer.
float viewDistance(mat4 projection, float depth) {
	return projection[3][2] / (depth * 2.0 - 1.0 + projection[2][2]);
}

// Strength of a light as a share of full sunlight.
float sunShare(vec3 light) {
	return clamp(luminance(light) / SUN_INTENSITY, 0.0, 1.0);
}

// The light's colour with its brightest channel at 1.
vec3 lightHue(vec3 light) {
	return light / max(max(light.r, light.g), max(light.b, 1e-3));
}

// Schlick approximation of the Fresnel reflectance at normal incidence f0.
float fresnel(float cosTheta, float f0) {
	float c = clamp(cosTheta, 0.0, 1.0);
	return f0 + (1.0 - f0) * pow(1.0 - c, 5.0);
}

// x day share (sunVisibility squared), y direct-light fade at the horizon (shadowTime, 1 in orbit: no horizon), z noonFactor
vec3 dayFactors() {
	float sunY = hbmSunDirection().y;
	float visibility = clamp((sunY + 0.0625) / 0.125, 0.0, 1.0);
	float t = max(visibility - 0.5, 0.0) * 2.0;
	t *= t;
	bool orbit = (hbmFlags() & HBM_FLAG_ORBIT) != 0;
	float day = orbit ? 1.0 : visibility * visibility;
	return vec3(day, orbit ? 1.0 : t * t, sqrt(max(sunY, 0.0)));
}

// how much air shapes light: 1 from 1/6 atm up
float atmosphereIntensity() {
	return min(hbmPressure() * 6.0, 1.0);
}

// The light's colour with a night light and a horizon fade of the caller's choice.
vec3 celestialLightWith(vec3 nightLight, float fade) {
	// The End's light, the same all the time, dimmer at higher brightness settings like BountifulStars (the ambient grows instead).
	if(hbmEnd()) return toLinear(END_LIGHT_COLOR * (0.35 - 0.2 * clamp(screenBrightness, 0.0, 1.0)));
	int flags = hbmFlags();
	if((flags & HBM_FLAG_NO_SKY) != 0) return vec3(0.0);

	vec3 f = dayFactors();
	float brightness = clamp(screenBrightness, 0.0, 1.0);
	vec3 light;
	if((flags & HBM_FLAG_ORBIT) != 0) {
		light = vec3(ORBIT_LIGHT);
	} else {
		float air = atmosphereIntensity();
		vec3 noonLight = mix(AIRLESS_NOON_COLOR, EARTH_NOON_COLOR, air) * NOON_LIGHT;
		vec3 sunsetLight = pow(mix(AIRLESS_SUNSET_COLOR, EARTH_SUNSET_COLOR, air), vec3(2.5 - f.z)) * SUNSET_LIGHT;
		vec3 clear = mix(nightLight, mix(sunsetLight, noonLight, f.z), f.x);
		vec3 rain = mix(NIGHT_RAIN_LIGHT * (0.5 + 0.5 * brightness), DAY_RAIN_LIGHT + f.z * vec3(0.0, 0.02, 0.06), f.x) * RAIN_LIGHT;
		light = mix(clear, rain, rainStrength);
	}
	light *= fade;

	vec3 star = toLinear(hbmStarColor());
	vec3 tint = mix(vec3(1.0), star / max(luminance(star), 0.001), STAR_TINT) * toLinear(hbmSunFilter());
	float strength = hbmDirectFactor() * pow(hbmStarIrradiance(), STAR_LIGHT_POWER);
	if((flags & HBM_FLAG_BLACK_HOLE) != 0) strength *= BLACK_HOLE_LIGHT;
	return toLinear(light) * tint * strength;
}

// The ground's light along hbmShadowLightDirection(), zero at night, fading at the horizon.
vec3 celestialLight() {
	return celestialLightWith(vec3(0.0), dayFactors().y);
}

vec3 ambientLight() {
	if(hbmEnd()) return toLinear(END_LIGHT_COLOR * (0.2 + 0.2 * clamp(screenBrightness, 0.0, 1.0)));
	int flags = hbmFlags();
	if((flags & HBM_FLAG_NO_SKY) != 0) return toLinear(fogColor) * NO_SKY_AMBIENT;

	if((flags & HBM_FLAG_ORBIT) != 0) return toLinear(ORBIT_AMBIENT);

	vec3 f = dayFactors();

	float air = atmosphereIntensity();
	float brightness = clamp(screenBrightness, 0.0, 1.0);
	vec3 noonAmbient = pow(skyColor, vec3(0.75)) * 0.85;
	vec3 day = mix(noonAmbient * SUNSET_AMBIENT_TINT, noonAmbient, f.z) * clamp(air, 0.2, 1.0);
	vec3 night = NIGHT_AMBIENT * (1.55 + 0.77 * brightness) * clamp(air, 0.5, 1.0);
	vec3 rain = mix(NIGHT_RAIN_AMBIENT * (0.75 + 0.6 * brightness), DAY_RAIN_AMBIENT * (1.8 + 0.5 * brightness), f.x);
	return toLinear(mix(mix(night, day, f.x), rain, rainStrength));
}

// Thin air scatters little light around the sun, shadows stay hard in vacuum.
float shadowSoftness() {
	float air = (hbmFlags() & HBM_FLAG_ORBIT) != 0 ? 0.0 : clamp(hbmPressure(), 0.0, 1.0);
	return SHADOW_SOFTNESS * mix(0.15, 1.0, air);
}

// Everything in a lit fragment's colour except the albedo. light.x block light, light.y sky light 0..1;
// normal = world normal (up for plants and particles), directShare = share of the direct light (side shading
// times shadow), lightShare = share of the direct light by side shading alone (before shadows), viewDist in
// blocks; mixes like BountifulStars in its display-like units and returns the linear factor of the linear albedo.
vec3 shadeLight(vec2 light, vec3 ambient, vec3 celestial, float skyless, vec3 normal, float directShare, float lightShare, float viewDist, vec4 lamp) {
	vec3 f = dayFactors();
	float brightness = clamp(screenBrightness, 0.0, 1.0);
	float rain = rainStrength * (1.0 - skyless);
	float sky = mix(light.y, 1.0, skyless);
	float sky2 = sky * sky;
	float skyM = sky2 * (3.0 - 2.0 * sky);
	vec3 lightColor = toDisplay(celestial);
	vec3 ambientColor = toDisplay(ambient);
	float ambientMult = mix(skyM, skyM * skyM * skyM, rain);
	float leak = 0.0;
	// The foliage boost can push directShare above 1.
	float directCapped = min(directShare, 1.0);
#if SHADOW_LIGHT > 100
	// BountifulStars-style shadow light: part of the direct light reaches shaded faces in the sky's hue, as far as they see the sky.
	float fill = (float(SHADOW_LIGHT) - 100.0) * 0.002;
	leak = fill * ambientMult;
	lightColor = mix(lightColor, luminance(lightColor) * ambientColor / (luminance(ambientColor) + 0.0001), (1.0 - directCapped) * fill);
#elif SHADOW_LIGHT < 100
	// BountifulStars' AMBIENT_MULT below 100: less sky light in full shade, most at noon
	float sunY = hbmSunDirection().y;
	float sunFactor = sunY < 0.0 ? clamp(sunY + 0.375, 0.0, 0.75) / 0.75 : clamp(sunY + 0.03125, 0.0, 0.0625) / 0.0625;
	float open = 1.0 - lightShare;
	open = 1.0 - open * open * open * open;
	float lit = directShare / (0.1 + 0.9 * open);
	float shade = max(1.0 - 3.0 * lit * lit, 0.0);
	shade *= shade;
	shade *= shade;
	ambientMult *= 1.0 + shade * (float(SHADOW_LIGHT) - 100.0) * 0.006 * (0.5 + 0.2 * sunFactor + 0.8 * f.z) * (1.0 - rain * 0.5) * (1.0 - skyless);
#endif
	bool airLight = skyless < 0.5 && isEyeInWater != 1;
	// Near things are brighter at night and in rain, as if seen through thicker air.
	if(airLight) {
		float rainFog = 0.1 * rain;
		float near = 1.0 + max(96.0 - viewDist, 0.0) * (0.002 * (1.0 - f.x) + 0.0104 * rainFog) - rainFog;
		ambientMult *= near;
		lightColor *= near;
	}
	// In orbit the light comes from any side, so no fake shading by axis.
	bool orbit = (hbmFlags() & HBM_FLAG_ORBIT) != 0;
	float east2 = orbit ? 0.0 : normal.x * normal.x;
	float directionShade = orbit ? 1.0 : (0.75 + 0.25 * normal.y) * (1.0 - 0.1 * east2) * (1.0 + 0.075 * abs(normal.z));
	lightColor *= 1.0 + 0.75 * east2;
	vec3 scene = lightColor * mix(directShare, 1.0, leak) + ambientColor * ambientMult;
	// Block light fades under open daylight.
	float blockCurve = pow(pow(light.x, 8.0) * (3.8 - 0.6 * brightness) + light.x * (1.8 + 0.6 * brightness), 2.25);
	vec3 block = mix(BLOCK_LIGHT_COLOR, lamp.rgb, lamp.a) * blockCurve;
	if(airLight) {
		float noonDark = 1.0 - f.z;
		float daylight = (f.x * 0.4 + 0.6 - 0.6 * noonDark * noonDark) * (6.0 - 5.0 * rain);
		daylight *= sky2 + sky2 * 2.0 * directCapped * directCapped;
		block *= pow(blockCurve / 60.0 + 0.001, 0.09 * daylight);
	}
	vec3 minimum = (0.005625 + 0.043 * brightness) * CAVE_LIGHT_COLOR * (1.0 - skyM) + NIGHT_VISION_LIGHT * nightVision;
	// The root of the summed squares, then 2.2 to linear.
	return pow(max(directionShade * directionShade * (block + scene * scene + minimum), 0.0), vec3(1.1));
}

// Soft curve: darks stay linear, highlights roll off.
vec3 toneMap(vec3 color) {
	vec3 d = encodeHdr(color);
	return clamp(mix(vec3(luminance(d)), d, SATURATION), 0.0, 1.0);
}

// Light level 15, or 240 set by renderers for glowing parts, keeps the texture's own colour.
float emissive(float blockLight) {
	return clamp((blockLight - 0.966) * 30.0, 0.0, 1.0);
}

// Linear colour a glowing texel adds to the lit colour, from its display-value albedo.
vec3 glowEmission(vec3 albedo) {
	float maxC = max(max(albedo.r, albedo.g), albedo.b);
	float minC = min(min(albedo.r, albedo.g), albedo.b);
	float saturation = (maxC - minC) / max(maxC, 1e-3);
	float mask = smoothstep(GLOW_TEXEL_MIN, GLOW_TEXEL_MAX, maxC) * mix(GLOW_GREY, 1.0, saturation);
	return toLinear(albedo) * (mask * GLOW_INTENSITY);
}
