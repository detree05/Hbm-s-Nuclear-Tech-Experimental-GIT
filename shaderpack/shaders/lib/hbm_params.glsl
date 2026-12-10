/*
 * HBM shaderpack parameters, layout v8.
 *
 * The same table lives in com.hbm.render.shader.ShaderPackParams next to the code that fills it;
 * a layout change must bump the version in both places.
 *
 * The texture is 32 by 1 RGBA texels in a single row. Texel index x, RGB | A:
 * 0: magic 'H','B','M' (72, 66, 77) | layout version 8
 * 1: star colour | sun brightness
 * 2: atmosphere sun colour | star brightness
 * 3: atmosphere tint | neutral share
 * 4: sunrise and sunset colour | its alpha
 * 5: weather colour | 1
 * 6: atmosphere pressure as 16-bit fixed point, high byte in R, low byte in G, B 0 | flags: bit0 body, bit1 orbit provider, bit2 black hole, bit3 no sky, bit4 nether, bit5 the end
 * 7: sun direction, high bytes of x, y, z | direct sunlight factor (1 - eclipse, times thick-atmosphere dimming)
 * 8: sun direction, low bytes of x, y, z | 0
 * 9-10: reserved, zero
 * 11: cloud map cell size in blocks times 16 as 16-bit fixed point, high byte in R, low in G; B layer thickness in blocks | 0
 * 12 + 3i (layer i = 0..2): X of the cloud map origin as a 24-bit fraction of the map period (cell size times map width), high byte in R | layer opacity, 0 = no layer
 * 13 + 3i: Z of the origin, same encoding | 0
 * 14 + 3i: layer bottom height times 16 as 16-bit fixed point in R, G; B 0 | 0
 * 21: water colour multiplier of the biome under the camera | 0
 * 22: star irradiance relative to Kerbin's, 16-bit fixed point times 4096, high byte in R, low in G, B 0 | 0
 * 23: cloud colour, World.getCloudColour (time of day, rain, atmosphere tint) | 0
 * 24: density of the mod's GL fog (ModEventHandlerRenderer.lastFogDensity, 0 while the mod sets none) times 16384 as 16-bit fixed point, high byte in R, low in G, B 0 | 0
 * 25-31: reserved, zero
 *
 * The sun direction is a world-space unit vector as the sky draws it (axial tilt and orbit included). Each component c is stored as round((c + 1) / 2 * 65535), split into a high and a low byte.
 *
 * The cloud map itself is the texture hbm:shaderpack/clouds (R coverage, G 255); texel (x, z) covers origin + x * cell along X and origin + z * cell along Z, and it repeats.
 *
 * Without the mod, or with another layout version, the accessors return vanilla-like fallbacks.
 */

#define HBM_PARAMS_VERSION 8

#define HBM_PARAMS_NONE 0
#define HBM_PARAMS_OK 1
#define HBM_PARAMS_OTHER_VERSION 2

#define HBM_FLAG_ORBIT 2
#define HBM_FLAG_BLACK_HOLE 4
#define HBM_FLAG_NO_SKY 8
#define HBM_FLAG_NETHER 16
#define HBM_FLAG_END 32

uniform sampler2D hbmParams;
uniform float sunAngle;

vec4 hbmTexel(int index) {
	return texelFetch(hbmParams, ivec2(index, 0), 0);
}

// Without the mod Angelica binds its 16x16 missing texture, which has no magic.
int hbmParamsState() {
	ivec4 magic = ivec4(round(hbmTexel(0) * 255.0));
	if(magic.rgb != ivec3(72, 66, 77)) return HBM_PARAMS_NONE;
	if(magic.a == HBM_PARAMS_VERSION) return HBM_PARAMS_OK;
	return HBM_PARAMS_OTHER_VERSION;
}

bool hbmParamsOk() {
	return hbmParamsState() == HBM_PARAMS_OK;
}

// Vanilla sun path; Angelica's sunAngle is the celestial angle + 0.25.
vec3 hbmVanillaSunDirection() {
	float angle = (sunAngle - 0.25) * 6.2831853;
	return vec3(-sin(angle), cos(angle), 0.0);
}

vec3 hbmStarColor() {
	return hbmParamsOk() ? hbmTexel(1).rgb : vec3(1.0);
}

vec3 hbmSunFilter() {
	return hbmParamsOk() ? hbmTexel(2).rgb : vec3(1.0);
}

vec4 hbmSunset() {
	return hbmParamsOk() ? hbmTexel(4) : vec4(0.0);
}

vec3 hbmWeatherColor() {
	return hbmParamsOk() ? hbmTexel(5).rgb : vec3(1.0);
}

// Vanilla's water texture is blue; the biome under the camera multiplies it (white when there is none).
vec3 hbmWaterColor() {
	return hbmParamsOk() ? hbmTexel(21).rgb : vec3(1.0);
}

// Atmosphere pressure in atmospheres.
float hbmPressure() {
	if(!hbmParamsOk()) return 1.0;
	vec4 texel = hbmTexel(6);
	return (round(texel.r * 255.0) * 256.0 + round(texel.g * 255.0)) / 4096.0;
}

// Star irradiance relative to Kerbin's at its orbit.
float hbmStarIrradiance() {
	if(!hbmParamsOk()) return 1.0;
	vec4 texel = hbmTexel(22);
	return (round(texel.r * 255.0) * 256.0 + round(texel.g * 255.0)) / 4096.0;
}

int hbmFlags() {
	return hbmParamsOk() ? int(round(hbmTexel(6).a * 255.0)) : 0;
}

// The world is the Nether; false without the mod.
bool hbmNether() {
	return (hbmFlags() & HBM_FLAG_NETHER) != 0;
}

// The world is the End; false without the mod.
bool hbmEnd() {
	return (hbmFlags() & HBM_FLAG_END) != 0;
}

float hbmDirectFactor() {
	return hbmParamsOk() ? hbmTexel(7).a : 1.0;
}

vec3 hbmSunDirection() {
	if(!hbmParamsOk()) return hbmVanillaSunDirection();
	vec3 high = round(hbmTexel(7).rgb * 255.0);
	vec3 low = round(hbmTexel(8).rgb * 255.0);
	return normalize((high * 256.0 + low) / 65535.0 * 2.0 - 1.0);
}

// The light that casts the shadow map is the sun; there is no direct light at night
// (celestialLight is zero while the sun is below the horizon).
vec3 hbmShadowLightDirection() {
	return hbmSunDirection();
}

// Cloud map cell size in blocks.
float hbmCloudCell() {
	if(!hbmParamsOk()) return 0.0;
	vec3 texel = round(hbmTexel(11).rgb * 255.0);
	return (texel.r * 256.0 + texel.g) / 16.0;
}

// Cloud layer thickness in blocks.
float hbmCloudThickness() {
	return hbmParamsOk() ? round(hbmTexel(11).b * 255.0) : 0.0;
}

// Origin of a cloud layer as a fraction of its map period.
float hbmCloudOrigin(int index) {
	vec3 texel = round(hbmTexel(index).rgb * 255.0);
	return (texel.r * 65536.0 + texel.g * 256.0 + texel.b) / 16777216.0;
}

// A cloud layer: origin fraction x, origin fraction z, bottom height, opacity.
vec4 hbmCloudLayer(int i) {
	if(!hbmParamsOk()) return vec4(0.0);
	vec4 first = hbmTexel(12 + 3 * i);
	vec3 bottom = round(hbmTexel(14 + 3 * i).rgb * 255.0);
	return vec4(hbmCloudOrigin(12 + 3 * i), hbmCloudOrigin(13 + 3 * i), (bottom.r * 256.0 + bottom.g) / 16.0, first.a);
}

// The colour the mod gives its clouds (white when it reports none).
vec3 hbmCloudColor() {
	return hbmParamsOk() ? hbmTexel(23).rgb : vec3(1.0);
}

// Density of the mod's GL fog, per block.
float hbmFogDensity() {
	if(!hbmParamsOk()) return 0.0;
	vec4 texel = hbmTexel(24);
	return (round(texel.r * 255.0) * 256.0 + round(texel.g * 255.0)) / 16384.0;
}
