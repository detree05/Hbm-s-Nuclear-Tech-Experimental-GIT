/*
 * Fog shared by the lit and passthrough programs.
 * Needs /lib/settings.glsl and /lib/hbm_params.glsl first.
 */

uniform int fogMode;
uniform float fogStart;
uniform float fogEnd;
uniform float fogDensity;
uniform vec3 fogColor;
uniform int isEyeInWater; // 1 water, 2 lava

const float UNDERWATER_CLARITY = 0.6; // share of vanilla's underwater fog density kept
const vec3 UNDERWATER_ABSORPTION = vec3(1.4, 0.9, 0.75); // red fades first
const vec3 WATER_COLOR = vec3(0.20, 0.42, 0.62); // water's own colour before the biome tint and the texture's brightness pattern

vec3 waterColorAtCamera() {
	return WATER_COLOR * hbmWaterColor();
}

// Vanilla's fog brightness (day, night, depth) in the colour of the water the camera is in.
vec3 underwaterFogColor() {
	vec3 water = waterColorAtCamera();
	float waterBrightness = max(max(water.r, water.g), water.b);
	float vanillaBrightness = max(max(fogColor.r, fogColor.g), fogColor.b);
	return water / max(waterBrightness, 1e-4) * vanillaBrightness;
}

// Angelica fills these from the GL fog state, fogMode is 0 while fog is off.
vec3 applyFog(vec3 color, float dist) {
	vec3 fog = isEyeInWater == 1 ? underwaterFogColor() : fogColor;
	float visibility = 1.0;

	if(fogMode == 9729) { // GL_LINEAR
		visibility = clamp((fogEnd - dist) / max(fogEnd - fogStart, 1e-4), 0.0, 1.0);
	} else if(fogMode == 2048) { // GL_EXP
		if(isEyeInWater == 1) return mix(fog, color, exp(-fogDensity * UNDERWATER_CLARITY * dist * UNDERWATER_ABSORPTION));
		visibility = exp(-fogDensity * dist);
	} else if(fogMode == 2049) { // GL_EXP2
		float density = fogDensity * dist;
		visibility = exp(-density * density);
	}

	return mix(fog, color, visibility);
}
