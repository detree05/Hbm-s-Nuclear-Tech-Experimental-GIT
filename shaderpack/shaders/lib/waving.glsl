// Wind sway of plants and leaves. Needs /lib/settings.glsl, /lib/hbm_params.glsl and /lib/block_ids.glsl first.

const float WAVE_PLANT = 0.12; // sway in blocks at the top of a one-block plant
const float WAVE_FOLIAGE = 0.04; // sway in blocks of leaves and wall vines
const float WAVE_HANGING = 0.02; // sway in blocks of hanging vines
const float WAVE_RAIN = 1.0; // extra sway in full rain, 1 doubles it
const float WAVE_SKY_MIN = 0.5; // sky light below which plants hold still
const float WAVE_SKY_MAX = 0.9; // sky light above which plants sway fully

vec2 windAt(vec3 p) {
	float t = frameTimeCounter * WAVING_SPEED;
	float gust = 0.5 + 0.5 * sin(t * 0.6 + p.x * 0.05 + p.z * 0.03);
	vec2 sway = vec2(sin(t * 1.9 + p.x * 0.6 + p.z * 0.35), sin(t * 1.5 + p.z * 0.55 - p.x * 0.3));
	vec2 flutter = vec2(sin(t * 4.3 + p.z * 1.7 + p.y * 0.9), sin(t * 3.7 + p.x * 1.9 + p.y * 1.3));
	return (sway + 0.35 * flutter) * mix(0.4, 1.0, gust);
}

// Zero in vacuum, on orbit, in the nether and the end; more in rain, less under a roof.
float windStrength(float skyLight) {
	float strength = clamp(hbmPressure(), 0.0, 1.0) * (1.0 + WAVE_RAIN * float(WAVING_RAIN) / 100.0 * rainStrength) * WAVING_STRENGTH;
#ifndef WAVING_INDOORS
	strength *= smoothstep(WAVE_SKY_MIN, WAVE_SKY_MAX, skyLight);
#endif
	return strength;
}

// World-space offset of a terrain vertex; midBlock = at_midBlock.xyz = (block centre - vertex) * 64, normal = the vertex's world-axis normal.
vec3 waveOffset(float entity, vec3 worldPos, vec3 midBlock, float skyLight, vec3 normal) {
	bool upper = isBlock(entity, BLOCK_PLANT_UPPER);
	bool plant = upper || isBlock(entity, BLOCK_PLANT);
	bool foliage = isBlock(entity, BLOCK_FOLIAGE);
	bool vine = isBlock(entity, BLOCK_WALL_VINE);
	bool hanging = isBlock(entity, BLOCK_HANGING);
	if(!plant && !foliage && !vine && !hanging) return vec3(0.0);
#ifndef WAVING_LEAVES
	if(!plant) return vec3(0.0);
#endif

	float strength = windStrength(skyLight);
	if(strength <= 0.0) return vec3(0.0);

	if(plant) {
		float h = plantHeight(midBlock.y, upper);
		vec3 centre = worldPos + midBlock / 64.0;
		// y = 0 so both halves of a tall plant get the same wind and stay joined.
		vec2 w = windAt(vec3(centre.x, 0.0, centre.z));
		return vec3(w.x, 0.0, w.y) * (WAVE_PLANT * h * strength);
	}

	// Per vertex position, so shared corners of neighbouring blocks, of a hanging column and of both render passes move alike.
	vec2 w = windAt(worldPos);
	vec3 offset = vec3(w.x, 0.0, w.y) * ((hanging ? WAVE_HANGING : WAVE_FOLIAGE) * strength);
	// No motion toward the wall the vine hangs on, it sits 0.05 blocks off it.
	return vine ? offset - normal * dot(offset, normal) : offset;
}
