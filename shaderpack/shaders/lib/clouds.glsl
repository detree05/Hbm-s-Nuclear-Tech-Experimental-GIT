/*
 * Cloud shading and shadows of the lit programs: cloud faces are shaded by their direction, and the
 * ground darkens where a cloud layer stands between it and the sun.
 * Needs /lib/hbm_params.glsl and /lib/light.glsl first.
 */

uniform sampler2D hbmClouds;
#ifdef SOFT_CLOUDS
uniform sampler2D hbmCloudShape;
#define CLOUD_MAP hbmCloudShape
#else
#define CLOUD_MAP hbmClouds
#endif

#ifdef SOFT_CLOUDS
const float SOFT_CLOUD_LAYER_STEP = float(CLOUD_LAYER_SPACING); // blocks between the centres of the soft cloud layers
const float SOFT_CLOUD_CELL = 14.0; // blocks per texel of the pack's cloud shape map
const float SOFT_CLOUD_CELL_HEIGHT = 128.0; // height above sea level where a cell is SOFT_CLOUD_CELL blocks
const float SOFT_CLOUD_SEA_LEVEL = 64.0; // sea level; lower layers keep the smallest cells

// Centre height of soft cloud layer i, in blocks.
float softCloudCentre(int i) {
	return CLOUD_HEIGHT + SOFT_CLOUD_LAYER_STEP * float(i);
}

// Blocks per shape texel at a layer's centre height: cells grow with the height above sea level, so a centre at 192 keeps SOFT_CLOUD_CELL.
float softCloudCell(float centre) {
	return SOFT_CLOUD_CELL * max(centre - SOFT_CLOUD_SEA_LEVEL, SOFT_CLOUD_CELL_HEIGHT) / SOFT_CLOUD_CELL_HEIGHT;
}
#endif

const float CLOUD_SHADOW_STRENGTH = float(CLOUD_SHADOWS) / 100.0; // light a full cloud takes away
const float CLOUD_SHADOW_BLUR = 48.0; // most blocks a shadow edge blurs over on either side of a cloud cell border; smaller cells blur over one cell
const float CLOUD_SHADOW_FULL = 0.8; // blurred coverage that already casts the full shadow, so a lone small cell (0.5625 at most) stays dark
const float CLOUD_BOTTOM = 0.62; // underside of a DH cloud box, top is 1
const float CLOUD_AWAY = 0.8; // side away from the sun
const float CLOUD_TOWARD = 1.12; // side facing the sun
const float CLOUD_SUN_TINT = 0.35; // share of the light's own colour on sunlit sides
const vec3 CLOUD_TINT = vec3(CLOUD_R, CLOUD_G, CLOUD_B) / 100.0; // colour multiplier of the clouds from the settings

// Redistributes a cloud's vertex colour by the direction its face points.
vec3 cloudShade(vec3 color, vec3 normal, vec3 lightDir, vec3 lightColor, float faceShading) {
	float direct = sunShare(lightColor);
	float ndl = dot(normal, lightDir);
	float faces = mix(1.0, mix(CLOUD_BOTTOM, 1.0, 0.5 + 0.5 * normal.y), faceShading);
	float sun = mix(1.0, mix(CLOUD_AWAY, CLOUD_TOWARD, 0.5 + 0.5 * ndl), direct);
	vec3 tint = mix(vec3(1.0), lightHue(lightColor), CLOUD_SUN_TINT * max(ndl, 0.0) * direct);
	return clamp(color * faces * sun * tint, 0.0, 1.0) * CLOUD_TINT;
}

// Coverage at a map texel coordinate, bilinearly filtered with a soft edge.
float cloudCoverage(vec2 texel, ivec2 size, float soft) {
	vec2 p = texel - 0.5;
	vec2 i = floor(p);
	vec2 f = p - i;
	vec2 w = smoothstep(vec2(0.5 - soft), vec2(0.5 + soft), f);
	vec2 s = vec2(size);
	float c00 = texelFetch(CLOUD_MAP, ivec2(mod(i, s)), 0).r;
	float c10 = texelFetch(CLOUD_MAP, ivec2(mod(i + vec2(1.0, 0.0), s)), 0).r;
	float c01 = texelFetch(CLOUD_MAP, ivec2(mod(i + vec2(0.0, 1.0), s)), 0).r;
	float c11 = texelFetch(CLOUD_MAP, ivec2(mod(i + vec2(1.0, 1.0), s)), 0).r;
	return mix(mix(c00, c10, w.x), mix(c01, c11, w.x), w.y);
}

// Share of a triangle kernel of half-width r that lies below offset u, per component.
vec2 cloudTriangleBelow(vec2 u, float r) {
	vec2 t = clamp(u / r, -1.0, 1.0);
	return 0.5 + t - 0.5 * t * abs(t);
}

// Coverage a shadow sees at a map texel coordinate: the cell map blurred by a triangle kernel of half-width
// CLOUD_SHADOW_BLUR blocks (at most one cell, so only the 3x3 cells around count; at one cell it is a quadratic B-spline),
// which rounds the corners off, then raised so the edge stays narrow and a lone cell dark.
float cloudShadowCoverage(vec2 texel, ivec2 size, float cell) {
	float r = min(cell, CLOUD_SHADOW_BLUR);
	vec2 i = floor(texel);
	vec2 d = (texel - i) * cell;
	vec2 low = cloudTriangleBelow(-d, r);
	vec2 high = 1.0 - cloudTriangleBelow(vec2(cell) - d, r);
	vec2 w[3] = vec2[3](low, 1.0 - low - high, high);
	vec2 s = vec2(size);
	float c = 0.0;
	for(int y = 0; y < 3; y++) {
		for(int x = 0; x < 3; x++) {
			c += w[x].x * w[y].y * texelFetch(CLOUD_MAP, ivec2(mod(i + vec2(x - 1, y - 1), s)), 0).r;
		}
	}
	return smoothstep(0.0, CLOUD_SHADOW_FULL, c);
}

// The mod reported at least one cloud layer last frame and its map is bound; no clouds in worlds without a sky (the Nether, the End), so no soft clouds and no cloud shadows there.
bool cloudMapActive() {
	return hbmCloudCell() > 0.0 && texelFetch(hbmClouds, ivec2(0), 0).g > 0.5 && (hbmFlags() & HBM_FLAG_NO_SKY) == 0;
}

// Share of sunlight reaching a world position through the cloud layers, 1 when there are none.
float cloudShadow(vec3 worldPos, vec3 lightDir) {
	if(lightDir.y < 0.03 || !cloudMapActive()) return 1.0;

#ifdef SOFT_CLOUDS
	ivec2 size = textureSize(hbmCloudShape, 0);
#else
	ivec2 size = textureSize(hbmClouds, 0);
	float cell = hbmCloudCell();
	vec2 period = vec2(size) * cell;
	float thickness = hbmCloudThickness();
#endif

	float light = 1.0;
	for(int i = 0; i < 3; i++) {
		vec4 layer = hbmCloudLayer(i);
#ifdef SOFT_CLOUDS
		float centre = softCloudCentre(i);
		if(layer.w <= 0.0 || worldPos.y >= centre) continue;
		float cell = softCloudCell(centre);
		vec2 period = vec2(size) * cell;
		float t = (centre - worldPos.y) / lightDir.y;
#else
		if(layer.w <= 0.0 || worldPos.y >= layer.z) continue;
		float t = (layer.z + thickness * 0.5 - worldPos.y) / lightDir.y;
#endif
		vec2 hit = worldPos.xz + lightDir.xz * t;
		light *= 1.0 - cloudShadowCoverage((hit - layer.xy * period) / cell, size, cell) * layer.w * CLOUD_SHADOW_STRENGTH;
	}

	return mix(1.0, light, smoothstep(0.03, 0.15, lightDir.y));
}
