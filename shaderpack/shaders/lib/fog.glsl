/*
 * Fog shared by the lit and passthrough programs, including the Nether's and the End's.
 * Needs /lib/settings.glsl, /lib/hbm_params.glsl and /lib/color_mults.glsl first.
 */

uniform int fogMode;
uniform float fogStart;
uniform float fogEnd;
uniform float fogDensity;
uniform vec3 fogColor;
uniform vec3 skyColor;
uniform int isEyeInWater; // 1 water, 2 lava

const float UNDERWATER_CLARITY = 0.6; // share of vanilla's underwater fog density kept
const vec3 UNDERWATER_ABSORPTION = vec3(1.4, 0.9, 0.75); // red fades first
const vec3 WATER_COLOR = vec3(0.20, 0.42, 0.62) * vec3(WATER_R, WATER_G, WATER_B) / 100.0; // water's own colour before the biome tint and the texture's brightness pattern
const vec3 END_SKY_COLOR = vec3(0.106, 0.082, 0.157); // the End's sky and fog as BountifulStars shows them on screen (its (0.095, 0.07, 0.15) x 1.65 ends up darker after its tone map), measured
const float NETHER_FOG_RANGE = NETHER_VIEW_LIMIT; // the Nether's fog is full at this distance or the render distance, whichever is nearer

vec3 atmFogColor() {
	return fogColor * atmColorMult();
}

vec3 atmSkyColor() {
	return skyColor * atmColorMult();
}

vec3 endSkyColor() {
	return END_SKY_COLOR * atmColorMult();
}

vec3 waterColorAtCamera() {
	return WATER_COLOR * hbmWaterColor();
}

// Vanilla's fog brightness (day, night, depth) in the colour of the water the camera is in.
vec3 underwaterFogColor() {
	vec3 water = waterColorAtCamera();
	float waterBrightness = max(max(water.r, water.g), water.b);
	float vanillaBrightness = max(max(fogColor.r, fogColor.g), fogColor.b);
	return water / max(waterBrightness, 1e-4) * vanillaBrightness * vec3(UNDERWATER_R, UNDERWATER_G, UNDERWATER_B) / 100.0;
}

// The Nether's sky, fog and smoke colour from vanilla's fog colour.
vec3 netherColor() {
	vec3 fog = atmFogColor();
	return fog * 0.6 + 0.2 * normalize(fog + 0.0001);
}

// The distance fog reaches: the render distance, or Distant Horizons' when it is farther.
float fogRenderDistance() {
#ifdef DISTANT_HORIZONS
	return max(far, float(dhRenderDistance));
#else
	return far;
#endif
}

// How far the Nether's fog, smoke and bloom fog reach, blocks.
float netherFogRange() {
	return min(fogRenderDistance(), NETHER_FOG_RANGE);
}

// Share of the End's border fog at a distance, BountifulStars' (dist / render distance)^4 through 1 - exp(-3x).
float endFogShare(float dist) {
	float f = dist / fogRenderDistance();
	f *= f;
	f *= f;
	return 1.0 - exp(-3.0 * f);
}

// The fog colour of this world: the Nether's own, the End's sky colour, else vanilla's fog colour.
vec3 dimensionFogColor() {
	// In water and lava the vanilla fog colour stays, like applyFog.
	if(isEyeInWater != 0) return fogColor;
	if(hbmNether()) return netherColor();
	if(hbmEnd()) return endSkyColor();
	return atmFogColor();
}

// Angelica fills these from the GL fog state, fogMode is 0 while fog is off.
vec3 applyFog(vec3 color, float dist) {
	// BountifulStars' fog in the Nether and the End instead of vanilla's thick GL fog; in water and lava the vanilla fog stays.
	if(isEyeInWater == 0 && hbmNether()) {
		return mix(color, netherColor(), clamp(dist / netherFogRange(), 0.0, 1.0));
	}
	if(isEyeInWater == 0 && hbmEnd()) {
		return mix(color, endSkyColor(), endFogShare(dist));
	}

	vec3 fog = isEyeInWater == 1 ? underwaterFogColor() : atmFogColor();
	float visibility = 1.0;

	if(fogMode == 9729) { // GL_LINEAR
		visibility = clamp((fogEnd - dist) / max(fogEnd - fogStart, 1e-4), 0.0, 1.0);
	} else if(fogMode == 2048) { // GL_EXP
		if(isEyeInWater == 1) return mix(fog, color, exp(-fogDensity * UNDERWATER_CLARITY * float(UNDERWATER_FOG) / 100.0 * dist * UNDERWATER_ABSORPTION));
		visibility = exp(-fogDensity * dist);
	} else if(fogMode == 2049) { // GL_EXP2
		float density = fogDensity * dist;
		visibility = exp(-density * density);
	}

	return mix(fog, color, visibility);
}
