/*
 * Cloud shading and shadows of the lit programs: cloud faces are shaded by their direction, and the
 * ground darkens where a cloud layer stands between it and the sun.
 * Needs /lib/hbm_params.glsl and /lib/light.glsl first.
 */

uniform sampler2D hbmClouds;

const float CLOUD_SHADOW_STRENGTH = 0.75; // light a full cloud takes away
const float CLOUD_PENUMBRA = 6.0; // soft edge width in blocks
const float CLOUD_BOTTOM = 0.62; // underside of a DH cloud box, top is 1
const float CLOUD_AWAY = 0.8; // side away from the sun
const float CLOUD_TOWARD = 1.12; // side facing the sun
const float CLOUD_SUN_TINT = 0.35; // share of the light's own colour on sunlit sides

// Redistributes a cloud's vertex colour by the direction its face points.
vec3 cloudShade(vec3 color, vec3 normal, vec3 lightDir, vec3 lightColor, float faceShading) {
	float direct = sunShare(lightColor);
	float ndl = dot(normal, lightDir);
	float faces = mix(1.0, mix(CLOUD_BOTTOM, 1.0, 0.5 + 0.5 * normal.y), faceShading);
	float sun = mix(1.0, mix(CLOUD_AWAY, CLOUD_TOWARD, 0.5 + 0.5 * ndl), direct);
	vec3 tint = mix(vec3(1.0), lightHue(lightColor), CLOUD_SUN_TINT * max(ndl, 0.0) * direct);
	return clamp(color * faces * sun * tint, 0.0, 1.0);
}

// Coverage at a map texel coordinate, bilinearly filtered with a soft edge.
float cloudCoverage(vec2 texel, ivec2 size, float soft) {
	vec2 p = texel - 0.5;
	vec2 i = floor(p);
	vec2 f = p - i;
	vec2 w = smoothstep(vec2(0.5 - soft), vec2(0.5 + soft), f);
	vec2 s = vec2(size);
	float c00 = texelFetch(hbmClouds, ivec2(mod(i, s)), 0).r;
	float c10 = texelFetch(hbmClouds, ivec2(mod(i + vec2(1.0, 0.0), s)), 0).r;
	float c01 = texelFetch(hbmClouds, ivec2(mod(i + vec2(0.0, 1.0), s)), 0).r;
	float c11 = texelFetch(hbmClouds, ivec2(mod(i + vec2(1.0, 1.0), s)), 0).r;
	return mix(mix(c00, c10, w.x), mix(c01, c11, w.x), w.y);
}

// The mod reported at least one cloud layer last frame and its map is bound.
bool cloudMapActive() {
	return hbmCloudCell() > 0.0 && texelFetch(hbmClouds, ivec2(0), 0).g > 0.5;
}

// Share of sunlight reaching a world position through the cloud layers, 1 when there are none.
float cloudShadow(vec3 worldPos, vec3 lightDir) {
	if(lightDir.y < 0.03 || !cloudMapActive()) return 1.0;

	ivec2 size = textureSize(hbmClouds, 0);
	float cell = hbmCloudCell();
	vec2 period = vec2(size) * cell;
	float thickness = hbmCloudThickness();
	float soft = clamp(CLOUD_PENUMBRA / cell, 0.02, 1.0) * 0.5;

	float light = 1.0;
	for(int i = 0; i < 3; i++) {
		vec4 layer = hbmCloudLayer(i);
		if(layer.w <= 0.0 || worldPos.y >= layer.z) continue;
		float t = (layer.z + thickness * 0.5 - worldPos.y) / lightDir.y;
		vec2 hit = worldPos.xz + lightDir.xz * t;
		light *= 1.0 - cloudCoverage((hit - layer.xy * period) / cell, size, soft) * layer.w * CLOUD_SHADOW_STRENGTH;
	}

	return mix(1.0, light, smoothstep(0.03, 0.15, lightDir.y));
}
