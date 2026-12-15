/*
 * Shared lit vertex program. Defines:
 *   TERRAIN       block ids 10001-10009 from lib/block_ids.glsl (glowing variants are mapped back to their category), full direct light for 10001-10004 (crossed plants, hanging vines), blade side for the fragment stage, wind sway with WAVING (lib/waving.glsl)
 *   BLOCK_ENTITY  gbuffers_block (TESR machines): BountifulStars' block-entity shadow blur with PIXELATED_SHADOWS
 *   ENTITY        entity ids (entityId) from lib/block_ids.glsl, so glowing entities glow
 *   ITEM_GLOW     item ids (currentRenderedItemId) from lib/block_ids.glsl, so glowing items glow
 *   FLAT_NORMAL   no usable normal, particles: diffuse 1
 *   NO_SHADOW_MAP shadow guessed from sky light: DH LODs, the mod's clouds, and every program while SHADOWS is off
 *   DH            Distant Horizons LODs: world-axis normals, playerPos for the fragment stage, implies NO_SHADOW_MAP
 *   DH_WATER      dh_water: LOD water gets the water surface look, set together with DH
 *   DH_GENERIC    DH clouds, beacon beams and the mod's far machines: passes whether the box is a DH cloud
 *   DH_TERRAIN    dh_terrain, opaque LODs: glow by DH material, block noise; set together with DH
 *   CLOUDS        the mod's own clouds, implies NO_SHADOW_MAP
 *   WATER         gbuffers_water: water surface bob
 */

#ifdef DH
#define NO_SHADOW_MAP
#endif
#ifdef CLOUDS
#define NO_SHADOW_MAP
#endif

#include "/lib/settings.glsl"
#ifndef SHADOWS
#define NO_SHADOW_MAP
#endif
#include "/lib/hbm_params.glsl"
#ifdef TERRAIN
#ifdef WAVING
#define TERRAIN_WAVING
#endif
#endif
#if defined(TERRAIN) || defined(ITEM_GLOW)
#include "/lib/block_ids.glsl"
#endif
#ifdef TERRAIN_WAVING
#include "/lib/waving.glsl"
#endif
#include "/lib/color_mults.glsl"
#include "/lib/fog.glsl"
#include "/lib/light.glsl"
#ifdef WATER
#include "/lib/water.glsl"
#endif
#include "/lib/atmosphere.glsl"
#ifndef NO_SHADOW_MAP
#include "/lib/shadow.glsl"
#endif

#ifdef TERRAIN
#define PLANT_DIFFUSE 1.0 // plants take the full direct light whatever way their quads face, like BountifulStars' foliage
#endif

uniform mat4 gbufferModelViewInverse;
#if defined(TERRAIN_WAVING) || defined(WATER)
uniform mat4 gbufferModelView;
#endif
#ifdef ITEM_GLOW
uniform int currentRenderedItemId;
#ifdef ENTITY
uniform int entityId;
#endif
#endif

#ifdef TERRAIN
in vec4 mc_Entity;
in vec4 mc_midTexCoord;
in vec4 at_midBlock;
#endif

out vec4 vertexColor;
out vec2 texcoord;
out vec2 lmcoord;
out vec3 viewPos;
out vec3 worldNormal;
out vec3 playerPos;

#ifdef TERRAIN
flat out float blockId;
out float bladeSide;
#endif

flat out float glows;

#ifndef NO_SHADOW_MAP
out vec3 shadowPos;
flat out float shadowRadius;
#endif

flat out vec3 lightDir;
flat out vec3 lightColor;
flat out vec3 ambientColor;
flat out float skyless;
flat out float diffuseOverride;
flat out float hazeDensityV;
flat out vec3 hazeGlowV;

#ifdef DH_GENERIC
// dhMaterialId is declared and filled by Angelica (_vert_init, above our code), so it must not be declared here.
flat out float dhCloud;
#endif

#ifdef DH_WATER
flat out float dhWater;
flat out vec2 dhDepthToView;
#endif

void main() {
	vertexColor = gl_Color;
	texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
	lmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;

#ifdef TERRAIN
	float category = blockCategory(mc_Entity.x);
	blockId = category;
	// -1 at one side edge of a quad's texture, 1 at the other, interpolated across the blade.
	bladeSide = sign(texcoord.x - (gl_TextureMatrix[0] * mc_midTexCoord).x);
	glows = idGlows(mc_Entity.x) ? 1.0 : 0.0;
#elif defined(ITEM_GLOW)
#ifdef ENTITY
	glows = (idGlows(float(currentRenderedItemId)) || idGlows(float(entityId))) ? 1.0 : 0.0;
#else
	glows = idGlows(float(currentRenderedItemId)) ? 1.0 : 0.0;
#endif
#elif defined(DH_TERRAIN)
	// DH materials 6 LAVA and 15 ILLUMINATED (glowstone, lamps, torches) glow like vanilla light sources; dhMaterialId is declared and filled by Angelica.
	glows = (dhMaterialId == 6 || dhMaterialId == 15) ? 1.0 : 0.0;
#else
	glows = 0.0;
#endif

	viewPos = (gl_ModelViewMatrix * gl_Vertex).xyz;
	playerPos = (gbufferModelViewInverse * vec4(viewPos, 1.0)).xyz;
#if defined(TERRAIN_WAVING) || defined(WATER)
	bool moved = false;
#endif
#ifdef TERRAIN_WAVING
	vec3 wave = hbmProfileOff(HBM_PROFILE_WAVING) ? vec3(0.0) : waveOffset(category, cameraPosition + playerPos, at_midBlock.xyz, lmcoord.y, gl_Normal);
	if(any(notEqual(wave, vec3(0.0)))) {
		playerPos += wave;
		viewPos = (gbufferModelView * vec4(playerPos, 1.0)).xyz;
		moved = true;
	}
#endif
#ifdef WATER
	vec3 worldPos = cameraPosition + playerPos;
	if(isBlock(category, BLOCK_WATER) && fract(worldPos.y + 0.005) > 0.06) {
		playerPos.y += waterBob(worldPos, lmcoord.y);
		viewPos = (gbufferModelView * vec4(playerPos, 1.0)).xyz;
		moved = true;
	}
#endif
#ifdef DH
	worldNormal = gl_Normal;
#else
	worldNormal = normalize(mat3(gbufferModelViewInverse) * (gl_NormalMatrix * gl_Normal));
#endif

	lightDir = hbmShadowLightDirection();
	lightColor = celestialLight();
	ambientColor = ambientLight();
	skyless = (hbmFlags() & HBM_FLAG_NO_SKY) != 0 ? 1.0 : 0.0;
	diffuseOverride = -1.0;

	hazeDensityV = hazeDensity();
	hazeGlowV = hazeGlow(lightColor);
#ifdef DH_GENERIC
	// Only DH's clouds use material 0 UNKNOWN; beacon beams (15 ILLUMINATED) and the mod's far machines (4 METAL) are lit like LODs.
	dhCloud = dhMaterialId == 0 ? 1.0 : 0.0;
#endif
#ifdef DH_WATER
	// Angelica fills dhMaterialId; 12 = DH's WATER material.
	dhWater = dhMaterialId == 12 ? 1.0 : 0.0;
	// The projection that drew DH depth, to turn a depth value into view distance.
	dhDepthToView = vec2(gl_ProjectionMatrix[2][2], gl_ProjectionMatrix[3][2]);
#endif

#ifdef FLAT_NORMAL
	diffuseOverride = 1.0;
#endif

#ifdef TERRAIN
	if(category > BLOCK_PLANT - 0.5 && category < BLOCK_HANGING + 0.5) diffuseOverride = PLANT_DIFFUSE;
#endif

#ifndef NO_SHADOW_MAP
#ifdef PIXELATED_SHADOWS
	// BountifulStars' filter radius in its shadow map's texture units (Medium quality with TAA; our block entities cast, so no x4).
#if defined(TERRAIN) || defined(BLOCK_ENTITY)
	float offset = 0.00098 * 0.75 * 1.3875;
#else
	float offset = 0.00098 * 0.75 * 0.69375;
#endif
#if defined(TERRAIN) && !defined(WATER)
	if(category > BLOCK_PLANT - 0.5 && category < BLOCK_PLANT_RIGID + 0.5) {
		offset = (0.0005235 * smoothstep(1.0 / 32.0, 31.0 / 32.0, lmcoord.y) + 0.0009765) * 1.3875;
	} else {
		offset *= 1.0 + worldNormal.z * worldNormal.z;
	}
#endif
	offset *= hbmEnd() ? 3.0 : 1.0 + 2.0 * rainStrength * rainStrength;
	shadowRadius = 1.4 * offset * shadowSoftness();
#else
	shadowRadius = SHADOW_RADIUS * shadowSoftness();
#ifdef TERRAIN
	// BountifulStars blurs foliage shadows up to 1.53 times more under open sky.
	if(category > BLOCK_PLANT - 0.5 && category < BLOCK_PLANT_RIGID + 0.5) {
		shadowRadius *= 1.0 + 0.53 * smoothstep(1.0 / 32.0, 31.0 / 32.0, lmcoord.y);
	}
#endif
#endif
	// Normal offset: look the shadow up a little above the surface, more at grazing light and on coarse texels.
	vec3 offsetDir = diffuseOverride < 0.0 ? worldNormal : lightDir;
	float cosTheta = clamp(dot(offsetDir, lightDir), 0.0, 1.0);
	mat3 basis = shadowBasis(lightDir);
	float texel = shadowTexelSize(shadowSpace(playerPos, basis).xy);
	vec3 pos = playerPos + offsetDir * texel * (1.0 + 2.0 * (1.0 - cosTheta));
#if defined(PIXELATED_SHADOWS) && defined(TERRAIN)
	// Vanilla sinks tall grass up to 0.2: keep its bottom pixel row out of the ground's shadow.
	if(isBlock(category, BLOCK_PLANT)) pos.y += 0.05;
#endif
#ifdef TERRAIN
	if(category > BLOCK_PLANT - 0.5 && category < BLOCK_PLANT_RIGID + 0.5) pos += plantShadowLean(gl_Normal, plantHeight(at_midBlock.y, isBlock(category, BLOCK_PLANT_UPPER)));
#endif
	shadowPos = shadowSpace(pos, basis);
#endif

	gl_Position = ftransform();
#if defined(TERRAIN_WAVING) || defined(WATER)
	if(moved) gl_Position = gl_ProjectionMatrix * vec4(viewPos, 1.0);
#endif
}
